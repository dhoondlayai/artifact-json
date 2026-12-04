---
description: SQL-like queries over JSON arrays with JsonQuery: select, where, order, limit, join, grouping, and aggregation.
---

# SQL-like queries

`JsonQuery` runs SQL-style operations over a `JsonArray` of `JsonObject` rows. It works on the in-memory model and does not parse a query string.

Every builder method returns the same query, so calls can be chained. Terminal operations are `execute`, `count`, `sum`, `avg`, `min`, `max`, `groupBy`, and `findFirst`.

## Build and execute a query

```java
import io.github.dhoondlayai.artifact.json.model.JsonArray;
import io.github.dhoondlayai.artifact.json.query.JsonQuery;

JsonArray orders = loadOrders();

JsonArray result = JsonQuery.from(orders)
        .select("id", "customerId", "total")
        .whereGt("total", 100.0)
        .whereContains("status", "paid")
        .orderBy("total", true)
        .limit(10)
        .execute();
```

`execute()` returns a new `JsonArray`. Without `select`, each output row is the source `JsonObject`. With `select`, a new object is created containing only the selected top-level fields. Field values are references to the source nodes; use `deepCopy()` if the result must be independent.

## Select and alias

```java
JsonArray result = JsonQuery.from(orders)
        .selectAs("customerId", "customer")
        .select("total")
        .execute();
```

Each selected name is a direct field of the row. Nested dot-paths are not resolved by `select`; select a top-level field and project nested values afterwards, or flatten the document first.

## Filter

All filter methods are combined with `AND`.

| Method | Condition |
| :--- | :--- |
| `whereEq(field, value)` | Field equals the raw value |
| `whereNotEq(field, value)` | Field does not equal the raw value |
| `whereGt(field, n)` | Numeric field is greater than `n` |
| `whereGte(field, n)` | Numeric field is greater than or equal to `n` |
| `whereLt(field, n)` | Numeric field is less than `n` |
| `whereLte(field, n)` | Numeric field is less than or equal to `n` |
| `whereBetween(field, low, high)` | Numeric field is inside the inclusive range |
| `whereContains(field, text)` | Case-sensitive substring |
| `whereStartsWith(field, prefix)` | Case-sensitive prefix |
| `whereEndsWith(field, suffix)` | Case-sensitive suffix |
| `whereMatches(field, regex)` | Entire string matches the Java regex |
| `whereIn(field, values...)` | Raw value is in the supplied set |
| `whereNull(field)` | Field is absent or JSON `null` |
| `whereNotNull(field)` | Field exists and is not JSON `null` |

> **Note:** Numeric comparisons treat a missing or non-numeric field as `0.0`. Text filters treat a missing field as the empty string.

> **Note:** `whereEq` and `whereIn` compare the stored Java value. A JSON integer parsed as `Integer` equals `1`, not `1L` or `"1"`.

### Custom predicates

```java
JsonArray result = JsonQuery.from(orders)
        .where(row -> row.getDouble("total").orElse(0.0) > 50.0)
        .execute();
```

Combine alternatives with `whereOr`:

```java
JsonArray result = JsonQuery.from(orders)
        .whereOr(
                row -> row.getString("status").orElse("").equals("paid"),
                row -> row.getString("status").orElse("").equals("shipped"))
        .execute();
```

### Sub-query membership

```java
JsonArray activeCustomers = loadActiveCustomers();

JsonArray result = JsonQuery.from(orders)
        .whereInSubQuery("customerId", activeCustomers, "id")
        .execute();
```

The sub-query compares textual values of the named field.

## Sort, page, and deduplicate

```java
JsonArray page = JsonQuery.from(orders)
        .orderBy("total", true)        // true = descending
        .thenBy("id", false)           // secondary key
        .page(2, 25)                   // page numbers are zero-based
        .distinct()
        .execute();
```

`page(page, size)` is equivalent to `offset(page * size).limit(size)`. `distinct` compares rows by their compact JSON string.

`orderBy` compares numbers numerically and other comparable scalar values naturally. `thenBy` adds a numeric secondary key. Rows that do not have the sort field compare as equal.

## Join

```java
JsonArray enriched = JsonQuery.from(orders)
        .join(customers, "customerId", "id")
        .execute();
```

This is an inner join. A right-side index is built from `rightKey`, and each matching left row is merged with the right row. Right-side fields overwrite left-side fields with the same name. Because merge is recursive for nested objects, the left row is updated in place during projection. Clone input rows first if the source must remain unchanged.

## Transform rows

```java
JsonArray result = JsonQuery.from(orders)
        .transform(row -> {
            row.put("totalWithTax", row.getDouble("total").orElse(0.0) * 1.2);
            return row;
        })
        .select("id", "totalWithTax")
        .execute();
```

Transforms run after filtering and before projection. A transform must return a non-null `JsonObject`.

## Aggregation

Aggregation methods apply the configured `where` filters. They do not apply `select`, `orderBy`, `limit`, `offset`, `distinct`, `join`, or `transform`.

```java
long count = JsonQuery.from(orders)
        .whereEq("status", "paid")
        .count();

double total = JsonQuery.from(orders)
        .whereGte("total", 0.0)
        .sum("total");

OptionalDouble average = JsonQuery.from(orders).avg("total");
OptionalDouble smallest = JsonQuery.from(orders).min("total");
OptionalDouble largest = JsonQuery.from(orders).max("total");
```

`sum` returns `0.0` when no rows match. The other numeric aggregations return an empty `OptionalDouble` when there are no rows.

### Group

```java
Map<String, JsonArray> byStatus =
        JsonQuery.from(orders).groupBy("status");
```

Rows without the field are grouped under `"__null__"`. Groups preserve encounter order.

### First match

```java
Optional<JsonObject> first = JsonQuery.from(orders)
        .whereEq("status", "paid")
        .findFirst();
```

## Parallel execution

```java
JsonArray result = JsonQuery.from(largeArray)
        .parallel()
        .whereGt("score", 90)
        .execute();
```

> **Warning:** `parallel()` uses the common fork-join pool for filtering and sorting. Use it only for large arrays and thread-safe predicates. Custom predicates must not mutate shared state.

## Errors

Query failures are wrapped in `JsonQueryException`. Typical causes are a null source array, a comparator that cannot compare mixed types, or a predicate that throws. Non-object elements in the source array are ignored.

## Related pages

- [Deep search](search.md)
- [Format conversion](conversion.md)
- [Core model](core-model.md)