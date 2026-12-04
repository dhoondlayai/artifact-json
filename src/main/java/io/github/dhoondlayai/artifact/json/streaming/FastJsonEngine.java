package io.github.dhoondlayai.artifact.json.streaming;

import io.github.dhoondlayai.artifact.json.exception.JsonParseException;
import io.github.dhoondlayai.artifact.json.model.*;

import java.io.*;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * <h2>FastJsonEngine â€” Zero-Copy, RFC 8259 Compliant JSON Parser</h2>
 *
 * <p>
 * The core parser of artifact-json. Parses JSON from multiple input sources
 * into a {@link JsonNode} tree without any intermediate representation.
 * Implements the full JSON specification (RFC 8259).
 * </p>
 *
 * <h3>Performance characteristics:</h3>
 * <ul>
 * <li><b>Byte-oriented</b> parsing directly on {@code byte[]} â€” no
 * {@code char[]} or intermediate {@code String} for the document.</li>
 * <li><b>Single-pass</b> â€” O(n) time, O(depth) stack space.</li>
 * <li><b>Allocation-light strings</b> â€” fast path uses one
 * {@link String#String(byte[], int, int, java.nio.charset.Charset)} call and
 * only allocates a {@link StringBuilder} when escape sequences are present.</li>
 * <li><b>Primitive numeric scanning</b> â€” integers are parsed with manual
 * digit accumulation (no {@code substring} and no exceptions on the happy
 * path).</li>
 * <li><b>Pre-sized collections</b> via the model classes.</li>
 * </ul>
 *
 * <h3>Usage:</h3>
 * <pre>{@code
 * JsonNode fromString = FastJsonEngine.parse("{\"name\":\"Alice\"}");
 * JsonNode fromBytes  = FastJsonEngine.parse(utf8Bytes);
 * JsonNode lossless   = FastJsonEngine.parse(json, ParseOptions.defaults().withLosslessNumbers(true));
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class FastJsonEngine {

    private static final byte[] TRUE = "true".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] FALSE = "false".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] NULL = "null".getBytes(StandardCharsets.ISO_8859_1);

    private FastJsonEngine() {
    }

    //
    // Public API â€” Entry points
    //

    /** Parses a JSON string into a {@link JsonNode} tree using default options. */
    public static JsonNode parse(String json) {
        return parse(json, ParseOptions.DEFAULT);
    }

    /** Parses a JSON string into a {@link JsonNode} tree. */
    public static JsonNode parse(String json, ParseOptions options) {
        if (json == null || json.isBlank())
            throw new JsonParseException("Input JSON is null or empty");
        return parse(json.getBytes(StandardCharsets.UTF_8), options);
    }

    /** Parses UTF-8 JSON bytes using default options.
     * @param bytes the UTF-8 encoded JSON document
     */
    public static JsonNode parse(byte[] bytes) {
        return parse(bytes, ParseOptions.DEFAULT);
    }

    /** Parses UTF-8 JSON bytes. The array is read directly â€” no copy is made. */
    public static JsonNode parse(byte[] bytes, ParseOptions options) {
        if (bytes == null || bytes.length == 0)
            throw new JsonParseException("Input JSON is null or empty");
        if (options == null)
            options = ParseOptions.DEFAULT;
        if (options.maxDocumentSize() >= 0 && bytes.length > options.maxDocumentSize())
            throw new JsonParseException("Document exceeds maximum size of "
                    + options.maxDocumentSize() + " bytes");
        Parser p = new Parser(bytes, options);
        JsonNode node = p.parseValue();
        p.skipWhitespace();
        if (p.pos < p.len)
            throw new JsonParseException("Unexpected content after root value",
                    p.line, p.col(), snippet(bytes, p.pos));
        return node;
    }

    /**
     * Parses JSON from a {@link ByteBuffer} (may be direct/off-heap).
     * Copies the remaining bytes once, then parses them directly (no
     * intermediate {@code String}).
     */
    public static JsonNode parse(ByteBuffer buffer) {
        return parse(buffer, ParseOptions.DEFAULT);
    }

    /** Parses JSON from a {@link ByteBuffer} with custom options. */
    public static JsonNode parse(ByteBuffer buffer, ParseOptions options) {
        if (buffer == null)
            throw new JsonParseException("Input buffer is null");
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        return parse(bytes, options);
    }

    /** Parses UTF-8 JSON read from an {@link InputStream}. */
    public static JsonNode parse(InputStream in) {
        return parse(in, ParseOptions.DEFAULT);
    }

    /** Parses UTF-8 JSON read from an {@link InputStream} with custom options. */
    public static JsonNode parse(InputStream in, ParseOptions options) {
        try {
            byte[] bytes = in.readAllBytes();
            return parse(bytes, options);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read from InputStream", e);
        }
    }

    /** Parses JSON from a {@link Reader}. */
    public static JsonNode parse(Reader reader) {
        return parse(reader, ParseOptions.DEFAULT);
    }

    /** Parses JSON from a {@link Reader} with custom options. */
    public static JsonNode parse(Reader reader, ParseOptions options) {
        try {
            StringBuilder sb = new StringBuilder(8192);
            char[] buf = new char[8192];
            int n;
            while ((n = reader.read(buf)) != -1)
                sb.append(buf, 0, n);
            return parse(sb.toString(), options);
        } catch (IOException e) {
            throw new JsonParseException("Failed to read from Reader: " + e.getMessage());
        }
    }

    /** Parses a single JSON value from a window of {@code src} without copying.
     * Used by the streaming reader to parse one element directly from its buffer. */
    static JsonNode parseRange(byte[] src, int off, int len, ParseOptions options) {
        if (options == null)
            options = ParseOptions.DEFAULT;
        Parser p = new Parser(src, off, len, options);
        return p.parseValue();
    }

    private static String snippet(byte[] bytes, int pos) {
        int end = Math.min(pos + 20, bytes.length);
        return new String(bytes, pos, end - pos, StandardCharsets.UTF_8);
    }

    //
    // Internal Parser â€” byte/primitive based
    //

    private static final class Parser {

        //
        // SWAR (SIMD-within-a-register) constants — 8 bytes processed per word.
        //
        private static final long HIGH = 0x8080808080808080L;
        private static final long LOW = 0x0101010101010101L;
        private static final VarHandle LONG_VIEW =
                MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.LITTLE_ENDIAN);

        /** Returns a mask whose high bit is set for every byte of {@code x} equal to {@code n}. */
        private static long hasValue(long x, byte n) {
            long y = x ^ (n * LOW);
            return (y - LOW) & ~y & HIGH;
        }

        /** Returns a mask whose high bit is set for every byte of {@code x} strictly less than {@code n}. */
        private static long hasLess(long x, int n) {
            return (x - n * LOW) & ~x & HIGH;
        }

        private final byte[] src;
        private final int len;
        private final ParseOptions opts;
        private final java.util.HashMap<String, String> interned;
        private int pos = 0;
        private int line = 1;
        private int lineStart = 0;
        private int depth = 0;

        Parser(byte[] src, ParseOptions opts) {
            this(src, 0, src.length, opts);
        }

        Parser(byte[] src, int off, int len, ParseOptions opts) {
            this.src = src;
            this.len = off + len;
            this.opts = opts;
            this.pos = off;
            this.lineStart = off;
            this.interned = opts.internKeys() ? new java.util.HashMap<>() : null;
            // Skip a leading UTF-8 BOM if present (only at the real document start).
            if (off == 0 && this.len >= 3 && (src[0] & 0xFF) == 0xEF && (src[1] & 0xFF) == 0xBB && (src[2] & 0xFF) == 0xBF) {
                pos = 3;
                lineStart = 3;
            }
        }

        int col() {
            return pos - lineStart + 1;
        }

        private JsonParseException error(String message) {
            return new JsonParseException(message, line, col());
        }

        private void enter() {
            if (opts.maxDepth() >= 0 && ++depth > opts.maxDepth())
                throw error("Maximum nesting depth exceeded (" + opts.maxDepth() + ")");
        }

        private void exit() {
            depth--;
        }

        void skipWhitespace() {
            final byte[] s = src;
            final int n = len;
            int p = pos;
            while (p < n) {
                byte b = s[p];
                if (b == ' ' || b == '\t' || b == '\r') {
                    p++;
                } else if (b == '\n') {
                    p++;
                    line++;
                    lineStart = p;
                } else {
                    break;
                }
            }
            pos = p;
        }

        private byte peek() {
            skipWhitespace();
            if (pos >= len)
                throw error("Unexpected end of input");
            return src[pos];
        }

        private void expect(byte expected) {
            skipWhitespace();
            if (pos >= len)
                throw error("Expected '" + (char) expected + "' but reached end of input");
            byte actual = src[pos];
            if (actual != expected)
                throw error("Expected '" + (char) expected + "' but got '" + (char) (actual & 0xFF) + "'");
            pos++;
        }

        JsonNode parseValue() {
            byte c = peek();
            return switch (c) {
                case '{' -> parseObject();
                case '[' -> parseArray();
                case '"' -> new JsonValue(parseString());
                case 't' -> {
                    consumeLiteral(TRUE);
                    yield JsonValue.TRUE;
                }
                case 'f' -> {
                    consumeLiteral(FALSE);
                    yield JsonValue.FALSE;
                }
                case 'n' -> {
                    consumeLiteral(NULL);
                    yield JsonValue.NULL;
                }
                default -> {
                    if (c == '-' || (c >= '0' && c <= '9'))
                        yield parseNumber();
                    throw error("Unexpected character '" + (char) (c & 0xFF) + "'");
                }
            };
        }

        private void consumeLiteral(byte[] literal) {
            if (pos + literal.length > len)
                throw error("Expected '" + new String(literal, StandardCharsets.ISO_8859_1) + "'");
            for (int i = 0; i < literal.length; i++) {
                if (src[pos + i] != literal[i])
                    throw error("Expected '" + new String(literal, StandardCharsets.ISO_8859_1) + "'");
            }
            pos += literal.length;
        }

        private JsonNode parseObject() {
            expect((byte) '{');
            enter();
            JsonObject obj = new JsonObject(opts.initialCapacity());
            skipWhitespace();
            if (pos < len && src[pos] == '}') {
                pos++;
                exit();
                return obj;
            }
            while (true) {
                skipWhitespace();
                if (pos >= len)
                    throw error("Unterminated object");
                if (src[pos] != '"')
                    throw error("Expected string key but got '" + (char) (src[pos] & 0xFF) + "'");
                String key = parseString();
                if (interned != null)
                    key = interned.computeIfAbsent(key, k -> k);
                expect((byte) ':');
                JsonNode value = parseValue();
                obj.put(key, value);

                skipWhitespace();
                if (pos >= len)
                    throw error("Unterminated object");
                byte next = src[pos];
                if (next == '}') {
                    pos++;
                    exit();
                    return obj;
                }
                if (next != ',')
                    throw error("Expected ',' or '}' but got '" + (char) (next & 0xFF) + "'");
                pos++;
            }
        }

        private JsonNode parseArray() {
            expect((byte) '[');
            enter();
            JsonArray arr = new JsonArray(opts.initialCapacity());
            skipWhitespace();
            if (pos < len && src[pos] == ']') {
                pos++;
                exit();
                return arr;
            }
            while (true) {
                arr.add(parseValue());
                skipWhitespace();
                if (pos >= len)
                    throw error("Unterminated array");
                byte next = src[pos];
                if (next == ']') {
                    pos++;
                    exit();
                    return arr;
                }
                if (next != ',')
                    throw error("Expected ',' or ']' but got '" + (char) (next & 0xFF) + "'");
                pos++;
            }
        }

        //
        // Strings
        //

        private String parseString() {
            expect((byte) '"');
            final byte[] s = src;
            final int n = len;
            final int start = pos;
            int p = pos;
            boolean ascii = true;

            // Fast path: SWAR scan (8 bytes per word) to the closing quote, escape, or control char.
            while (p + 8 <= n) {
                long word = (long) LONG_VIEW.get(s, p);
                long special = hasValue(word, (byte) '"')
                        | hasValue(word, (byte) '\\')
                        | hasLess(word, 0x20);
                if (special != 0) {
                    int off = Long.numberOfTrailingZeros(special) >> 3;
                    byte b = s[p + off];
                    if (b == '"') {
                        int end = p + off;
                        if (opts.maxStringLength() >= 0 && end - start > opts.maxStringLength())
                            throw error("String exceeds maximum length of " + opts.maxStringLength());
                        pos = end + 1;
                        return ascii
                                ? new String(s, start, end - start, StandardCharsets.ISO_8859_1)
                                : new String(s, start, end - start, StandardCharsets.UTF_8);
                    }
                    if (b == '\\') {
                        p += off;
                        break;
                    }
                    throw error("Unescaped control character in string");
                }
                if ((word & HIGH) != 0)
                    ascii = false;
                p += 8;
            }

            // Tail: fewer than 8 bytes remain (or an escape was found) — scan byte by byte.
            while (p < n) {
                byte b = s[p];
                if (b == '"') {
                    int end = p;
                    if (opts.maxStringLength() >= 0 && end - start > opts.maxStringLength())
                        throw error("String exceeds maximum length of " + opts.maxStringLength());
                    pos = p + 1;
                    return ascii
                            ? new String(s, start, end - start, StandardCharsets.ISO_8859_1)
                            : new String(s, start, end - start, StandardCharsets.UTF_8);
                }
                if (b == '\\')
                    break;
                if (b < 0)
                    ascii = false;
                else if (b < 0x20)
                    throw error("Unescaped control character in string");
                p++;
            }

            if (p >= n)
                throw error("Unterminated string");

            // Slow path: escape sequences present.
            StringBuilder sb = new StringBuilder(Math.max(32, p - start + 16));
            appendChunk(sb, start, p, ascii);
            pos = p;

            while (true) {
                // pos points at the backslash.
                pos++;
                if (pos >= len)
                    throw error("Unterminated escape sequence");
                byte esc = src[pos++];
                switch (esc) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> sb.append(readUnicodeEscape());
                    default -> throw error("Unknown escape sequence '\\" + (char) (esc & 0xFF) + "'");
                }
                if (opts.maxStringLength() >= 0 && sb.length() > opts.maxStringLength())
                    throw error("String exceeds maximum length of " + opts.maxStringLength());

                int segStart = pos;
                int q = pos;
                boolean segAscii = true;
                while (q + 8 <= len) {
                    long word = (long) LONG_VIEW.get(s, q);
                    long special = hasValue(word, (byte) '"')
                            | hasValue(word, (byte) '\\')
                            | hasLess(word, 0x20);
                    if (special != 0) {
                        int off = Long.numberOfTrailingZeros(special) >> 3;
                        byte b = s[q + off];
                        if (b == '"' || b == '\\') {
                            q += off;
                            break;
                        }
                        throw error("Unescaped control character in string");
                    }
                    if ((word & HIGH) != 0)
                        segAscii = false;
                    q += 8;
                }
                while (q < len) {
                    byte b = s[q];
                    if (b == '"' || b == '\\')
                        break;
                    if (b < 0)
                        segAscii = false;
                    else if (b < 0x20)
                        throw error("Unescaped control character in string");
                    q++;
                }
                if (q > segStart)
                    appendChunk(sb, segStart, q, segAscii);
                pos = q;

                if (pos >= len)
                    throw error("Unterminated string");
                if (s[pos] == '"') {
                    pos++;
                    return sb.toString();
                }
                // Otherwise s[pos] == '\\' -> continue escape loop.
            }
        }

        private char readUnicodeEscape() {
            if (pos + 4 > len)
                throw error("Incomplete unicode escape");
            int cp = 0;
            for (int i = 0; i < 4; i++) {
                int h = hexValue(src[pos + i]);
                if (h < 0)
                    throw error("Invalid unicode escape");
                cp = (cp << 4) | h;
            }
            pos += 4;
            return (char) cp;
        }

        private void appendChunk(StringBuilder sb, int from, int to, boolean ascii) {
            if (to <= from)
                return;
            sb.append(new String(src, from, to - from,
                    ascii ? StandardCharsets.ISO_8859_1 : StandardCharsets.UTF_8));
        }

        private static int hexValue(byte b) {
            if (b >= '0' && b <= '9')
                return b - '0';
            if (b >= 'a' && b <= 'f')
                return b - 'a' + 10;
            if (b >= 'A' && b <= 'F')
                return b - 'A' + 10;
            return -1;
        }

        //
        // Numbers
        //

        private JsonNode parseNumber() {
            final byte[] s = src;
            final int n = len;
            final int start = pos;
            int p = pos;

            boolean negative = false;
            if (s[p] == '-') {
                negative = true;
                p++;
                if (p >= n)
                    throw error("Invalid number");
            }

            // Integer part
            byte c = s[p];
            if (c == '0') {
                p++;
            } else if (c >= '1' && c <= '9') {
                p++;
                while (p < n && (s[p] >= '0' && s[p] <= '9'))
                    p++;
            } else {
                throw error("Invalid number");
            }

            boolean decimal = false;
            if (p < n && s[p] == '.') {
                decimal = true;
                p++;
                int fracStart = p;
                while (p < n && (s[p] >= '0' && s[p] <= '9'))
                    p++;
                if (p == fracStart)
                    throw error("Invalid number: missing fraction digits");
            }

            if (p < n && (s[p] == 'e' || s[p] == 'E')) {
                decimal = true;
                p++;
                if (p < n && (s[p] == '+' || s[p] == '-'))
                    p++;
                int expStart = p;
                while (p < n && (s[p] >= '0' && s[p] <= '9'))
                    p++;
                if (p == expStart)
                    throw error("Invalid number: missing exponent digits");
            }

            final int end = p;
            pos = p;

            if (decimal) {
                String literal = new String(s, start, end - start, StandardCharsets.ISO_8859_1);
                if (opts.losslessNumbers())
                    return new JsonValue(new BigDecimal(literal));
                return new JsonValue(Double.valueOf(literal));
            }

            // Manual integer accumulation (negative space handles Long.MIN_VALUE).
            long acc = 0;
            boolean overflow = false;
            int i = negative ? start + 1 : start;
            for (; i < end; i++) {
                int d = s[i] - '0';
                if (acc < (Long.MIN_VALUE + d) / 10) {
                    overflow = true;
                    break;
                }
                acc = acc * 10 - d;
            }

            if (!overflow) {
                long value;
                if (negative) {
                    value = acc;
                } else {
                    if (acc == Long.MIN_VALUE)
                        overflow = true;
                    value = -acc;
                }
                if (!overflow) {
                    if (value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE)
                        return new JsonValue((int) value);
                    return new JsonValue(value);
                }
            }

            // Very large integer â†’ BigInteger (lossless).
            return new JsonValue(new BigInteger(new String(s, start, end - start, StandardCharsets.ISO_8859_1)));
        }
    }
}
