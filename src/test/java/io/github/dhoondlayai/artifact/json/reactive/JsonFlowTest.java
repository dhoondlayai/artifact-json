package io.github.dhoondlayai.artifact.json.reactive;

import io.github.dhoondlayai.artifact.json.model.JsonArray;
import io.github.dhoondlayai.artifact.json.model.JsonNode;
import io.github.dhoondlayai.artifact.json.model.JsonObject;
import io.github.dhoondlayai.artifact.json.model.JsonValue;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import io.github.dhoondlayai.artifact.json.streaming.JsonLines;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JsonFlow reactive streams")
class JsonFlowTest {

    private static InputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private static JsonArray sample() {
        return new JsonArray()
                .add(new JsonObject().put("id", 1))
                .add(new JsonObject().put("id", 2))
                .add(new JsonObject().put("id", 3));
    }

    @Test
    @DisplayName("array streams every element of a JSON array")
    void arrayStream() throws Exception {
        List<JsonNode> items = JsonFlow.collect(JsonFlow.array(stream("[{\"id\":1},2,\"three\"]")))
                .get(5, TimeUnit.SECONDS);
        assertEquals(3, items.size());
        assertEquals(1, items.get(0).get("id").asInt());
        assertEquals("three", items.get(2).asText());
    }

    @Test
    @DisplayName("lines streams newline-delimited JSON")
    void linesStream() throws Exception {
        List<JsonNode> items = JsonFlow.collect(JsonFlow.lines(stream("{\"id\":1}\n{\"id\":2}\n{\"id\":3}\n")))
                .get(5, TimeUnit.SECONDS);
        assertEquals(3, items.size());
        assertEquals(2, items.get(1).get("id").asInt());
    }

    @Test
    @DisplayName("document emits exactly one parsed root")
    void documentStream() throws Exception {
        List<JsonNode> items = JsonFlow.collect(JsonFlow.document(stream("{\"a\":[1,2]}")))
                .get(5, TimeUnit.SECONDS);
        assertEquals(1, items.size());
        assertEquals(2, items.get(0).get("a").get(1).asInt());
    }

    @Test
    @DisplayName("from emits each node of an array in order")
    void fromArray() throws Exception {
        List<JsonNode> items = JsonFlow.collect(JsonFlow.from(new JsonArray().add(1).add(2).add(3)))
                .get(5, TimeUnit.SECONDS);
        assertEquals(List.of(1, 2, 3), items.stream().map(JsonNode::asInt).toList());
    }

    @Test
    @DisplayName("map and filter compose while preserving order")
    void mapAndFilter() throws Exception {
        JsonArray numbers = new JsonArray().add(1).add(2).add(3).add(4);
        var mapped = JsonFlow.map(JsonFlow.from(numbers), n -> new JsonValue(n.asInt() * 10));
        var filtered = JsonFlow.filter(mapped, n -> n.asInt() % 20 != 0);
        List<JsonNode> items = JsonFlow.collect(filtered).get(5, TimeUnit.SECONDS);
        assertEquals(List.of(10, 30), items.stream().map(JsonNode::asInt).toList());
    }

    @Test
    @DisplayName("mapper failures surface through the future")
    void mapperFailure() {
        ExecutionException error = assertThrows(ExecutionException.class, () ->
                JsonFlow.collect(JsonFlow.map(
                        JsonFlow.from(List.of(new JsonValue(1))),
                        n -> {
                            throw new IllegalStateException("boom");
                        })).get(5, TimeUnit.SECONDS));
        assertInstanceOf(IllegalStateException.class, error.getCause());
    }

    @Test
    @DisplayName("parse failures surface through the future")
    void parseFailure() {
        ExecutionException error = assertThrows(ExecutionException.class, () ->
                JsonFlow.collect(JsonFlow.lines(stream("{\"a\":1}\n{\"a\":}\n"))).get(5, TimeUnit.SECONDS));
        assertNotNull(error.getCause());
    }

    @Test
    @DisplayName("writeLines emits one compact document per line")
    void writeLinesRoundTrip() throws Exception {
        JsonArray source = sample();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        JsonFlow.writeLines(JsonFlow.from(source), out).get(5, TimeUnit.SECONDS);

        List<JsonNode> read = new ArrayList<>();
        JsonLines.read(new ByteArrayInputStream(out.toByteArray()), read::add);
        assertEquals(3, read.size());
        assertTrue(source.element(1).deepEquals(read.get(1)));
    }

    @Test
    @DisplayName("writeArray emits valid JSON that round-trips")
    void writeArrayRoundTrip() throws Exception {
        JsonArray source = sample();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        JsonFlow.writeArray(JsonFlow.from(source), out).get(5, TimeUnit.SECONDS);

        JsonNode parsed = FastJsonEngine.parse(out.toByteArray());
        assertTrue(source.deepEquals(parsed));
    }

    @Test
    @DisplayName("an empty source completes with an empty list")
    void emptyStream() throws Exception {
        assertTrue(JsonFlow.collect(JsonFlow.from(new JsonArray())).get(5, TimeUnit.SECONDS).isEmpty());
    }

    @Test
    @DisplayName("backpressure delivers thousands of records without loss")
    void backpressure() throws Exception {
        int count = 5_000;
        StringBuilder ndjson = new StringBuilder(count * 10);
        for (int i = 0; i < count; i++) {
            if (i > 0)
                ndjson.append('\n');
            ndjson.append("{\"id\":").append(i).append('}');
        }
        List<JsonNode> items = JsonFlow.collect(JsonFlow.lines(stream(ndjson.toString())))
                .get(15, TimeUnit.SECONDS);
        assertEquals(count, items.size());
        assertEquals(count - 1, items.get(count - 1).get("id").asInt());
    }
}
