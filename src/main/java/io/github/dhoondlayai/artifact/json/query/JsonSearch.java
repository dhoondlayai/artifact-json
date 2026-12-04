package io.github.dhoondlayai.artifact.json.query;

import io.github.dhoondlayai.artifact.json.extensions.JsonPointer;
import io.github.dhoondlayai.artifact.json.model.JsonArray;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.model.JsonObject;
import io.github.dhoondlayai.artifact.json.model.JsonValue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * <h2>JsonSearch - deep, allocation-aware search across any JSON tree</h2>
 *
 * <p>
 * Every search is an iterative (non-recursive) depth-first walk that carries an
 * RFC 6901 JSON Pointer for each visited node. Results can therefore be fed
 * directly into {@code JsonPointer} or {@code JsonEdit} without any conversion.
 * </p>
 *
 * <p>
 * The walk is safe for arbitrarily deep documents, preserves document order, and
 * uses {@code SequencedMap.reversed()} / {@code List.reversed()} views so it does
 * not copy child collections while traversing.
 * </p>
 *
 * <h3>Examples:</h3>
 * <pre>{@code
 * // Every node that satisfies a custom condition, with its pointer
 * List<JsonMatch> matches = JsonSearch.all(root, n -> n.asInt() > 100);
 *
 * // Find by field name anywhere in the tree
 * List<JsonMatch> emails = JsonSearch.byKey(root, "email");
 *
 * // Case-insensitive search over string values and field names
 * List<JsonMatch> hits = JsonSearch.containing(root, "error");
 *
 * // All nodes at depth 3, and fast existence checks
 * List<JsonMatch> level3 = JsonSearch.atLevel(root, 3);
 * boolean hasId = JsonSearch.exists(root, n -> false);
 * }</pre>
 *
 * @author artifact-json
 * @version 2.1
 */
public final class JsonSearch {

    private JsonSearch() {
    }

    /**
     * Visitor used by {@link #walk(JsonNode, Visitor)}. Return {@code false} to stop
     * the walk immediately.
     */
    @FunctionalInterface
    public interface Visitor {
        boolean visit(String pointer, JsonNode node);
    }

    //
    // Traversal
    //

    /**
     * Iterative depth-first walk that stops as soon as the visitor returns
     * {@code false}.
     *
     * @param root    starting node (may be {@code null})
     * @param visitor receives (JSON Pointer, node) pairs
     */
    public static void walk(JsonNode root, Visitor visitor) {
        Objects.requireNonNull(visitor, "visitor");
        if (root == null)
            return;

        Deque<Frame> stack = new ArrayDeque<>();
        stack.push(new Frame("", root, 0));
        while (!stack.isEmpty()) {
            Frame frame = stack.pop();
            if (!visitor.visit(frame.pointer, frame.node))
                return;

            if (frame.node instanceof JsonObject obj) {
                for (var entry : obj.fieldsSequenced().reversed().entrySet())
                    stack.push(new Frame(childPointer(frame.pointer, entry.getKey()), entry.getValue(),
                            frame.depth + 1));
            } else if (frame.node instanceof JsonArray arr) {
                List<JsonNode> elements = arr.elements();
                for (int i = elements.size() - 1; i >= 0; i--)
                    stack.push(new Frame(frame.pointer + "/" + i, elements.get(i), frame.depth + 1));
            }
        }
    }

    /** Convenience non-stopping variant of {@link #walk(JsonNode, Visitor)}. */
    public static void forEach(JsonNode root, BiConsumer<String, JsonNode> consumer) {
        Objects.requireNonNull(consumer, "consumer");
        walk(root, (pointer, node) -> {
            consumer.accept(pointer, node);
            return true;
        });
    }

    //
    // Custom predicate searches
    //

    /**
     * Returns every node matching {@code predicate}, in document order.
     */
    public static List<JsonMatch> all(JsonNode root, Predicate<JsonNode> predicate) {
        Objects.requireNonNull(predicate, "predicate");
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (predicate.test(node))
                matches.add(new JsonMatch(pointer, node));
        });
        return matches;
    }

    /**
     * Returns the first matching node, short-circuiting the walk.
     */
    public static Optional<JsonMatch> first(JsonNode root, Predicate<JsonNode> predicate) {
        Objects.requireNonNull(predicate, "predicate");
        JsonMatch[] hit = new JsonMatch[1];
        walk(root, (pointer, node) -> {
            if (predicate.test(node)) {
                hit[0] = new JsonMatch(pointer, node);
                return false;
            }
            return true;
        });
        return Optional.ofNullable(hit[0]);
    }

    /** Returns {@code true} if at least one node matches, short-circuiting. */
    public static boolean exists(JsonNode root, Predicate<JsonNode> predicate) {
        return first(root, predicate).isPresent();
    }

    /** Counts all nodes matching {@code predicate}. */
    public static long count(JsonNode root, Predicate<JsonNode> predicate) {
        Objects.requireNonNull(predicate, "predicate");
        long[] count = { 0 };
        forEach(root, (pointer, node) -> {
            if (predicate.test(node))
                count[0]++;
        });
        return count[0];
    }

    /** Returns the JSON Pointer of every matching node. */
    public static List<String> paths(JsonNode root, Predicate<JsonNode> predicate) {
        List<JsonMatch> matches = all(root, predicate);
        List<String> pointers = new ArrayList<>(matches.size());
        for (JsonMatch match : matches)
            pointers.add(match.path());
        return pointers;
    }

    //
    // Key / value searches
    //

    /**
     * Finds every field named {@code key} at any depth. The result points at the
     * field value, not at the containing object.
     */
    public static List<JsonMatch> byKey(JsonNode root, String key) {
        Objects.requireNonNull(key, "key");
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (node instanceof JsonObject obj) {
                JsonNode value = obj.field(key);
                if (value != null)
                    matches.add(new JsonMatch(childPointer(pointer, key), value));
            }
        });
        return matches;
    }

    /**
     * Finds fields named {@code key} whose scalar text equals {@code value}.
     */
    public static List<JsonMatch> byKeyValue(JsonNode root, String key, String value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (node instanceof JsonObject obj) {
                JsonNode field = obj.field(key);
                if (field != null && value.equals(field.asText()))
                    matches.add(new JsonMatch(childPointer(pointer, key), field));
            }
        });
        return matches;
    }

    /**
     * Finds scalar nodes equal to {@code value}. Numbers are compared numerically
     * (so {@code 1}, {@code 1.0} and {@code 1L} match), everything else by
     * {@link Objects#equals}.
     */
    public static List<JsonMatch> byValue(JsonNode root, Object value) {
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (node instanceof JsonValue scalar && valueEquals(scalar, value))
                matches.add(new JsonMatch(pointer, node));
        });
        return matches;
    }

    /**
     * Case-insensitive substring search over string values only.
     */
    public static List<JsonMatch> byStringContaining(JsonNode root, String text) {
        String needle = normalize(text);
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (node instanceof JsonValue scalar && scalar.value() instanceof String s
                    && lower(s).contains(needle))
                matches.add(new JsonMatch(pointer, node));
        });
        return matches;
    }

    /**
     * Case-insensitive substring search over field names only. The result points at
     * the field value.
     */
    public static List<JsonMatch> byKeyContaining(JsonNode root, String text) {
        String needle = normalize(text);
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (node instanceof JsonObject obj) {
                for (var entry : obj.fields().entrySet()) {
                    if (lower(entry.getKey()).contains(needle))
                        matches.add(new JsonMatch(childPointer(pointer, entry.getKey()), entry.getValue()));
                }
            }
        });
        return matches;
    }

    /**
     * Case-insensitive substring search over both field names and string values.
     */
    public static List<JsonMatch> containing(JsonNode root, String text) {
        String needle = normalize(text);
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (node instanceof JsonValue scalar && scalar.value() instanceof String s
                    && lower(s).contains(needle)) {
                matches.add(new JsonMatch(pointer, node));
            }
            if (node instanceof JsonObject obj) {
                for (var entry : obj.fields().entrySet()) {
                    if (lower(entry.getKey()).contains(needle))
                        matches.add(new JsonMatch(childPointer(pointer, entry.getKey()), entry.getValue()));
                }
            }
        });
        return matches;
    }

    /**
     * Finds numeric nodes in the inclusive range {@code [min, max]}.
     */
    public static List<JsonMatch> numbersBetween(JsonNode root, double min, double max) {
        if (min > max)
            throw new IllegalArgumentException("min must be <= max");
        List<JsonMatch> matches = new ArrayList<>();
        forEach(root, (pointer, node) -> {
            if (node instanceof JsonValue scalar && scalar.value() instanceof Number number) {
                double d = number.doubleValue();
                if (d >= min && d <= max)
                    matches.add(new JsonMatch(pointer, node));
            }
        });
        return matches;
    }

    //
    // Level-based searches
    //

    /**
     * Returns every node at exactly {@code level} (root is level {@code 0}).
     */
    public static List<JsonMatch> atLevel(JsonNode root, int level) {
        if (level < 0)
            throw new IllegalArgumentException("level must be >= 0");
        List<JsonMatch> matches = new ArrayList<>();
        if (root == null)
            return matches;

        Deque<Frame> stack = new ArrayDeque<>();
        stack.push(new Frame("", root, 0));
        while (!stack.isEmpty()) {
            Frame frame = stack.pop();
            if (frame.depth == level) {
                matches.add(new JsonMatch(frame.pointer, frame.node));
                continue;
            }
            if (frame.node instanceof JsonObject obj) {
                for (var entry : obj.fieldsSequenced().reversed().entrySet())
                    stack.push(new Frame(childPointer(frame.pointer, entry.getKey()), entry.getValue(),
                            frame.depth + 1));
            } else if (frame.node instanceof JsonArray arr) {
                List<JsonNode> elements = arr.elements();
                for (int i = elements.size() - 1; i >= 0; i--)
                    stack.push(new Frame(frame.pointer + "/" + i, elements.get(i), frame.depth + 1));
            }
        }
        return matches;
    }

    /** Returns only the objects at exactly {@code level}. */
    public static List<JsonMatch> objectsAtLevel(JsonNode root, int level) {
        List<JsonMatch> matches = new ArrayList<>();
        for (JsonMatch match : atLevel(root, level)) {
            if (match.node() instanceof JsonObject)
                matches.add(match);
        }
        return matches;
    }

    /** Returns only the arrays at exactly {@code level}. */
    public static List<JsonMatch> arraysAtLevel(JsonNode root, int level) {
        List<JsonMatch> matches = new ArrayList<>();
        for (JsonMatch match : atLevel(root, level)) {
            if (match.node() instanceof JsonArray)
                matches.add(match);
        }
        return matches;
    }

    //
    // Helpers
    //

    private static String childPointer(String parent, String key) {
        return parent + "/" + JsonPointer.escape(key);
    }

    private static boolean valueEquals(JsonValue scalar, Object expected) {
        Object actual = scalar.value();
        if (actual instanceof Number a && expected instanceof Number e)
            return Double.compare(a.doubleValue(), e.doubleValue()) == 0;
        return Objects.equals(actual, expected);
    }

    private static String normalize(String text) {
        Objects.requireNonNull(text, "text");
        return lower(text);
    }

    private static String lower(String value) {
        return value.toLowerCase(Locale.ROOT);
    }

    private record Frame(String pointer, JsonNode node, int depth) {
    }
}
