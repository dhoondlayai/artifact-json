package io.github.dhoondlayai.artifact.json.streaming;

import io.github.dhoondlayai.artifact.json.model.*;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * <h2>JsonWriter â€” Allocation-Conscious, Direct JSON Serialization</h2>
 *
 * <p>
 * Serializes a {@link JsonNode} tree directly to any {@link Appendable},
 * {@link Writer}, or {@link OutputStream} without first building an
 * intermediate {@code String}. For large documents this roughly halves the
 * peak memory of {@code node.toString()} and avoids an extra full copy.
 * </p>
 *
 * <p>
 * It also provides a deterministic <b>canonical</b> form (sorted object keys,
 * no insignificant whitespace, normalized numbers) that is ideal for hashing,
 * signing, cache keys, and equality checks.
 * </p>
 *
 * <h3>Example:</h3>
 * <pre>{@code
 * JsonWriter.write(node, outputStream);          // compact, direct
 * JsonWriter.write(node, writer, 2);             // pretty (2 spaces)
 * String canonical = JsonWriter.toCanonicalString(node); // stable bytes
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonWriter {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private JsonWriter() {
    }

    //
    // Compact output
    //

    /** Writes a compact JSON representation to the given {@link Appendable}. */
    public static void write(JsonNode node, Appendable out) throws IOException {
        write(node, out, -1, 0);
    }

    /** Writes a JSON representation, pretty-printing when {@code indent > 0}. */
    public static void write(JsonNode node, Appendable out, int indent) throws IOException {
        write(node, out, indent > 0 ? indent : -1, 0);
    }

    /** Writes a compact JSON representation to an {@link OutputStream}. */
    public static void write(JsonNode node, OutputStream out) throws IOException {
        write(node, out, -1);
    }

    /** Writes a compact or pretty JSON representation to an {@link OutputStream}. */
    public static void write(JsonNode node, OutputStream out, int indent) throws IOException {
        Writer w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 16384);
        write(node, (Appendable) w, indent);
        w.flush();
    }

    /** Returns the compact JSON string. */
    public static String toString(JsonNode node) {
        StringBuilder sb = new StringBuilder(estimateSize(node));
        try {
            write(node, sb, -1, 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return sb.toString();
    }

    /** Returns a pretty-printed JSON string. */
    public static String toPrettyString(JsonNode node, int indent) {
        StringBuilder sb = new StringBuilder(estimateSize(node));
        try {
            write(node, sb, indent > 0 ? indent : 2, 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return sb.toString();
    }

    private static void write(JsonNode node, Appendable out, int indent, int depth) throws IOException {
        if (node instanceof JsonObject obj) {
            writeObject(obj, out, indent, depth);
        } else if (node instanceof JsonArray arr) {
            writeArray(arr, out, indent, depth);
        } else if (node instanceof JsonValue val) {
            writeValue(val, out);
        } else if (node != null) {
            throw new IOException("Unsupported JsonNode type: " + node.getClass().getName());
        }
    }

    private static void writeObject(JsonObject obj, Appendable out, int indent, int depth) throws IOException {
        out.append('{');
        var fields = obj.fields();
        if (fields.isEmpty()) {
            out.append('}');
            return;
        }
        boolean first = true;
        for (var entry : fields.entrySet()) {
            if (!first)
                out.append(',');
            if (indent > 0) {
                out.append('\n');
                pad(out, indent * (depth + 1));
            }
            writeString(entry.getKey(), out);
            out.append(':');
            if (indent > 0)
                out.append(' ');
            write(entry.getValue(), out, indent, depth + 1);
            first = false;
        }
        if (indent > 0) {
            out.append('\n');
            pad(out, indent * depth);
        }
        out.append('}');
    }

    private static void writeArray(JsonArray arr, Appendable out, int indent, int depth) throws IOException {
        out.append('[');
        var elements = arr.elements();
        if (elements.isEmpty()) {
            out.append(']');
            return;
        }
        boolean first = true;
        for (JsonNode element : elements) {
            if (!first)
                out.append(',');
            if (indent > 0) {
                out.append('\n');
                pad(out, indent * (depth + 1));
            }
            write(element, out, indent, depth + 1);
            first = false;
        }
        if (indent > 0) {
            out.append('\n');
            pad(out, indent * depth);
        }
        out.append(']');
    }

    private static void writeValue(JsonValue val, Appendable out) throws IOException {
        Object v = val.value();
        if (v == null) {
            out.append("null");
        } else if (v instanceof String s) {
            writeString(s, out);
        } else if (v instanceof Boolean b) {
            out.append(b ? "true" : "false");
        } else if (v instanceof Number n) {
            out.append(numberToString(n));
        } else {
            writeString(String.valueOf(v), out);
        }
    }

    private static String numberToString(Number n) {
        if (n instanceof BigDecimal bd)
            return plainBigDecimal(bd);
        if (n instanceof BigInteger bi)
            return bi.toString();
        return n.toString();
    }

    //
    // Canonical output (sorted keys, no whitespace)
    //

    /** Returns a deterministic canonical JSON string suitable for hashing. */
    public static String toCanonicalString(JsonNode node) {
        StringBuilder sb = new StringBuilder(estimateSize(node));
        try {
            writeCanonical(node, sb);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return sb.toString();
    }

    /** Writes a deterministic canonical representation to an {@link Appendable}. */
    public static void writeCanonical(JsonNode node, Appendable out) throws IOException {
        if (node instanceof JsonObject obj) {
            List<String> keys = new ArrayList<>(obj.keys());
            keys.sort(String::compareTo);
            out.append('{');
            boolean first = true;
            for (String key : keys) {
                if (!first)
                    out.append(',');
                writeString(key, out);
                out.append(':');
                writeCanonical(obj.field(key), out);
                first = false;
            }
            out.append('}');
        } else if (node instanceof JsonArray arr) {
            out.append('[');
            boolean first = true;
            for (JsonNode element : arr) {
                if (!first)
                    out.append(',');
                writeCanonical(element, out);
                first = false;
            }
            out.append(']');
        } else if (node instanceof JsonValue val) {
            Object v = val.value();
            if (v instanceof Number n)
                out.append(canonicalNumber(n));
            else
                writeValue(val, out);
        } else if (node != null) {
            throw new IOException("Unsupported JsonNode type: " + node.getClass().getName());
        }
    }

    private static String canonicalNumber(Number n) {
        if (n instanceof Integer || n instanceof Long || n instanceof Short || n instanceof Byte)
            return Long.toString(n.longValue());
        if (n instanceof BigInteger bi)
            return bi.toString();
        if (n instanceof BigDecimal bd)
            return plainBigDecimal(bd);
        double d = n.doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d))
            throw new IllegalArgumentException("Cannot canonicalize non-finite number: " + n);
        if (d == 0.0)
            return "0";
        if (d == Math.rint(d) && Math.abs(d) < 1e18)
            return Long.toString((long) d);
        return Double.toString(d);
    }

    private static String plainBigDecimal(BigDecimal bd) {
        BigDecimal stripped = bd.stripTrailingZeros();
        if (stripped.scale() < 0)
            return stripped.toBigInteger().toString();
        return stripped.toPlainString();
    }

    //
    // String escaping
    //

    /** Writes a JSON-escaped, quoted string. */
    public static void writeString(String s, Appendable out) throws IOException {
        out.append('"');
        final int len = s.length();
        int start = 0;
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            String replacement;
            switch (c) {
                case '"' -> replacement = "\\\"";
                case '\\' -> replacement = "\\\\";
                case '\b' -> replacement = "\\b";
                case '\f' -> replacement = "\\f";
                case '\n' -> replacement = "\\n";
                case '\r' -> replacement = "\\r";
                case '\t' -> replacement = "\\t";
                default -> {
                    if (c < 0x20)
                        replacement = unicodeEscape(c);
                    else
                        continue;
                }
            }
            if (i > start)
                out.append(s, start, i);
            out.append(replacement);
            start = i + 1;
        }
        if (start == 0) {
            out.append(s);
        } else if (start < len) {
            out.append(s, start, len);
        }
        out.append('"');
    }

    private static String unicodeEscape(char c) {
        return "\\u00" + HEX[(c >> 4) & 0xF] + "" + HEX[c & 0xF];
    }

    private static int estimateSize(JsonNode node) {
        if (node instanceof JsonObject obj)
            return Math.max(16, obj.size() * 24);
        if (node instanceof JsonArray arr)
            return Math.max(16, arr.size() * 16);
        return 32;
    }

    private static void pad(Appendable out, int count) throws IOException {
        for (int i = 0; i < count; i++)
            out.append(' ');
    }
}
