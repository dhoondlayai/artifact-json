package io.github.dhoondlayai.artifact.json.extensions;

import io.github.dhoondlayai.artifact.json.exception.JsonPatchException;
import io.github.dhoondlayai.artifact.json.streaming.FastJsonEngine;
import io.github.dhoondlayai.artifact.json.model.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("JSON Pointer and JSON Patch")
class JsonPointerPatchTest {

    @Test
    @DisplayName("JSON Pointer resolves objects, arrays and escapes")
    void pointerResolve() {
        JsonNode root = FastJsonEngine.parse(
                "{\"foo\":[\"bar\",\"baz\"],\"\":0,\"a/b\":1,\"m~n\":2}");
        assertEquals("bar", JsonPointer.resolve(root, "/foo/0").asText());
        assertSame(root, JsonPointer.resolve(root, ""));
        assertEquals(0, JsonPointer.resolve(root, "/").asInt());
        assertEquals(1, JsonPointer.resolve(root, "/a~1b").asInt());
        assertEquals(2, JsonPointer.resolve(root, "/m~0n").asInt());
        assertEquals(Optional.empty(), JsonPointer.resolveOptional(root, "/missing"));
    }

    @Test
    @DisplayName("JSON Patch add/remove/replace/move/copy/test")
    void patchOperations() {
        JsonNode base = FastJsonEngine.parse("{\"a\":1,\"b\":2,\"arr\":[\"x\",\"y\"]}");
        JsonArray patch = FastJsonEngine.parse("""
                [
                  {"op":"replace","path":"/a","value":9},
                  {"op":"remove","path":"/b"},
                  {"op":"add","path":"/c","value":true},
                  {"op":"add","path":"/arr/1","value":"mid"},
                  {"op":"add","path":"/arr/-","value":"end"},
                  {"op":"copy","from":"/a","path":"/copy"},
                  {"op":"move","from":"/arr/0","path":"/moved"},
                  {"op":"test","path":"/a","value":9}
                ]""").asArray();

        JsonNode result = JsonPatch.apply(base, patch);
        assertEquals(9, result.get("a").asInt());
        assertNull(result.get("b"));
        assertTrue(result.get("c").asBoolean());
        assertEquals("[\"mid\",\"y\",\"end\"]", result.get("arr").toString());
        assertEquals(9, result.get("copy").asInt());
        assertEquals("x", result.get("moved").asText());

        // source document must be unchanged
        assertEquals("{\"a\":1,\"b\":2,\"arr\":[\"x\",\"y\"]}", base.toString());
    }

    @Test
    @DisplayName("JSON Patch test failure throws")
    void patchTestFailure() {
        JsonNode base = FastJsonEngine.parse("{\"a\":1}");
        JsonArray patch = FastJsonEngine.parse(
                "[{\"op\":\"test\",\"path\":\"/a\",\"value\":2}]").asArray();
        assertThrows(JsonPatchException.class, () -> JsonPatch.apply(base, patch));
    }

    @Test
    @DisplayName("Merge Patch follows RFC 7386 delete/merge semantics")
    void mergePatch() {
        JsonNode base = FastJsonEngine.parse("{\"a\":1,\"b\":{\"x\":1,\"y\":2}}");
        JsonNode patch = FastJsonEngine.parse("{\"b\":{\"x\":null,\"z\":3},\"c\":4}");
        JsonNode merged = JsonPatch.mergePatch(base, patch);
        assertEquals("{\"a\":1,\"b\":{\"y\":2,\"z\":3},\"c\":4}", JsonWriterCanonical.compact(merged));
        assertEquals("{\"a\":1,\"b\":{\"x\":1,\"y\":2}}", base.toString());
    }

    /** Small helper so this test does not depend on tree insertion order for equality. */
    static final class JsonWriterCanonical {
        static String compact(JsonNode node) {
            return io.github.dhoondlayai.artifact.json.streaming.JsonWriter.toCanonicalString(node);
        }
    }
}
