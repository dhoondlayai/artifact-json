---
description: Deep editing with JsonEdit: create missing containers, set and append values at any depth using RFC 6901 JSON Pointer paths.
---

# Deep editing

`JsonEdit` mutates a tree by RFC 6901 pointer. It creates missing intermediate objects and arrays, so one call can build a path such as `/orders/0/customer/address/city`.

All editing methods return the document root. If the original root was `null`, the returned value is the newly created root.

## Set a value

```java
import io.github.dhoondlayai.artifact.json.extensions.JsonEdit;
import io.github.dhoondlayai.artifact.json.model.JsonNode;

JsonNode root = new JsonObject();

root = JsonEdit.set(root, "/user/name", "Ada");
root = JsonEdit.set(root, "/user/address/city", "London");
root = JsonEdit.set(root, "/user/active", true);
```

The path is created as needed:

```text
{}
{"user":{}}
{"user":{"name":"Ada"}}
{"user":{"name":"Ada","address":{"city":"London"}}}
```

If an intermediate value is a scalar, it is replaced with the container required by the next pointer token:

```java
JsonNode root = FastJsonEngine.parse("{\"user\":\"unknown\"}");
JsonEdit.set(root, "/user/name", "Ada");
// {"user":{"name":"Ada"}}
```

An empty pointer replaces the whole document:

```java
JsonNode replaced = JsonEdit.set(root, "", "new root");
```

## Insert

`insert` adds a field to an object or inserts an element into an array.

```java
JsonNode array = FastJsonEngine.parse("[1,2,3]");

JsonEdit.insert(array, "/1", 9);    // [1,9,2,3]
JsonEdit.insert(array, "/-", 4);    // [1,9,2,3,4]

JsonNode object = FastJsonEngine.parse("{\"a\":1}");
JsonEdit.insert(object, "/b", 2);   // {"a":1,"b":2}
```

For arrays, the index must be between `0` and `size`, inclusive. `-` means append.

## Append

`append` appends to the array at the pointer and creates the array if it is missing:

```java
JsonNode root = new JsonObject();

JsonEdit.append(root, "/tags", "json");
JsonEdit.append(root, "/tags", "java");
// {"tags":["json","java"]}

JsonEdit.append(root, "/matrix/0", 1);
// {"tags":["json","java"],"matrix":[1]}
```

> **Warning:** If the target exists but is not an array, `append` throws `JsonPathException`.

## Remove

```java
JsonNode root = FastJsonEngine.parse("{\"user\":{\"name\":\"Ada\"},\"tags\":[1,2]}");

JsonEdit.remove(root, "/user/name");   // {"user":{},"tags":[1,2]}
JsonEdit.remove(root, "/tags/0");      // {"user":{},"tags":[2]}
```

`remove(root, "")` returns `null` because the root itself is removed. Missing paths and invalid array indices throw `JsonPathException`.

## Transform an existing value

`transform` resolves the current node and replaces it with the function result:

```java
JsonEdit.transform(root, "/user/name", node ->
        new JsonValue(node.asText().toUpperCase()));
```

If the path is missing, a new object is supplied to the transformer, which can return any node. This makes it convenient to create a value conditionally:

```java
JsonEdit.transform(root, "/flags/beta", current ->
        current.isObject() ? new JsonValue(true) : current);
```

## Ensure a container

```java
JsonObject address = JsonEdit.ensureObject(root, "/user/address");
address.put("city", "London");

JsonArray roles = JsonEdit.ensureArray(root, "/user/roles");
roles.add("admin").add("engineer");
```

Both methods return the target container. If the existing value has a different type, it is replaced.

## Edit every node at a level

The root is level `0`.

```java
int changed = JsonEdit.putAtLevel(root, 2, "environment", new JsonValue("prod"));
int appended = JsonEdit.addAtLevel(root, 1, new JsonValue("new"));
List<JsonMatch> ids = JsonEdit.fieldsAtLevel(root, 1, "id");
```

- `putAtLevel` sets a field on every object at exactly the given level and returns the number of objects changed.
- `addAtLevel` appends a value to every array at exactly the given level and returns the number of arrays changed.
- `fieldsAtLevel` returns direct fields with the given name on objects at the level. It does not recurse below that level.

Example:

```java
JsonNode root = FastJsonEngine.parse("""
        {
          "a": {"id": 1},
          "b": {"id": 2},
          "c": {"nested": {"id": 3}}
        }
        """);

List<JsonMatch> ids = JsonEdit.fieldsAtLevel(root, 1, "id");
// /a/id and /b/id; /c/nested/id is below level 1
```

## Numeric pointers

JSON Pointer does not distinguish object keys from array indices. `JsonEdit` chooses the container type for a newly created path from the next token:

- `-` or all digits: create a `JsonArray`.
- Anything else: create a `JsonObject`.

```java
JsonEdit.set(null, "/items/0/name", "widget");
// {"items":[{"name":"widget"}]}
```

> **Note:** If an object legitimately has numeric keys, create the object first so the existing type is used instead of the heuristic.

## Error handling

`JsonEdit` throws `JsonPathException` for:

- Pointers that do not start with `/`.
- Invalid array indices, including out-of-range insert positions.
- Removing a missing path.
- Appending to a scalar.
- Traversing into a scalar root.

Missing paths are created by `set`, `insert`, and `append`; `remove` requires the path to exist.

## Threading and structural changes

Editing is in-place. Do not edit a tree concurrently from multiple threads. When editing many search results, collect paths first if the edit can remove or reorder elements:

```java
List<String> paths = JsonSearch.paths(root, node -> node.asText().equals("old"));
for (String path : paths) {
    JsonEdit.remove(root, path);
}
```

## Related pages

- [Deep search](search.md)
- [JSON Pointer and Patch](pointer-patch.md)
- [Core model](core-model.md)