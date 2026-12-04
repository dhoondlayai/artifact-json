package io.github.dhoondlayai.artifact.json.extensions;

import io.github.dhoondlayai.artifact.json.exception.JsonPathException;
import io.github.dhoondlayai.artifact.json.model.JsonArray;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.model.JsonObject;
import io.github.dhoondlayai.artifact.json.model.JsonValue;
import io.github.dhoondlayai.artifact.json.query.JsonMatch;
import io.github.dhoondlayai.artifact.json.query.JsonSearch;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * <h2>JsonEdit - deep, path-based mutation in one call</h2>
 *
 * <p>
 * {@code JsonEdit} creates missing intermediate objects/arrays automatically, so a
 * single call can set a value ten levels deep without manual null checks. Paths use
 * RFC 6901 JSON Pointer syntax ({@code "/a/b/0/c"}, with {@code "-"} meaning
 * "append to array").
 * </p>
 *
 * <p>
 * Objects and arrays are mutated in place. When the document root itself is replaced
 * (for example a {@code null} root or an empty pointer), the method returns the new
 * root; always use the returned value.
 * </p>
 *
 * <h3>Examples:</h3>
 * <pre>{@code
 * // Creates {"store":{"books":[{"title":"Dune"}]}}
 * root = JsonEdit.set(root, "/store/books/0/title", new JsonValue("Dune"));
 *
 * // Append to an array, creating it if needed
 * root = JsonEdit.append(root, "/store/books", new JsonValue("Dune"));
 *
 * // Edit every object at a given depth
 * int changed = JsonEdit.putAtLevel(root, 3, "currency", new JsonValue("USD"));
 *
 * // Replace a node with a computed value
 * root = JsonEdit.transform(root, "/user/name", n -> new JsonValue(n.asText().toUpperCase()));
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonEdit {

    private JsonEdit() {
    }

    //
    // Set / replace
    //

    /**
     * Sets the value at {@code pointer}, creating intermediate containers as needed.
     * Returns the (possibly new) document root.
     */
    public static JsonNode set(JsonNode root, String pointer, JsonNode value) {
        Objects.requireNonNull(pointer, "pointer");
        Objects.requireNonNull(value, "value");
        String[] tokens = JsonPointer.parse(pointer);
        if (tokens.length == 0)
            return value;

        if (root == null)
            root = newContainer(tokens[0]);
        JsonNode current = root;
        for (int i = 0; i < tokens.length - 1; i++)
            current = descend(current, tokens[i], tokens[i + 1], pointer);
        attach(current, tokens[tokens.length - 1], value, pointer, false);
        return root;
    }

    /** Convenience overload wrapping a {@link String}. */
    public static JsonNode set(JsonNode root, String pointer, String value) {
        return set(root, pointer, new JsonValue(value));
    }

    /** Convenience overload wrapping a {@link Number}. */
    public static JsonNode set(JsonNode root, String pointer, Number value) {
        return set(root, pointer, new JsonValue(value));
    }

    /** Convenience overload wrapping a {@code boolean}. */
    public static JsonNode set(JsonNode root, String pointer, boolean value) {
        return set(root, pointer, new JsonValue(value));
    }

    /**
     * Applies {@code transformer} to the node at {@code pointer}. Missing paths are
     * created as empty objects before the transformer runs.
     */
    public static JsonNode transform(JsonNode root, String pointer, UnaryOperator<JsonNode> transformer) {
        Objects.requireNonNull(transformer, "transformer");
        JsonNode existing = JsonPointer.resolveOptional(root, pointer)
                .orElseGet(() -> new JsonObject());
        return set(root, pointer, transformer.apply(existing));
    }

    //
    // Insert / append
    //

    /**
     * Inserts {@code value} at an array index (shifting elements right) or puts it
     * into an object. The special token {@code "-"} appends.
     */
    public static JsonNode insert(JsonNode root, String pointer, JsonNode value) {
        Objects.requireNonNull(pointer, "pointer");
        Objects.requireNonNull(value, "value");
        String[] tokens = JsonPointer.parse(pointer);
        if (tokens.length == 0)
            return value;

        if (root == null)
            root = newContainer(tokens[0]);
        JsonNode current = root;
        for (int i = 0; i < tokens.length - 1; i++)
            current = descend(current, tokens[i], tokens[i + 1], pointer);
        attach(current, tokens[tokens.length - 1], value, pointer, true);
        return root;
    }

    /** Convenience overload wrapping a {@link String}. */
    public static JsonNode insert(JsonNode root, String pointer, String value) {
        return insert(root, pointer, new JsonValue(value));
    }

    /** Convenience overload wrapping a {@link Number}. */
    public static JsonNode insert(JsonNode root, String pointer, Number value) {
        return insert(root, pointer, new JsonValue(value));
    }

    /** Convenience overload wrapping a {@code boolean}. */
    public static JsonNode insert(JsonNode root, String pointer, boolean value) {
        return insert(root, pointer, new JsonValue(value));
    }

    /**
     * Appends {@code value} to the array at {@code pointer}, creating the array (and
     * any missing parents) when needed.
     */
    public static JsonNode append(JsonNode root, String pointer, JsonNode value) {
        Objects.requireNonNull(pointer, "pointer");
        Objects.requireNonNull(value, "value");
        String[] tokens = JsonPointer.parse(pointer);
        if (tokens.length == 0) {
            if (root instanceof JsonArray array) {
                array.add(value);
                return root;
            }
            throw new JsonPathException(pointer, "root is not an array");
        }
        if (root == null)
            root = newContainer(tokens[0]);
        JsonNode current = root;
        for (int i = 0; i < tokens.length - 1; i++)
            current = descend(current, tokens[i], tokens[i + 1], pointer);
        String last = tokens[tokens.length - 1];
        JsonArray target = childArray(current, last, pointer);
        target.add(value);
        return root;
    }

    /** Convenience overload wrapping a {@link String}. */
    public static JsonNode append(JsonNode root, String pointer, String value) {
        return append(root, pointer, new JsonValue(value));
    }

    /** Convenience overload wrapping a {@link Number}. */
    public static JsonNode append(JsonNode root, String pointer, Number value) {
        return append(root, pointer, new JsonValue(value));
    }

    /** Convenience overload wrapping a {@code boolean}. */
    public static JsonNode append(JsonNode root, String pointer, boolean value) {
        return append(root, pointer, new JsonValue(value));
    }

    //
    // Remove
    //

    /**
     * Removes the field/element at {@code pointer}. Returns the (possibly new) root.
     */
    public static JsonNode remove(JsonNode root, String pointer) {
        Objects.requireNonNull(pointer, "pointer");
        String[] tokens = JsonPointer.parse(pointer);
        if (tokens.length == 0)
            return null;

        JsonNode parent = root;
        for (int i = 0; i < tokens.length - 1; i++) {
            parent = existingChild(parent, tokens[i], pointer);
        }
        String last = tokens[tokens.length - 1];
        if (parent instanceof JsonObject obj) {
            if (!obj.containsKey(last))
                throw new JsonPathException(pointer, "no such field '" + last + "'");
            obj.remove(last);
        } else if (parent instanceof JsonArray arr) {
            arr.remove(parseIndex(last, arr.size(), false, pointer));
        } else {
            throw new JsonPathException(pointer, "cannot remove from a scalar");
        }
        return root;
    }

    //
    // Ensure / locate containers
    //

    /**
     * Returns the object at {@code pointer}, creating it (and missing parents) when
     * necessary. A non-object value at the path is replaced by an empty object.
     */
    public static JsonObject ensureObject(JsonNode root, String pointer) {
        Objects.requireNonNull(root, "root");
        JsonNode existing = JsonPointer.resolveOptional(root, pointer).orElse(null);
        if (existing instanceof JsonObject obj)
            return obj;
        JsonNode updated = set(root, pointer, new JsonObject());
        JsonNode result = JsonPointer.resolve(updated, pointer);
        if (result instanceof JsonObject obj)
            return obj;
        throw new JsonPathException(pointer, "could not create object");
    }

    /**
     * Returns the array at {@code pointer}, creating it (and missing parents) when
     * necessary. A non-array value at the path is replaced by an empty array.
     */
    public static JsonArray ensureArray(JsonNode root, String pointer) {
        Objects.requireNonNull(root, "root");
        JsonNode existing = JsonPointer.resolveOptional(root, pointer).orElse(null);
        if (existing instanceof JsonArray arr)
            return arr;
        JsonNode updated = set(root, pointer, new JsonArray());
        JsonNode result = JsonPointer.resolve(updated, pointer);
        if (result instanceof JsonArray arr)
            return arr;
        throw new JsonPathException(pointer, "could not create array");
    }

    //
    // Nth-level operations
    //

    /**
     * Puts {@code key}/{@code value} into every object at exactly {@code level}.
     *
     * @return the number of objects that were modified
     */
    public static int putAtLevel(JsonNode root, int level, String key, JsonNode value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        int changed = 0;
        for (JsonMatch match : JsonSearch.objectsAtLevel(root, level)) {
            ((JsonObject) match.node()).put(key, value);
            changed++;
        }
        return changed;
    }

    /**
     * Appends {@code value} to every array at exactly {@code level}.
     *
     * @return the number of arrays that were modified
     */
    public static int addAtLevel(JsonNode root, int level, JsonNode value) {
        Objects.requireNonNull(value, "value");
        int changed = 0;
        for (JsonMatch match : JsonSearch.arraysAtLevel(root, level)) {
            ((JsonArray) match.node()).add(value);
            changed++;
        }
        return changed;
    }

    /**
     * Finds the direct field {@code key} of every object at exactly {@code level}.
     * Unlike {@link JsonSearch#byKey(JsonNode, String)} this does not recurse below
     * the requested level.
     */
    public static List<JsonMatch> fieldsAtLevel(JsonNode root, int level, String key) {
        Objects.requireNonNull(key, "key");
        List<JsonMatch> matches = new ArrayList<>();
        for (JsonMatch match : JsonSearch.objectsAtLevel(root, level)) {
            JsonNode value = ((JsonObject) match.node()).field(key);
            if (value != null)
                matches.add(new JsonMatch(match.path() + "/" + JsonPointer.escape(key), value));
        }
        return matches;
    }

    //
    // Internals
    //

    private static JsonNode descend(JsonNode current, String token, String nextToken, String pointer) {
        if (current instanceof JsonObject obj) {
            JsonNode child = obj.field(token);
            if (!isContainer(child)) {
                child = newContainer(nextToken);
                obj.put(token, child);
            }
            return child;
        }
        if (current instanceof JsonArray arr) {
            int index = parseIndex(token, arr.size(), true, pointer);
            if (index == arr.size()) {
                JsonNode child = newContainer(nextToken);
                arr.add(child);
                return child;
            }
            JsonNode child = arr.element(index);
            if (!isContainer(child)) {
                child = newContainer(nextToken);
                arr.set(index, child);
            }
            return child;
        }
        throw new JsonPathException(pointer, "cannot descend into a scalar at '" + token + "'");
    }

    private static JsonNode existingChild(JsonNode current, String token, String pointer) {
        if (current instanceof JsonObject obj) {
            JsonNode child = obj.field(token);
            if (child == null)
                throw new JsonPathException(pointer, "no such field '" + token + "'");
            return child;
        }
        if (current instanceof JsonArray arr) {
            return arr.element(parseIndex(token, arr.size(), false, pointer));
        }
        throw new JsonPathException(pointer, "cannot descend into a scalar at '" + token + "'");
    }

    private static void attach(JsonNode current, String token, JsonNode value, String pointer, boolean insert) {
        if (current instanceof JsonObject obj) {
            obj.put(token, value);
            return;
        }
        if (current instanceof JsonArray arr) {
            int index = parseIndex(token, arr.size(), true, pointer);
            if (insert)
                arr.addAt(index, value);
            else if (index == arr.size())
                arr.add(value);
            else
                arr.set(index, value);
            return;
        }
        throw new JsonPathException(pointer, "cannot attach a value to a scalar");
    }

    private static JsonArray childArray(JsonNode current, String token, String pointer) {
        if (current instanceof JsonObject obj) {
            JsonNode child = obj.field(token);
            if (child instanceof JsonArray arr)
                return arr;
            if (child == null || child.isNull()) {
                JsonArray created = new JsonArray();
                obj.put(token, created);
                return created;
            }
            throw new JsonPathException(pointer, "target is not an array");
        }
        if (current instanceof JsonArray arr) {
            int index = parseIndex(token, arr.size(), true, pointer);
            if (index == arr.size()) {
                JsonArray created = new JsonArray();
                arr.add(created);
                return created;
            }
            JsonNode child = arr.element(index);
            if (child instanceof JsonArray nested)
                return nested;
            if (child == null || child.isNull()) {
                JsonArray created = new JsonArray();
                arr.set(index, created);
                return created;
            }
            throw new JsonPathException(pointer, "target is not an array");
        }
        throw new JsonPathException(pointer, "target is not an array");
    }

    private static JsonNode newContainer(String token) {
        return isIndex(token) ? new JsonArray() : new JsonObject();
    }

    private static boolean isContainer(JsonNode node) {
        return node instanceof JsonObject || node instanceof JsonArray;
    }

    private static boolean isIndex(String token) {
        if ("-".equals(token))
            return true;
        if (token.isEmpty())
            return false;
        for (int i = 0; i < token.length(); i++) {
            if (!Character.isDigit(token.charAt(i)))
                return false;
        }
        return true;
    }

    private static int parseIndex(String token, int size, boolean allowEnd, String pointer) {
        if ("-".equals(token)) {
            if (!allowEnd)
                throw new JsonPathException(pointer, "'-' is only valid when appending");
            return size;
        }
        int index;
        try {
            index = Integer.parseInt(token);
        } catch (NumberFormatException e) {
            throw new JsonPathException(pointer, "'" + token + "' is not an array index");
        }
        int max = allowEnd ? size : size - 1;
        if (index < 0 || index > max)
            throw new JsonPathException(pointer, "array index " + index + " out of bounds [0," + max + "]");
        return index;
    }
}
