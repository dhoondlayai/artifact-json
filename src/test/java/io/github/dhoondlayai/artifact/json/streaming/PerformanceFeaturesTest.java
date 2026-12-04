package io.github.dhoondlayai.artifact.json.streaming;

import io.github.dhoondlayai.artifact.json.exception.JsonParseException;
import io.github.dhoondlayai.artifact.json.model.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("v2.1 performance & streaming features")
class PerformanceFeaturesTest {

    @Test
    @DisplayName("byte[] parser matches String parser, including unicode and escapes")
    void byteParserMatchesStringParser() {
        String json = "{\"name\":\"h\\u00e9llo \\u4e16\\u754c\",\"nested\":{\"a\":[1,2,3]},\"ok\":true,\"n\":null}";
        JsonNode fromString = FastJsonEngine.parse(json);
        JsonNode fromBytes = FastJsonEngine.parse(json.getBytes(StandardCharsets.UTF_8));
        assertTrue(fromString.deepEquals(fromBytes));
        assertEquals("héllo 世界", fromString.get("name").asText());
    }

    @Test
    @DisplayName("UTF-8 BOM is tolerated")
    void skipsBom() {
        byte[] body = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        assertEquals(1, FastJsonEngine.parse(withBom).get("a").asInt());
    }

    @Test
    @DisplayName("ParseOptions: lossless numbers preserve precision")
    void losslessNumbers() {
        ParseOptions options = ParseOptions.defaults().withLosslessNumbers(true);
        String literal = "12345678901234567890.123";
        JsonNode node = FastJsonEngine.parse(literal, options);
        assertEquals(new BigDecimal(literal), node.asBigDecimal());

        double fast = FastJsonEngine.parse(literal).asDouble();
        assertNotEquals(0.0, fast);
    }

    @Test
    @DisplayName("ParseOptions: maxDepth, maxStringLength, maxDocumentSize are enforced")
    void limits() {
        assertThrows(JsonParseException.class,
                () -> FastJsonEngine.parse("[[[[1]]]]", ParseOptions.defaults().withMaxDepth(2)));
        assertThrows(JsonParseException.class,
                () -> FastJsonEngine.parse("\"abcdef\"", ParseOptions.defaults().withMaxStringLength(3)));
        byte[] data = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
        assertThrows(JsonParseException.class,
                () -> FastJsonEngine.parse(data, ParseOptions.defaults().withMaxDocumentSize(2)));
    }

    @Test
    @DisplayName("JsonWriter compact/pretty/direct output")
    void jsonWriter() throws Exception {
        JsonNode node = FastJsonEngine.parse("{\"a\":1,\"b\":[true,\"x\\ny\"]}");
        assertEquals(node.toString(), JsonWriter.toString(node));
        assertEquals(
                "{\n  \"a\": 1,\n  \"b\": [\n    true,\n    \"x\\ny\"\n  ]\n}",
                JsonWriter.toPrettyString(node, 2));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        JsonWriter.write(node, out);
        assertEquals(node.toString(), out.toString(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Canonical output sorts keys and normalizes numbers deterministically")
    void canonical() {
        JsonNode a = FastJsonEngine.parse("{\"b\":2,\"a\":{\"z\":1,\"y\":[3,2]}}");
        JsonNode b = FastJsonEngine.parse("{\"a\":{\"y\":[3,2],\"z\":1},\"b\":2}");
        String canonical = JsonWriter.toCanonicalString(a);
        assertEquals(canonical, JsonWriter.toCanonicalString(b));
        assertEquals("{\"a\":{\"y\":[3,2],\"z\":1},\"b\":2}", canonical);
    }

    @Test
    @DisplayName("Streaming reader handles nested structures and delimiter-like strings")
    void streamingReader() throws Exception {
        String json = "[ {\"id\":1,\"tags\":[\"a,b\",\"c]d\"]}, 2, \"x,y\", {\"nested\":{\"a\":[1,2]}} ]";
        List<JsonNode> seen = new ArrayList<>();
        try (JsonStreamReader reader = new JsonStreamReader(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)))) {
            reader.streamArray(seen::add);
        }
        assertEquals(4, seen.size());
        assertEquals(1, ((JsonObject) seen.get(0)).getInt("id").orElse(0));
        assertEquals("c]d", ((JsonObject) seen.get(0)).getArray("tags").orElseThrow().element(1).asText());
        assertEquals(2, seen.get(1).asInt());
        assertEquals("x,y", seen.get(2).asText());
        assertEquals(2, ((JsonObject) seen.get(3)).get("nested").get("a").get(1).asInt());
    }

    @Test
    @DisplayName("Streaming reader rejects trailing commas")
    void streamingRejectsTrailingComma() {
        try (JsonStreamReader reader = new JsonStreamReader(new ByteArrayInputStream("[1,]".getBytes()))) {
            assertThrows(JsonParseException.class, () -> reader.streamArray(n -> {
            }));
        } catch (Exception e) {
            fail(e);
        }
    }

    @Test
    @DisplayName("NDJSON round-trip")
    void ndjson() throws Exception {
        JsonArray nodes = new JsonArray()
                .add(new JsonObject().put("id", 1).put("name", "a"))
                .add(new JsonObject().put("id", 2).put("name", "b\nc"));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        JsonLines.write(out, nodes);

        List<JsonNode> read = new ArrayList<>();
        JsonLines.read(new ByteArrayInputStream(out.toByteArray()), read::add);

        assertEquals(2, read.size());
        assertTrue(nodes.element(0).deepEquals(read.get(0)));
        assertTrue(nodes.element(1).deepEquals(read.get(1)));
    }

    @Test
    @DisplayName("Parallel NDJSON uses virtual threads and sees every record")
    void parallelNdjson() throws Exception {
        int count = 2_500;
        StringBuilder sb = new StringBuilder(count * 12);
        for (int i = 0; i < count; i++) {
            if (i > 0)
                sb.append('\n');
            sb.append("{\"id\":").append(i).append('}');
        }

        Set<Integer> ids = ConcurrentHashMap.newKeySet();
        JsonLines.readParallel(
                new ByteArrayInputStream(sb.toString().getBytes(StandardCharsets.UTF_8)),
                ParseOptions.defaults(),
                node -> ids.add(node.get("id").asInt()));

        assertEquals(count, ids.size());
    }

    @Test
    @DisplayName("Parallel NDJSON propagates parse failures")
    void parallelNdjsonFailure() {
        String bad = "{\"id\":1}\n{\"id\":}\n{\"id\":3}";
        assertThrows(JsonParseException.class, () -> JsonLines.readParallel(
                new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8)),
                ParseOptions.defaults(),
                node -> {
                }));
    }

    @Test
    @DisplayName("Sequenced collections: O(1) putFirst/putLast and reverse traversal")
    void sequencedCollections() {
        JsonObject obj = new JsonObject().put("a", 1).put("b", 2).put("c", 3);
        obj.putFirst("c", new JsonValue(30)).putLast("a", new JsonValue(10));
        assertEquals(List.of("c", "b", "a"), new ArrayList<>(obj.keys()));

        List<String> order = new ArrayList<>();
        JsonTraversal.dfs(obj, n -> {
            if (n instanceof JsonValue v)
                order.add(v.asText());
        });
        assertEquals(List.of("30", "2", "10"), order);

        JsonArray arr = new JsonArray().add(1).add(2).addFirst(new JsonValue(0));
        assertEquals(0, arr.removeFirst().asInt());
        assertEquals(2, arr.removeLast().asInt());
    }
}
