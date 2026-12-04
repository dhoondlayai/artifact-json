---
description: RFC 6901 JSON Pointer, RFC 6902 JSON Patch, and RFC 7386 merge patch for safe, deterministic document transformation.
---

# JSON Pointer and Patch

artifact-json implements three related standards:

- **RFC 6901 JSON Pointer** for addressing a node.
- **RFC 6902 JSON Patch** for applying a sequence of operations.
- **RFC 7386 JSON Merge Patch** for recursive object updates.

## JSON Pointer

A pointer is a string such as `/store/books/0/title`. An empty pointer refers to
the whole document.

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonPointer;
import io.github.dhoondlayai.artifact.json.model.JsonNode;

JsonNode root = FastJsonEngine.parse("""
        {"store":{"books":[{"title":"Dune"}]}}
        """);

JsonNode title = JsonPointer.resolve(root, "/store/books/0/title");
String text = title.asText();
```

For optional access, use `resolveOptional`:

```java
Optional<JsonNode> missing = JsonPointer.resolveOptional(root, "/store/missing");
```

`resolve` throws `JsonPathException` when the pointer is malformed or the path
does not exist. `resolveOptional` returns `Optional.empty()` instead.

### Escaping

Field names containing `~` or `/` are escaped in pointers:

```java
String escaped = JsonPointer.escape("a/b~c");   // a~1b~0c
String original = JsonPointer.unescape(escaped);
```

Paths produced by `JsonSearch` already use this escaping.

### Parsing

```java
String[] tokens = JsonPointer.parse("/a/b/0");
```

An invalid pointer, such as one that does not start with `/`, throws
`JsonPathException`.

## JSON Patch

A JSON Patch document is an array of operations:

```json
[
  {"op": "replace", "path": "/name", "value": "Grace"},
  {"op": "add", "path": "/roles/-", "value": "admin"},
  {"op": "remove", "path": "/obsolete"},
  {"op": "test", "path": "/version", "value": 1}
]
```

Apply it with `JsonPatch.apply`:

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonPatch;
import io.github.dhoondlayai.artifact.json.model.JsonArray;

JsonArray patch = FastJsonEngine.parse("""
        [
          {"op":"replace","path":"/name","value":"Grace"},
          {"op":"add","path":"/roles/-","value":"admin"}
        ]
        """).asArray();

JsonNode patched = JsonPatch.apply(root, patch);
```

The original document is not mutated. `apply` works on a deep copy and returns
the patched document.

### Supported operations

| Operation | Behavior |
| :--- | :--- |
| `add` | Adds an object field or inserts an array element; `-` appends |
| `remove` | Removes an existing field or element |
| `replace` | Replaces an existing field or element |
| `move` | Removes from `from` and adds at `path` |
| `copy` | Deep-copies from `from` to `path` |
| `test` | Fails if the value at `path` is not deeply equal to `value` |

Operations are applied in order. A failed operation throws `JsonPatchException`
and the returned document is not produced.

### Generate a patch

`JsonPatchGenerator.generatePatch(source, target)` produces a patch array:

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonPatchGenerator;

JsonArray generated = JsonPatchGenerator.generatePatch(before, after);
JsonNode result = JsonPatch.apply(before, generated);
```

The generator is intended for structural document changes. Review generated
patches before applying them to sensitive data.

## JSON Merge Patch

Merge patch is a simpler format for updating objects. Object members are merged
recursively; a JSON `null` deletes the key.

```java
JsonNode patch = FastJsonEngine.parse("""
        {
          "name": "Grace",
          "address": {"city": "London"},
          "obsolete": null
        }
        """);

JsonNode merged = JsonPatch.mergePatch(root, patch);
```

If the patch is not an object, it replaces the target entirely. Like
`JsonPatch.apply`, `mergePatch` returns a new document and does not mutate the
input.

## Error handling

Pointer and patch failures use `JsonPathException` and `JsonPatchException`.
Typical causes include:

- A pointer that does not start with `/`.
- Array indices that are negative, out of range, or contain leading zeros.
- Removing or replacing a missing value.
- A `test` operation whose value does not match.
- Adding to a scalar or traversing through one.

Production code should catch these exceptions and return a validation error
rather than partially applying a patch.

## Related pages

- [Deep search](search.md)
- [Deep editing](editing.md)
- [Core model](core-model.md)
