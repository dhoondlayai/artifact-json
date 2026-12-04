package io.github.dhoondlayai.artifact.json.extensions;

import io.github.dhoondlayai.artifact.json.exception.JsonPathException;
import io.github.dhoondlayai.artifact.json.model.*;

import java.util.Optional;

/**
 * <h2>JsonPointer â€” RFC 6901 JSON Pointer</h2>
 *
 * <p>
 * Resolves and escapes standard JSON Pointer expressions such as
 * {@code "/store/books/0/title"}. Unlike the dot-path helper on
 * {@link JsonNode}, JSON Pointer is the standard used by JSON Patch, JSON
 * Schema, and most REST APIs.
 * </p>
 *
 * <h3>Example:</h3>
 * <pre>{@code
 * JsonNode title = JsonPointer.resolve(root, "/store/books/0/title");
 * Optional<JsonNode> safe = JsonPointer.resolveOptional(root, "/missing/path");
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonPointer {

    private JsonPointer() {
    }

    /** Resolves a pointer to a node. Throws if the pointer is malformed or missing. */
    public static JsonNode resolve(JsonNode root, String pointer) {
        String[] tokens = parse(pointer);
        JsonNode current = root;
        for (String token : tokens) {
            current = child(current, token, pointer);
        }
        return current;
    }

    /** Resolves a pointer, returning {@link Optional#empty()} when the path is missing. */
    public static Optional<JsonNode> resolveOptional(JsonNode root, String pointer) {
        try {
            return Optional.ofNullable(resolve(root, pointer));
        } catch (JsonPathException e) {
            return Optional.empty();
        }
    }

    /** Escapes a single reference token ({@code ~} â†’ {@code ~0}, {@code /} â†’ {@code ~1}). */
    public static String escape(String token) {
        return token.replace("~", "~0").replace("/", "~1");
    }

    /** Unescapes a single reference token. */
    public static String unescape(String token) {
        return token.replace("~1", "/").replace("~0", "~");
    }

    /**
     * Splits a pointer into unescaped reference tokens.
     * An empty pointer refers to the whole document and yields zero tokens.
     */
    public static String[] parse(String pointer) {
        if (pointer == null)
            throw new JsonPathException("null", "JSON Pointer must not be null");
        if (pointer.isEmpty())
            return new String[0];
        if (pointer.charAt(0) != '/')
            throw new JsonPathException(pointer, "JSON Pointer must start with '/'");
        String[] raw = pointer.substring(1).split("/", -1);
        for (int i = 0; i < raw.length; i++)
            raw[i] = unescape(raw[i]);
        return raw;
    }

    private static JsonNode child(JsonNode node, String token, String pointer) {
        if (node == null)
            throw new JsonPatchMissing(pointer, token);
        if (node instanceof JsonObject obj) {
            JsonNode value = obj.field(token);
            if (value == null)
                throw new JsonPatchMissing(pointer, token);
            return value;
        }
        if (node instanceof JsonArray arr) {
            int index = arrayIndex(token, pointer);
            if (index < 0 || index >= arr.size())
                throw new JsonPatchMissing(pointer, token);
            return arr.element(index);
        }
        throw new JsonPathException(pointer, "cannot traverse into a scalar at '" + token + "'");
    }

    static int arrayIndex(String token, String pointer) {
        if (token.isEmpty())
            throw new JsonPathException(pointer, "empty array index");
        if (token.length() > 1 && token.charAt(0) == '0')
            throw new JsonPathException(pointer, "array index must not have leading zeros: " + token);
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException e) {
            throw new JsonPathException(pointer, "invalid array index: " + token);
        }
    }

    /** Internal sentinel-style exception used to make resolveOptional allocation-free on misses. */
    static final class JsonPatchMissing extends JsonPathException {
        JsonPatchMissing(String pointer, String token) {
            super(pointer, "no value at '" + token + "'");
        }
    }
}
