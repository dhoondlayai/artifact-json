---
description: Format conversion with JsonConverter between JSON, CSV, XML, YAML, Properties, Markdown, and HTML tables.
---

# Format conversion

`JsonConverter` is the single entry point for text-format conversion. All conversions are implemented in this repository and require no additional artifacts.

## Supported directions

| Format | From JSON | To JSON |
| :--- | :--- | :--- |
| Compact / pretty / minified JSON | `toString`, `toCompactString`, `toPrettyString`, `toMinified` | `FastJsonEngine.parse` |
| CSV | `toCsv` | `fromCsv` |
| XML | `toXml` | Not provided |
| YAML | `toYaml` | `fromYaml` (simple subset) |
| Properties | `toProperties` | Not provided |
| Markdown table | `toMarkdownTable` | Not provided |
| HTML table | `toHtmlTable` | Not provided |

For unsupported directions, use the format's own parser or convert through an intermediate JSON document.

## JSON text

```java
import io.github.dhoondlayai.artifact.json.convert.JsonConverter;
import io.github.dhoondlayai.artifact.json.model.JsonNode;

JsonNode node = FastJsonEngine.parse(source);

String compact = JsonConverter.toCompactString(node);
String pretty = JsonConverter.toPrettyString(node, 2);
String minified = JsonConverter.toMinified(node);
```

> **Note:** For direct stream output and canonical JSON, use [`JsonWriter`](serialization.md).

## CSV

`toCsv` expects an array of objects. Headers come from the keys of the first object. Missing fields become empty cells. Values are quoted only when they contain the delimiter, a quote, or a newline.

```java
import io.github.dhoondlayai.artifact.json.model.JsonArray;

JsonArray rows = JsonConverter.fromCsv("""
        id,name,total
        1,Ada,42.5
        2,Grace,17
        """);

String csv = JsonConverter.toCsv(rows);
String semicolons = JsonConverter.toCsv(rows, ';', true);
String withoutHeader = JsonConverter.toCsv(rows, ',', false);
```

`fromCsv` uses the first line as headers and auto-detects `null`, booleans, integers, and decimals. Everything else remains a string. Rows shorter than the header produce empty cells.

CSV quoting handles embedded commas, quotes, and newlines. A cell that is intentionally empty is read back as JSON `null`.

## XML

```java
String xml = JsonConverter.toXml(node, "root");
```

Objects become elements, scalar values become text content, and arrays become repeated elements with the array's tag name. Tag names are sanitized to XML-safe characters. Text is XML-escaped.

> **Note:** Attributes and mixed content are not modeled. This is an export format for tree-shaped JSON, not a general XML binding.

## YAML

```java
String yaml = JsonConverter.toYaml(node);
JsonNode parsed = JsonConverter.fromYaml(yaml);
```

The YAML writer handles nested objects and arrays with two-space indentation and quotes strings that could be misread as other scalar types.

The YAML reader is intentionally small: it supports block mappings and nested mappings, comments, and scalar detection. It does not parse block sequences, anchors, aliases, multi-document streams, or advanced scalar syntax. For complex YAML, use a dedicated YAML library and convert its result to JSON first.

## Properties

```java
String properties = JsonConverter.toProperties(node);
```

Nested objects are flattened with dot-separated keys. Array elements are indexed from zero:

```text
server.host=localhost
server.port=8080
roles.0=admin
roles.1=engineer
```

Values are written with backslashes escaped. `null` becomes an empty value. The output is intended for simple configuration export; it is not a full `java.util.Properties` escaping implementation.

## Tables

### Markdown

```java
String markdown = JsonConverter.toMarkdownTable(rows);
```

### HTML

```java
String html = JsonConverter.toHtmlTable(rows);
String styled = JsonConverter.toHtmlTable(rows, "data-table");
```

Both table converters expect an array of objects and use the first object's keys as columns. Markdown cells are written as-is; escape pipe characters in values if they can contain `|`. HTML values are escaped.

## Choosing the right API

| Need | API |
| :--- | :--- |
| Read or write JSON | `FastJsonEngine`, `JsonWriter` |
| Exchange tabular data | `JsonConverter.toCsv`, `fromCsv` |
| Feed an XML consumer | `JsonConverter.toXml` |
| Human-readable configuration | `JsonConverter.toYaml`, `toProperties` |
| Documentation table | `JsonConverter.toMarkdownTable` |
| Report or email table | `JsonConverter.toHtmlTable` |

## Related pages

- [Serialization](serialization.md)
- [Parsing and options](parsing.md)
- [SQL-like queries](query.md)