---
description: The artifact-json core model: sealed JsonNode hierarchy, JsonObject, JsonArray, JsonValue, pattern matching, traversal, and equality.
---

# Core model

The model is a sealed hierarchy with three concrete node types:

```text
JsonNode (sealed)
  JsonObject   object, ordered fields
  JsonArray    ordered elements
  JsonValue    string, number, boolean, or null
```

All node types implement `JsonNode`. The model is mutable for objects and arrays and immutable for scalar values.

## JsonNode

`JsonNode` provides type checks, safe casts, scalar extraction, child access, path lookup, and structural equality.

```java
JsonNode node = FastJsonEngine.parse("{\"name\":\"Ada\",\"age\":36}");

// Type checks
node.isObject();                 // true
node.isArray();                  // false
node.isValue();                  // false
node.isNull();                   // false

// Safe casts
JsonObject object = node.asObject();

// Scalar extraction with defaults
String name = node.get("name").asText();
int age = node.get("age").asInt(0);
```

### Type checks

| Method | True when |
| :--- | :--- |
| `isObject()` | The node is a `JsonObject` |
| `isArray()` | The node is a `JsonArray` |
| `isValue()` | The node is a `JsonValue` |
| `isNull()` | The value is JSON `null` |
| `isString()` | The value is a `String` |
| `isNumber()` | The value is a `Number` |
| `isBoolean()` | The value is a `Boolean` |

### Scalar extraction

| Method | Returns | Default when the type is wrong |
| :--- | :--- | :--- |
| `asText()` | `String` | `"null"` for JSON null |
| `asText(defaultValue)` | `String` | `defaultValue` |
| `asInt()` | `int` | `0` |
| `asInt(defaultValue)` | `int` | `defaultValue` |
| `asLong()` | `long` | `0L` |
| `asDouble()` | `double` | `0.0` |
| `asBigDecimal()` | `BigDecimal` | `BigDecimal.ZERO` |
| `asBoolean()` | `boolean` | `false` |

### Child access

```java
JsonNode child = node.get("field");   // objects
JsonNode first = node.get(0);         // arrays
```

### Pattern matching

Because the hierarchy is sealed, `switch` pattern matching is exhaustive without a default branch:

```java
String describe(JsonNode node) {
    return switch (node) {
        case JsonObject object -> "object with " + object.size() + " fields";
        case JsonArray array -> "array with " + array.size() + " elements";
        case JsonValue value -> "value " + value.asText();
    };
}
```

## JsonObject

`JsonObject` is backed by a `LinkedHashMap`, so field lookup is O(1) and insertion order is preserved.

```java
JsonObject user = new JsonObject()
        .put("name", "Ada")
        .put("age", 36)
        .put("active", true);

user.put("role", new JsonValue("admin"));
user.putIfAbsent("name", new JsonValue("Grace"));
```

### Ordered operations

Java 25 sequenced collections power O(1) first/last insertion:

```java
user.putFirst("id", new JsonValue(7));
user.putLast("updated", new JsonValue("2026-01-01"));

SequencedMap<String, JsonNode> fields = user.fieldsSequenced();
for (var entry : fields.reversed().entrySet()) {
    System.out.println(entry.getKey());
}
```

### Typed getters

```java
Optional<String> name = user.getString("name");
Optional<Integer> age = user.getInt("age");
Optional<JsonObject> address = user.getObject("address");
Optional<JsonArray> tags = user.getArray("tags");
```

### Merge, rename, filter

```java
user.rename("name", "displayName");
user.merge(otherObject);            // recursive object merge
user.filter(entry -> !entry.getKey().equals("password"));
```

## JsonArray

`JsonArray` is backed by an `ArrayList` and implements `Iterable<JsonNode>`.

```java
JsonArray roles = new JsonArray()
        .add("admin")
        .add("engineer")
        .addFirst(new JsonValue("owner"))
        .addLast(new JsonValue("viewer"));

JsonNode first = roles.element(0);
JsonNode last = roles.removeLast();
```

### Modification

| Method | Effect |
| :--- | :--- |
| `add(node)` | Appends |
| `addFirst(node)` | Prepends |
| `addLast(node)` | Appends |
| `addAt(index, node)` | Inserts and shifts right |
| `set(index, node)` | Replaces |
| `remove(index)` | Removes by position |
| `remove(node)` | Removes the first equal element |
| `removeFirst()` | Removes and returns the first element |
| `removeLast()` | Removes and returns the last element |
| `clear()` | Removes all elements |

### Slicing and pagination

```java
JsonArray window = roles.subArray(0, 3);
JsonArray page = roles.page(1, 20);
List<JsonArray> chunks = roles.chunk(100);
```

### Streams and transformations

```java
double total = orders.parallelStream()
        .mapToDouble(order -> order.get("total").asDouble())
        .sum();

JsonArray expensive = orders.filter(order -> order.get("total").asDouble() > 100);
JsonArray mapped = orders.map(order -> order.deepCopy());
```

### Collections and aggregation

```java
List<Object> values = array.toList();
Set<Object> unique = array.toSet();
Map<String, JsonArray> byRole = users.groupBy("role");
Map<String, JsonObject> byId = users.toIndexMap("id");

double total = orders.sum("total");
OptionalDouble average = orders.avg("total");
OptionalDouble minimum = orders.min("total");
OptionalDouble maximum = orders.max("total");
```

## JsonValue

`JsonValue` is a record wrapping one of `String`, `Number`, `Boolean`, or `null`. Other types are rejected with `IllegalArgumentException`.

```java
JsonValue text = new JsonValue("hello");
JsonValue number = new JsonValue(42);
JsonValue flag = new JsonValue(true);
JsonValue jsonNull = new JsonValue(null);
```

## Traversal helpers

`JsonTraversal` provides allocation-conscious traversal and flattening.

```java
JsonTraversal.dfs(root, node -> System.out.println(node));
JsonTraversal.bfs(root, node -> System.out.println(node));
JsonTraversal.traverseWithPaths(root, (path, node) -> System.out.println(path));

Map<String, Object> flat = JsonTraversal.flatten(root);
JsonNode restored = JsonTraversal.unflatten(flat);

int nodes = JsonTraversal.countNodes(root);
int depth = JsonTraversal.maxDepth(root);
List<JsonValue> leaves = JsonTraversal.collectLeaves(root);
```

## Equality and copying

```java
boolean sameStructure = first.deepEquals(second);
JsonObject copy = object.deepCopy();
JsonArray copyArray = array.deepCopy();
```

`JsonValue` uses record equality. `JsonObject` and `JsonArray` compare their children structurally.

## Threading

`JsonValue` is immutable and safe to share. `JsonObject` and `JsonArray` are mutable and are not synchronized. Do not mutate a shared tree from multiple threads without external coordination. For parallel record processing, use [NDJSON parallel reads](ndjson.md), which give each virtual thread its own parsed record.