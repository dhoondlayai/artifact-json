package io.github.dhoondlayai.artifact.json.streaming;

import io.github.dhoondlayai.artifact.json.exception.JsonParseException;
import io.github.dhoondlayai.artifact.json.model.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * <h2>JsonStreamReader — Pull-Based Reader for Large JSON</h2>
 *
 * <p>
 * Reads a root-level JSON array one element at a time directly from the input
 * stream. Memory usage is bounded by the <b>largest single element</b>, not by
 * the size of the document. This is the correct way to process multi-gigabyte
 * exports, logs, or database dumps.
 * </p>
 *
 * <p>
 * The reader is a hand-written, <b>byte-oriented</b> state machine. It scans
 * raw UTF-8 bytes (no per-character decode) and parses each element
 * <b>directly</b> from its byte buffer — there is no intermediate
 * {@code String} and no second parse pass.
 * </p>
 *
 * <h3>Example:</h3>
 * <pre>{@code
 * try (var in = new FileInputStream("10million_users.json");
 *      var reader = new JsonStreamReader(in)) {
 *     reader.streamArray(user -> process(user));
 * }
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonStreamReader implements Closeable {

    private final InputStream in;
    private final ParseOptions options;

    private byte[] buf = new byte[65536];
    private int len = 0;
    private int pos = 0;
    private boolean eof = false;
    private int pushback = -1;

    public JsonStreamReader(InputStream in) {
        this(in, ParseOptions.DEFAULT);
    }

    public JsonStreamReader(InputStream in, ParseOptions options) {
        this.in = in;
        this.options = options == null ? ParseOptions.DEFAULT : options;
    }

    public JsonStreamReader(Reader reader) {
        this(reader, ParseOptions.DEFAULT);
    }

    public JsonStreamReader(Reader reader, ParseOptions options) {
        this(readAllBytes(reader), options);
    }

    private static InputStream readAllBytes(Reader reader) {
        try {
            StringBuilder sb = new StringBuilder(8192);
            char[] cbuf = new char[8192];
            int n;
            while ((n = reader.read(cbuf)) != -1)
                sb.append(cbuf, 0, n);
            return new ByteArrayInputStream(sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to read from Reader", e);
        }
    }

    /**
     * Streams every element of a root-level JSON array to the consumer.
     *
     * @param consumer receives one {@link JsonNode} per array element
     */
    public void streamArray(Consumer<JsonNode> consumer) throws IOException {
        int c = nextNonWhitespace();
        if (c != '[')
            throw new JsonParseException("Expected a root JSON array starting with '['");

        boolean first = true;
        while (true) {
            c = nextNonWhitespace();
            if (c == -1)
                throw new JsonParseException("Unterminated JSON array");
            if (c == ']')
                break;

            if (!first) {
                if (c != ',')
                    throw new JsonParseException(
                            "Expected ',' or ']' in JSON array but got '" + (char) c + "'");
                c = nextNonWhitespace();
                if (c == -1)
                    throw new JsonParseException("Unterminated JSON array");
                if (c == ']')
                    throw new JsonParseException("Trailing comma in JSON array");
            }

            consumer.accept(readValue(c));
            first = false;
        }

        int trailing = nextNonWhitespace();
        if (trailing != -1)
            throw new JsonParseException("Unexpected content after root array");
    }

    /**
     * Streams only array objects whose field matches the given value.
     */
    public void streamFilteredArray(String filterField, String filterValue,
                                    Consumer<JsonNode> consumer) throws IOException {
        streamArray(node -> {
            if (node instanceof JsonObject obj) {
                JsonNode val = obj.field(filterField);
                if (val != null && filterValue.equals(val.asText()))
                    consumer.accept(node);
            }
        });
    }

    /**
     * Streams an NDJSON / JSON Lines stream: one JSON value per line.
     * Blank lines are skipped.
     */
    public void streamLines(Consumer<JsonNode> consumer) throws IOException {
        ByteBuf line = new ByteBuf(256);
        while (true) {
            line.clear();
            int c;
            boolean sawAny = false;
            while ((c = read()) != -1) {
                sawAny = true;
                if (c == '\n')
                    break;
                if (c != '\r')
                    line.add(c);
            }
            if (!sawAny)
                return;
            consumer.accept(FastJsonEngine.parseRange(line.data(), 0, line.size(), options));
            if (c == -1)
                return;
        }
    }

    /**
     * Reads the full stream as a {@link JsonNode} tree (loads everything into
     * memory; use {@link #streamArray} for large inputs).
     */
    public JsonNode readFull() throws IOException {
        ByteBuf all = new ByteBuf(8192);
        int c;
        while ((c = read()) != -1)
            all.add(c);
        return FastJsonEngine.parseRange(all.data(), 0, all.size(), options);
    }

    //
    // Internal state machine (byte-oriented)
    //

    private JsonNode readValue(int first) throws IOException {
        return switch (first) {
            case '{', '[' -> readContainer(first);
            case '"' -> readStringToken(first);
            default -> readPrimitive(first);
        };
    }

    private JsonNode readContainer(int first) throws IOException {
        ByteBuf b = new ByteBuf(256);
        b.add(first);
        int depth = 1;
        boolean inString = false;
        boolean escaped = false;

        while (depth > 0) {
            int c = read();
            if (c == -1)
                throw new JsonParseException("Unexpected end of input inside JSON value");
            b.add(c);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
            }
        }
        return FastJsonEngine.parseRange(b.data(), 0, b.size(), options);
    }

    private JsonNode readStringToken(int first) throws IOException {
        ByteBuf b = new ByteBuf(64);
        b.add(first);
        boolean escaped = false;
        while (true) {
            int c = read();
            if (c == -1)
                throw new JsonParseException("Unterminated string");
            b.add(c);
            if (escaped) {
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                break;
            }
        }
        return FastJsonEngine.parseRange(b.data(), 0, b.size(), options);
    }

    private JsonNode readPrimitive(int first) throws IOException {
        ByteBuf b = new ByteBuf(16);
        b.add(first);
        while (true) {
            int c = read();
            if (c == -1)
                break;
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == ',' || c == ']' || c == '}') {
                unread(c);
                break;
            }
            b.add(c);
        }
        return FastJsonEngine.parseRange(b.data(), 0, b.size(), options);
    }

    private int nextNonWhitespace() throws IOException {
        int c;
        do {
            c = read();
            if (c == -1)
                return -1;
        } while (c == ' ' || c == '\t' || c == '\r' || c == '\n');
        return c;
    }

    private int read() throws IOException {
        if (pushback != -1) {
            int c = pushback;
            pushback = -1;
            return c;
        }
        if (pos >= len) {
            if (eof)
                return -1;
            len = in.read(buf);
            pos = 0;
            if (len < 0) {
                eof = true;
                return -1;
            }
        }
        return buf[pos++] & 0xFF;
    }

    private void unread(int c) {
        pushback = c;
    }

    @Override
    public void close() throws IOException {
        in.close();
    }

    /** Minimal growable byte buffer. */
    private static final class ByteBuf {
        private byte[] data;
        private int size;

        ByteBuf(int initial) {
            data = new byte[initial];
        }

        void add(int b) {
            if (size == data.length) {
                byte[] grown = new byte[data.length << 1];
                System.arraycopy(data, 0, grown, 0, size);
                data = grown;
            }
            data[size++] = (byte) b;
        }

        void clear() {
            size = 0;
        }

        byte[] data() {
            return data;
        }

        int size() {
            return size;
        }
    }
}