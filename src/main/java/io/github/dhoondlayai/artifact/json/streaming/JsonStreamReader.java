package io.github.dhoondlayai.artifact.json.streaming;

import io.github.dhoondlayai.artifact.json.exception.JsonParseException;
import io.github.dhoondlayai.artifact.json.model.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * <h2>JsonStreamReader â€” Pull-Based Reader for Large JSON</h2>
 *
 * <p>
 * Reads a root-level JSON array one element at a time directly from the input
 * stream. Memory usage is bounded by the <b>largest single element</b>, not by
 * the size of the document. This is the correct way to process multi-gigabyte
 * exports, logs, or database dumps.
 * </p>
 *
 * <p>
 * The reader is a hand-written state machine that tracks structural depth with
 * two {@code int}/{@code boolean} flags instead of allocating token objects, so
 * the per-character overhead is a single switch.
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

    private final Reader reader;
    private final ParseOptions options;

    /** Sentinel meaning "no pushed-back character". */
    private static final int EMPTY = Integer.MIN_VALUE;
    private int pushback = EMPTY;

    public JsonStreamReader(InputStream in) {
        this(in, ParseOptions.DEFAULT);
    }

    public JsonStreamReader(InputStream in, ParseOptions options) {
        this.reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 65536);
        this.options = options == null ? ParseOptions.DEFAULT : options;
    }

    public JsonStreamReader(Reader reader) {
        this(reader, ParseOptions.DEFAULT);
    }

    public JsonStreamReader(Reader reader, ParseOptions options) {
        this.reader = reader instanceof BufferedReader
                ? reader
                : new BufferedReader(reader, 65536);
        this.options = options == null ? ParseOptions.DEFAULT : options;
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
        StringBuilder line = new StringBuilder(256);
        while (true) {
            line.setLength(0);
            int c;
            boolean sawAny = false;
            while ((c = readChar()) != -1) {
                sawAny = true;
                if (c == '\n')
                    break;
                if (c != '\r')
                    line.append((char) c);
            }
            if (!sawAny)
                return;
            String text = line.toString().strip();
            if (!text.isEmpty())
                consumer.accept(FastJsonEngine.parse(text, options));
            if (c == -1)
                return;
        }
    }

    /**
     * Reads the full stream as a {@link JsonNode} tree (loads everything into
     * memory; use {@link #streamArray} for large inputs).
     */
    public JsonNode readFull() throws IOException {
        StringBuilder sb = new StringBuilder(8192);
        char[] buf = new char[8192];
        int n;
        while ((n = reader.read(buf)) != -1)
            sb.append(buf, 0, n);
        return FastJsonEngine.parse(sb.toString(), options);
    }

    //
    // Internal state machine
    //

    private JsonNode readValue(int first) throws IOException {
        return switch (first) {
            case '{', '[' -> readContainer(first);
            case '"' -> readStringToken();
            default -> readPrimitive(first);
        };
    }

    private JsonNode readContainer(int first) throws IOException {
        StringBuilder sb = new StringBuilder(256);
        sb.append((char) first);
        int depth = 1;
        boolean inString = false;
        boolean escaped = false;

        while (depth > 0) {
            int c = readChar();
            if (c == -1)
                throw new JsonParseException("Unexpected end of input inside JSON value");
            sb.append((char) c);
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
        return FastJsonEngine.parse(sb.toString(), options);
    }

    private JsonNode readStringToken() throws IOException {
        StringBuilder sb = new StringBuilder(64);
        sb.append('"');
        boolean escaped = false;
        while (true) {
            int c = readChar();
            if (c == -1)
                throw new JsonParseException("Unterminated string");
            sb.append((char) c);
            if (escaped) {
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                break;
            }
        }
        return FastJsonEngine.parse(sb.toString(), options);
    }

    private JsonNode readPrimitive(int first) throws IOException {
        StringBuilder sb = new StringBuilder(16);
        sb.append((char) first);
        while (true) {
            int c = readChar();
            if (c == -1)
                break;
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == ',' || c == ']' || c == '}') {
                unread(c);
                break;
            }
            sb.append((char) c);
        }
        return FastJsonEngine.parse(sb.toString(), options);
    }

    private int nextNonWhitespace() throws IOException {
        int c;
        do {
            c = readChar();
            if (c == -1)
                return -1;
        } while (c == ' ' || c == '\t' || c == '\r' || c == '\n');
        return c;
    }

    private int readChar() throws IOException {
        if (pushback != EMPTY) {
            int c = pushback;
            pushback = EMPTY;
            return c;
        }
        return reader.read();
    }

    private void unread(int c) {
        pushback = c;
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
