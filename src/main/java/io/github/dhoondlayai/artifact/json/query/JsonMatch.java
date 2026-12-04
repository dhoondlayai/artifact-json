package io.github.dhoondlayai.artifact.json.query;

import io.github.dhoondlayai.artifact.json.model.JsonNode;

import java.util.Objects;

/**
 * A node located by {@link JsonSearch}.
 *
 * <p>
 * {@code path} is an RFC 6901 JSON Pointer (for example
 * {@code "/store/books/0/title"}), so it can be passed straight to
 * {@code JsonPointer} or {@code JsonEdit}. The root node has an empty path.
 * </p>
 *
 * @param path RFC 6901 JSON Pointer of the matched node
 * @param node the matched node
 */
public record JsonMatch(String path, JsonNode node) {

    public JsonMatch {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(node, "node");
    }
}
