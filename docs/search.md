---
description: Deep search JSON trees with JsonSearch, find every match with RFC 6901 paths, and edit values at any depth.
---

# Deep search

`JsonSearch` finds nodes anywhere in a JSON tree. Every search is an iterative depth-first walk that carries an RFC 6901 JSON Pointer, so a result can be passed directly to `JsonPointer` or `JsonEdit`.

There is no recursion limit beyond the parsed document depth, and child collections are traversed through non-copying reversed views.

## Results

Every match is a `JsonMatch` record:

```java
public record JsonMatch(String path, JsonNode node) {
}
```

The path is an RFC 6901 pointer such as `/store/book/0/title`. Field names are escaped with `~0` for `~` and `~1` for `/`.

## Walk the tree

```java
import io.github.dhoondlayai.artifact.json.query.JsonSearch;

JsonSearch.walk(root, (path, node) -> {
    System.out.println(path + " = " + node);
    return true;   // return false to stop the walk
});
```

`forEach` is the non-stopping convenience form:

```java
JsonSearch.forEach(root, (path, node) -> process(path, node));
```

## Predicate searches

```java
import io.github.dhoondlayai.artifact.json.query.JsonMatch;
import java.util.List;
import java.util.Optional;

List<JsonMatch> large = JsonSearch.all(root, node -> node.asDouble() > 100);
Optional<JsonMatch> firstLarge = JsonSearch.first(root, node -> node.asDouble() > 100);
boolean hasLarge = JsonSearch.exists(root, node -> node.asDouble() > 100);
long count = JsonSearch.count(root, node -> node.asDouble() > 100);
List<String> paths = JsonSearch.paths(root, node -> node.asDouble() > 100);
```

`first` and `exists` stop as soon as a match is found. `all`, `count`, and `paths` visit the whole tree.

## Field searches

`byKey` finds every object field with the given name at any depth:

```java
List<JsonMatch> prices = JsonSearch.byKey(root, "price");

for (JsonMatch match : prices) {
    System.out.println(match.path() + " -> " + match.node().asDouble());
}
```

`byKeyValue` combines a field name and a scalar value:

```java
List<JsonMatch> fiction =
        JsonSearch.byKeyValue(root, "category", "fiction");
```

`byValue` matches scalar values. Numbers are compared numerically, so `1`, `1.0`, and `1L` match each other:

```java
List<JsonMatch> tens = JsonSearch.byValue(root, 10);
```

## Text searches

All text searches are case-insensitive:

```java
JsonSearch.byStringContaining(root, "moby");   // string values only
JsonSearch.byKeyContaining(root, "auth");      // field names only
JsonSearch.containing(root, "error");           // field names and string values
```

> **Note:** `containing` is useful for broad diagnostics, log exploration, and redaction audits. It is not a full-text index; it walks the tree on each call.

## Numeric ranges

```java
List<JsonMatch> midRange = JsonSearch.numbersBetween(root, 10, 20);
```

The range is inclusive on both ends. `min > max` throws `IllegalArgumentException`.

## Level searches

The root is level `0`.

```java
List<JsonMatch> level1 = JsonSearch.atLevel(root, 1);
List<JsonMatch> objects = JsonSearch.objectsAtLevel(root, 2);
List<JsonMatch> arrays = JsonSearch.arraysAtLevel(root, 2);
```

Level searches are useful for schema inspection and for rules that apply to a specific nesting depth.

## Editing with search results

Search returns live nodes and resolvable paths:

```java
for (JsonMatch match : JsonSearch.byKey(root, "status")) {
    JsonEdit.set(root, match.path(), "archived");
}
```

> **Warning:** When replacing or removing nodes, collect the paths first if the edit can change the structure. See [Deep editing](editing.md).

## Null and deep documents

- A `null` root produces empty results and a no-op walk.
- Negative levels are rejected.
- The walk is iterative, so deeply nested documents do not consume the Java call stack.

## Related pages

- [Deep editing](editing.md)
- [JSON Pointer and Patch](pointer-patch.md)
- [Traversal helpers](core-model.md#traversal-helpers)