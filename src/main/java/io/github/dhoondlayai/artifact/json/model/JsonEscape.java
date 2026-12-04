package io.github.dhoondlayai.artifact.json.model;

/**
 * Internal, allocation-conscious RFC 8259 string escaper.
 * Shared by {@link JsonValue} and {@link JsonObject} so the hot serialization
 * path never touches {@link java.util.Formatter} or {@code String.format}.
 */
final class JsonEscape {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private JsonEscape() {
    }

    static String escape(String s) {
        if (s.isEmpty())
            return s;
        final int len = s.length();
        StringBuilder sb = null;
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
            if (sb == null)
                sb = new StringBuilder(len + 16);
            if (i > start)
                sb.append(s, start, i);
            sb.append(replacement);
            start = i + 1;
        }
        if (sb == null)
            return s;
        if (start < len)
            sb.append(s, start, len);
        return sb.toString();
    }

    private static String unicodeEscape(char c) {
        return "\\u00" + HEX[(c >> 4) & 0xF] + HEX[c & 0xF];
    }
}
