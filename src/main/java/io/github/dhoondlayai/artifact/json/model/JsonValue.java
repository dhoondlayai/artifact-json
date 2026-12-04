package io.github.dhoondlayai.artifact.json.model;

/**
 * <h2>JsonValue â€” Leaf Node for Primitives</h2>
 *
 * <p>
 * Represents a JSON scalar value: {@link String}, {@link Number},
 * {@link Boolean}, or {@code null}. Implemented as a Java record for
 * structural immutability and value-based equality.
 * </p>
 *
 * <h3>Supported Types:</h3>
 * <ul>
 * <li>{@code null} â†’ JSON {@code null}</li>
 * <li>{@link String} â†’ JSON {@code "text"}</li>
 * <li>{@link Number} â†’ JSON {@code 42}, {@code 3.14}</li>
 * <li>{@link Boolean} â†’ JSON {@code true} / {@code false}</li>
 * </ul>
 *
 * <h3>Examples:</h3>
 * 
 * <pre>{@code
 * JsonValue name = new JsonValue("Alice");
 * JsonValue age = new JsonValue(30);
 * JsonValue active = new JsonValue(true);
 * JsonValue missing = new JsonValue(null);
 *
 * name.isString(); // true
 * age.isNumber(); // true
 * missing.isNull(); // true
 *
 * age.asInt(); // 30
 * name.asText(); // "Alice"
 * }</pre>
 *
 * @author artifact-json
 * @version 2.0
 */
public record JsonValue(Object value) implements JsonNode {

    /** Shared immutable {@code true} node — reused by the parser to avoid allocations. */
    public static final JsonValue TRUE = new JsonValue(Boolean.TRUE);

    /** Shared immutable {@code false} node — reused by the parser to avoid allocations. */
    public static final JsonValue FALSE = new JsonValue(Boolean.FALSE);

    /** Shared immutable JSON {@code null} node — reused by the parser to avoid allocations. */
    public static final JsonValue NULL = new JsonValue(null);

    /**
     * Compact constructor that validates the type of the wrapped value.
     * Only {@code String}, {@code Number}, {@code Boolean}, and {@code null}
     * are valid JSON primitive types.
     *
     * @throws IllegalArgumentException for unsupported types
     */
    public JsonValue {
        if (value != null && !(value instanceof String || value instanceof Number || value instanceof Boolean)) {
            throw new IllegalArgumentException(
                    "Invalid JSON value type: " + value.getClass().getName()
                            + ". Only String, Number, Boolean or null are allowed.");
        }
    }

    //
    // Serialization
    //

    /**
     * Serializes this value to a JSON-conformant string.
     * Strings are quoted and special characters are escaped.
     * Numbers and booleans are written as-is. {@code null} â†’ {@code null}.
     */
    @Override
    public String toString() {
        if (value == null)
            return "null";
        if (value instanceof String s)
            return "\"" + JsonEscape.escape(s) + "\"";
        return String.valueOf(value);
    }

    @Override
    public JsonNode deepCopy() {
        return new JsonValue(value);
    }
}
