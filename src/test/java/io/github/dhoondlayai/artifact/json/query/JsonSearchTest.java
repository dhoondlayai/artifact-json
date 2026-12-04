package io.github.dhoondlayai.artifact.json.query;

import io.github.dhoondlayai.artifact.json.extensions.JsonPointer;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JsonSearch deep search")
class JsonSearchTest {

    private static final String STORE = """
            {
              "store": {
                "book": [
                  {"category":"reference","author":"Nigel Rees","title":"Sayings","price":8.95},
                  {"category":"fiction","author":"Evelyn Waugh","title":"Sword","price":12.99},
                  {"category":"fiction","author":"Herman Melville","title":"Moby Dick","isbn":"0-553","price":8.99}
                ],
                "bicycle": {"color":"red","price":19.95}
              },
              "expensive": 10
            }
            """;

    private static JsonNode store() {
        return FastJsonEngine.parse(STORE);
    }

    @Test
    @DisplayName("walk is depth-first, carries pointers, and can stop early")
    void walkStopsEarly() {
        List<String> visited = new ArrayList<>();
        JsonSearch.walk(store(), (pointer, node) -> {
            visited.add(pointer);
            return visited.size() < 5;
        });
        assertEquals(5, visited.size());
        assertEquals("", visited.get(0));
        assertEquals("/store", visited.get(1));
        assertEquals("/store/book", visited.get(2));
    }

    @Test
    @DisplayName("byKey finds every occurrence with a resolvable pointer")
    void byKey() {
        JsonNode root = store();
        List<JsonMatch> prices = JsonSearch.byKey(root, "price");
        assertEquals(4, prices.size());
        assertEquals("/store/book/0/price", prices.get(0).path());
        assertEquals(19.95, prices.get(3).node().asDouble(), 0.0001);
        assertSame(prices.get(0).node(), JsonPointer.resolve(root, prices.get(0).path()));
    }

    @Test
    @DisplayName("byKeyValue matches scalar text")
    void byKeyValue() {
        List<JsonMatch> fiction = JsonSearch.byKeyValue(store(), "category", "fiction");
        assertEquals(2, fiction.size());
        assertEquals("fiction", JsonPointer.resolve(store(), fiction.get(0).path()).asText());
    }

    @Test
    @DisplayName("string, key, and combined searches are case-insensitive")
    void textSearches() {
        assertEquals(1, JsonSearch.byStringContaining(store(), "MOBY").size());
        assertEquals(3, JsonSearch.byKeyContaining(store(), "AUTH").size());

        List<JsonMatch> red = JsonSearch.containing(store(), "red");
        assertEquals(1, red.size());
        assertEquals("red", red.get(0).node().asText());
    }

    @Test
    @DisplayName("numbersBetween is inclusive on both ends")
    void numbersBetween() {
        List<JsonMatch> matches = JsonSearch.numbersBetween(store(), 10, 20);
        assertEquals(3, matches.size());
        assertTrue(matches.stream().anyMatch(m -> m.path().equals("/expensive")));
        assertThrows(IllegalArgumentException.class, () -> JsonSearch.numbersBetween(store(), 5, 1));
    }

    @Test
    @DisplayName("byValue compares numbers numerically")
    void byValue() {
        assertEquals(1, JsonSearch.byValue(store(), 8.99).size());
        assertEquals(1, JsonSearch.byValue(store(), 10.0).size());
        assertEquals(0, JsonSearch.byValue(store(), "nope").size());
    }

    @Test
    @DisplayName("level searches separate objects and arrays by depth")
    void levelSearches() {
        JsonNode root = store();
        assertEquals(2, JsonSearch.atLevel(root, 1).size());
        assertEquals(1, JsonSearch.objectsAtLevel(root, 2).size());
        assertEquals("/store/bicycle", JsonSearch.objectsAtLevel(root, 2).get(0).path());
        assertEquals(1, JsonSearch.arraysAtLevel(root, 2).size());
        assertEquals("/store/book", JsonSearch.arraysAtLevel(root, 2).get(0).path());
        assertThrows(IllegalArgumentException.class, () -> JsonSearch.atLevel(root, -1));
    }

    @Test
    @DisplayName("escaped field names produce RFC 6901 pointers")
    void escapedPointers() {
        JsonNode root = FastJsonEngine.parse("{\"a/b\":{\"~x\":1}}");
        List<JsonMatch> matches = JsonSearch.byKey(root, "~x");
        assertEquals(1, matches.size());
        assertEquals("/a~1b/~0x", matches.get(0).path());
        assertEquals(1, JsonPointer.resolve(root, matches.get(0).path()).asInt());
    }

    @Test
    @DisplayName("null roots are handled gracefully")
    void nullRoot() {
        assertTrue(JsonSearch.all(null, n -> true).isEmpty());
        assertTrue(JsonSearch.first(null, n -> true).isEmpty());
        assertFalse(JsonSearch.exists(null, n -> true));
        assertEquals(0, JsonSearch.count(null, n -> true));
        assertTrue(JsonSearch.atLevel(null, 0).isEmpty());
        JsonSearch.forEach(null, (p, n) -> fail("should not visit"));
    }

    @Test
    @DisplayName("exists short-circuits and counts only matching nodes")
    void existsAndCount() {
        JsonNode root = store();
        assertTrue(JsonSearch.exists(root, n -> "Moby Dick".equals(n.asText())));
        assertEquals(2, JsonSearch.count(root, n -> "fiction".equals(n.asText())));
        assertEquals(2, JsonSearch.paths(root, n -> "fiction".equals(n.asText())).size());
    }
}
