package io.github.dhoondlayai.artifact.json.extensions;

import io.github.dhoondlayai.artifact.json.exception.JsonPatchException;
import io.github.dhoondlayai.artifact.json.model.*;

/**
 * <h2>JsonPatch â€” Apply RFC 6902 Patches and RFC 7386 Merge Patches</h2>
 *
 * <p>
 * {@link JsonPatchGenerator} can <i>produce</i> a patch; this class can
 * <i>apply</i> one. Operations are applied to a deep copy, so the original
 * document is never mutated. All RFC 6902 operations are supported:
 * {@code add}, {@code remove}, {@code replace}, {@code move}, {@code copy},
 * and {@code test}.
 * </p>
 *
 * <h3>Example:</h3>
 * <pre>{@code
 * JsonArray patch = JsonPatchGenerator.generatePatch(oldDoc, newDoc);
 * JsonNode patched = JsonPatch.apply(oldDoc, patch);
 *
 * JsonNode merged = JsonPatch.mergePatch(oldDoc, JsonPatch.parseMergePatch("{...}"));
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonPatch {

    private JsonPatch() {
    }

    /** Applies an RFC 6902 patch array to a deep copy of {@code target}. */
    public static JsonNode apply(JsonNode target, JsonArray patch) {
        JsonNode doc = target == null ? new JsonValue(null) : target.deepCopy();
        for (JsonNode opNode : patch) {
            if (!(opNode instanceof JsonObject op))
                throw new JsonPatchException("Each patch operation must be a JSON object");
            String operation = requireString(op, "op");
            String path = requireString(op, "path");
            switch (operation) {
                case "add" -> doc = add(doc, path, requireValue(op));
                case "remove" -> doc = remove(doc, path);
                case "replace" -> doc = replace(doc, path, requireValue(op));
                case "move" -> {
                    String from = requireString(op, "from");
                    JsonNode value = JsonPointer.resolve(doc, from);
                    doc = remove(doc, from);
                    doc = add(doc, path, value);
                }
                case "copy" -> {
                    String from = requireString(op, "from");
                    JsonNode value = JsonPointer.resolve(doc, from).deepCopy();
                    doc = add(doc, path, value);
                }
                case "test" -> {
                    JsonNode actual = JsonPointer.resolve(doc, path);
                    if (!actual.deepEquals(requireValue(op)))
                        throw new JsonPatchException(path, "test operation failed");
                }
                default -> throw new JsonPatchException("Unknown patch operation '" + operation + "'");
            }
        }
        return doc;
    }

    /**
     * Applies an RFC 7386 JSON Merge Patch.
     * Objects merge recursively; a JSON {@code null} value deletes the key.
     */
    public static JsonNode mergePatch(JsonNode target, JsonNode patch) {
        if (!(patch instanceof JsonObject patchObj)) {
            return patch == null ? new JsonValue(null) : patch.deepCopy();
        }
        JsonObject result = target instanceof JsonObject t ? t.deepCopy() : new JsonObject();
        for (var entry : patchObj.fields().entrySet()) {
            String key = entry.getKey();
            JsonNode value = entry.getValue();
            if (value.isNull()) {
                result.remove(key);
            } else {
                result.put(key, mergePatch(result.field(key), value));
            }
        }
        return result;
    }

    //
    // Operations
    //

    private static JsonNode add(JsonNode doc, String path, JsonNode value) {
        if (path.isEmpty())
            return value.deepCopy();
        String[] tokens = JsonPointer.parse(path);
        addAt(doc, tokens, 0, value, path);
        return doc;
    }

    private static void addAt(JsonNode current, String[] tokens, int index, JsonNode value, String path) {
        String token = tokens[index];
        boolean last = index == tokens.length - 1;

        if (current instanceof JsonObject obj) {
            if (last) {
                obj.put(token, value.deepCopy());
                return;
            }
            JsonNode child = requireChild(obj.field(token), path, token);
            addAt(child, tokens, index + 1, value, path);
            return;
        }

        if (current instanceof JsonArray arr) {
            if (last) {
                if (token.equals("-")) {
                    arr.add(value.deepCopy());
                    return;
                }
                int i = JsonPointer.arrayIndex(token, path);
                if (i < 0 || i > arr.size())
                    throw new JsonPatchException(path, "array index out of bounds: " + token);
                arr.addAt(i, value.deepCopy());
                return;
            }
            int i = JsonPointer.arrayIndex(token, path);
            if (i < 0 || i >= arr.size())
                throw new JsonPatchException(path, "array index out of bounds: " + token);
            addAt(arr.element(i), tokens, index + 1, value, path);
            return;
        }

        throw new JsonPatchException(path, "cannot add to a scalar at '" + token + "'");
    }

    private static JsonNode remove(JsonNode doc, String path) {
        if (path.isEmpty())
            throw new JsonPatchException(path, "cannot remove the root document");
        String[] tokens = JsonPointer.parse(path);
        JsonNode parent = parent(doc, tokens, path);
        String token = tokens[tokens.length - 1];

        if (parent instanceof JsonObject obj) {
            if (obj.field(token) == null)
                throw new JsonPatchException(path, "no value at '" + token + "'");
            obj.remove(token);
            return doc;
        }
        if (parent instanceof JsonArray arr) {
            int i = JsonPointer.arrayIndex(token, path);
            if (i < 0 || i >= arr.size())
                throw new JsonPatchException(path, "array index out of bounds: " + token);
            arr.remove(i);
            return doc;
        }
        throw new JsonPatchException(path, "cannot remove from a scalar");
    }

    private static JsonNode replace(JsonNode doc, String path, JsonNode value) {
        if (path.isEmpty())
            return value.deepCopy();
        String[] tokens = JsonPointer.parse(path);
        JsonNode parent = parent(doc, tokens, path);
        String token = tokens[tokens.length - 1];

        if (parent instanceof JsonObject obj) {
            if (obj.field(token) == null)
                throw new JsonPatchException(path, "no value to replace at '" + token + "'");
            obj.put(token, value.deepCopy());
            return doc;
        }
        if (parent instanceof JsonArray arr) {
            int i = JsonPointer.arrayIndex(token, path);
            if (i < 0 || i >= arr.size())
                throw new JsonPatchException(path, "array index out of bounds: " + token);
            arr.set(i, value.deepCopy());
            return doc;
        }
        throw new JsonPatchException(path, "cannot replace in a scalar");
    }

    private static JsonNode parent(JsonNode doc, String[] tokens, String path) {
        JsonNode current = doc;
        for (int i = 0; i < tokens.length - 1; i++) {
            String token = tokens[i];
            if (current instanceof JsonObject obj) {
                current = requireChild(obj.field(token), path, token);
            } else if (current instanceof JsonArray arr) {
                int idx = JsonPointer.arrayIndex(token, path);
                if (idx < 0 || idx >= arr.size())
                    throw new JsonPatchException(path, "array index out of bounds: " + token);
                current = arr.element(idx);
            } else {
                throw new JsonPatchException(path, "cannot traverse into a scalar at '" + token + "'");
            }
        }
        return current;
    }

    private static JsonNode requireChild(JsonNode child, String path, String token) {
        if (child == null)
            throw new JsonPatchException(path, "no value at '" + token + "'");
        return child;
    }

    private static String requireString(JsonObject op, String field) {
        JsonNode value = op.field(field);
        if (value == null || !value.isString())
            throw new JsonPatchException("Patch operation requires a string '" + field + "'");
        return value.asText();
    }

    private static JsonNode requireValue(JsonObject op) {
        JsonNode value = op.field("value");
        if (value == null)
            throw new JsonPatchException("Patch operation requires a 'value' member");
        return value;
    }
}
