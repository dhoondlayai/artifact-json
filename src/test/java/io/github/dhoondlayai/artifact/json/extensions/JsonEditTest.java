package io.github.dhoondlayai.artifact.json.extensions;

import io.github.dhoondlayai.artifact.json.exception.JsonPathException;
import io.github.dhoondlayai.artifact.json.model.JsonArray;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.model.JsonObject;
import io.github.dhoondlayai.artifact.json.model.JsonValue;
import io.github.dhoondlayai.artifact.json.query.JsonMatch;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JsonEdit deep mutation")
class JsonEditTest {

    private static JsonNode parse(String json) {
        return FastJsonEngine.parse(json);
    }

    @Test
    @DisplayName("set creates missing objects and arrays along the path")
    void setCreatesContainers() {
        JsonNode root = new JsonObject();
        JsonNode result = JsonEdit.set(root, "/store/books/0/title", "Dune");
        assertEquals("Dune", JsonPointer.resolve(result, "/store/books/0/title").asText());
        assertInstanceOf(JsonObject.class, result.get("store"));
        assertInstanceOf(JsonArray.class, result.get("store").get("books"));
    }

    @Test
    @DisplayName("set replaces a scalar with the required container")
    void setReplacesScalar() {
        JsonNode root = parse("{\"a\":1}");
        JsonEdit.set(root, "/a/b", 2);
        assertEquals(2, JsonPointer.resolve(root, "/a/b").asInt());
    }

    @Test
    @DisplayName("an empty pointer replaces the document root")
    void setRoot() {
        JsonNode replaced = JsonEdit.set(parse("{}"), "", "value");
        assertEquals("value", replaced.asText());
    }

    @Test
    @DisplayName("a null root is created as an object or array from the first token")
    void setNullRoot() {
        JsonNode objectRoot = JsonEdit.set(null, "/a/0", true);
        assertInstanceOf(JsonObject.class, objectRoot);
        assertEquals(true, JsonPointer.resolve(objectRoot, "/a/0").asBoolean());

        JsonNode arrayRoot = JsonEdit.set(null, "/0", 1);
        assertInstanceOf(JsonArray.class, arrayRoot);
        assertEquals(1, arrayRoot.get(0).asInt());
    }

    @Test
    @DisplayName("append creates the target array and appends values")
    void append() {
        JsonNode root = new JsonObject();
        JsonEdit.append(root, "/tags", "a");
        JsonEdit.append(root, "/tags", "b");
        assertEquals("[\"a\",\"b\"]", root.get("tags").toString());
    }

    @Test
    @DisplayName("append works on nested arrays and rejects scalar targets")
    void appendNestedAndScalar() {
        JsonNode root = parse("{\"a\":{\"b\":[]}}");
        JsonEdit.append(root, "/a/b", 1);
        assertEquals("[1]", root.get("a").get("b").toString());

        JsonNode scalar = parse("{\"a\":1}");
        assertThrows(JsonPathException.class, () -> JsonEdit.append(scalar, "/a", 2));
    }

    @Test
    @DisplayName("insert shifts array elements and supports '-' append")
    void insert() {
        JsonNode root = parse("[1,2,3]");
        JsonEdit.insert(root, "/1", new JsonValue(9));
        assertEquals("[1,9,2,3]", root.toString());
        JsonEdit.insert(root, "/-", new JsonValue(4));
        assertEquals("[1,9,2,3,4]", root.toString());
    }

    @Test
    @DisplayName("insert puts a field into an object")
    void insertIntoObject() {
        JsonNode root = parse("{\"a\":1}");
        JsonEdit.insert(root, "/b", new JsonValue(2));
        assertEquals("{\"a\":1,\"b\":2}", root.toString());
    }

    @Test
    @DisplayName("remove deletes fields, elements, and the root")
    void remove() {
        JsonNode root = parse("{\"a\":{\"b\":1},\"arr\":[1,2]}");
        JsonEdit.remove(root, "/a/b");
        assertFalse(((JsonObject) root.get("a")).containsKey("b"));
        JsonEdit.remove(root, "/arr/0");
        assertEquals("[2]", root.get("arr").toString());
        assertNull(JsonEdit.remove(root, ""));
    }

    @Test
    @DisplayName("remove fails on missing paths and invalid indices")
    void removeMissing() {
        JsonNode root = parse("{\"a\":[1]}");
        assertThrows(JsonPathException.class, () -> JsonEdit.remove(root, "/nope"));
        assertThrows(JsonPathException.class, () -> JsonEdit.remove(root, "/a/5"));
        assertThrows(JsonPathException.class, () -> JsonEdit.remove(root, "/a/x"));
    }

    @Test
    @DisplayName("set and insert validate array indices")
    void invalidIndices() {
        JsonNode root = parse("[1]");
        assertThrows(JsonPathException.class, () -> JsonEdit.set(root, "/3", 1));
        assertThrows(JsonPathException.class, () -> JsonEdit.set(root, "/x", 1));
        assertThrows(JsonPathException.class, () -> JsonEdit.insert(root, "/5", 1));
    }

    @Test
    @DisplayName("ensureObject and ensureArray create or return the target container")
    void ensureContainers() {
        JsonNode root = parse("{}");
        JsonObject object = JsonEdit.ensureObject(root, "/a/b");
        object.put("x", 1);
        assertEquals(1, JsonPointer.resolve(root, "/a/b/x").asInt());

        JsonArray array = JsonEdit.ensureArray(root, "/items");
        array.add(1).add(2);
        assertEquals(2, root.get("items").size());

        JsonNode scalar = parse("{\"items\":\"no\"}");
        JsonArray replaced = JsonEdit.ensureArray(scalar, "/items");
        replaced.add(7);
        assertEquals("[7]", scalar.get("items").toString());
    }

    @Test
    @DisplayName("transform replaces or creates the node at a pointer")
    void transform() {
        JsonNode root = parse("{\"name\":\"ada\"}");
        JsonEdit.transform(root, "/name", n -> new JsonValue(n.asText().toUpperCase()));
        assertEquals("ADA", root.get("name").asText());

        JsonEdit.transform(root, "/x/y", n -> new JsonValue("created"));
        assertEquals("created", JsonPointer.resolve(root, "/x/y").asText());
    }

    @Test
    @DisplayName("putAtLevel edits every object at exactly the requested depth")
    void putAtLevel() {
        JsonNode root = parse("{\"a\":{\"x\":1},\"b\":{\"x\":2},\"c\":{\"deep\":{\"x\":3}}}");
        int changed = JsonEdit.putAtLevel(root, 1, "tag", new JsonValue("t"));
        assertEquals(3, changed);
        assertEquals("t", root.get("a").get("tag").asText());
        assertEquals("t", root.get("c").get("tag").asText());
        assertFalse(((JsonObject) root.get("c").get("deep")).containsKey("tag"));
    }

    @Test
    @DisplayName("addAtLevel appends to every array at exactly the requested depth")
    void addAtLevel() {
        JsonNode root = parse("{\"a\":[1],\"b\":{\"c\":[2,3]}}");
        assertEquals(1, JsonEdit.addAtLevel(root, 1, new JsonValue(9)));
        assertEquals("[1,9]", root.get("a").toString());
        assertEquals("[2,3]", root.get("b").get("c").toString());

        assertEquals(1, JsonEdit.addAtLevel(root, 2, new JsonValue(9)));
        assertEquals("[2,3,9]", root.get("b").get("c").toString());
    }

    @Test
    @DisplayName("fieldsAtLevel finds direct fields without recursing below the level")
    void fieldsAtLevel() {
        JsonNode root = parse("{\"a\":{\"id\":1},\"b\":{\"id\":2},\"c\":{\"nested\":{\"id\":3}}}");
        List<JsonMatch> matches = JsonEdit.fieldsAtLevel(root, 1, "id");
        assertEquals(2, matches.size());
        assertEquals("/a/id", matches.get(0).path());
        assertEquals("/b/id", matches.get(1).path());
    }

    @Test
    @DisplayName("descending into a scalar is only allowed when the scalar is replaced")
    void scalarReplacement() {
        JsonNode root = parse("{\"a\":{\"value\":1}}");
        JsonEdit.set(root, "/a/value/deep", 2);
        assertEquals(2, JsonPointer.resolve(root, "/a/value/deep").asInt());
        assertThrows(JsonPathException.class, () -> JsonEdit.insert(parse("1"), "/a/b", 2));
    }
}
