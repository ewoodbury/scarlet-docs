# Types and nulls

A `Table` is an ordered list of named, typed columns. Each column has one kind. A row is a `Row` of `ColumnField`s (name and kind) and `Cell` values, in column order.

## Column kinds {#kinds}

| Kind | Scala factory | Stored as |
| --- | --- | --- |
| `Int32` | `Column.int32` | 32-bit integer |
| `Int64` | `Column.int64` | 64-bit integer |
| `Float32` | `Column.float32` | 32-bit float |
| `Float64` | `Column.float64` | 64-bit float |
| `Bool` | `Column.bool` | boolean |
| `Utf8` | `Column.utf8` | string |
| `Date` | `Column.date` | days since 1970-01-01 |
| `Timestamp` | `Column.timestamp` | microseconds since 1970-01-01T00:00:00, no zone |
| `Time` | `Column.time` | microseconds since midnight |
| `Binary` | `Column.binary` | immutable byte run |
| `Uuid` | `Column.uuid` | two 64-bit halves |
| `Decimal(precision, scale)` | `Column.decimal` | scaled `Long`, not a double |

Decimal precision runs from 1 through 18; scale runs from 0 through the precision. The stored `Long` is the unscaled value: the decimal value multiplied by `10^scale`. A result can be wider: a sum reaches up to 38 digits.

`Binary` and `Uuid` are usable as keys. Equality and hashing compare by value — the bytes, or both UUID halves. `Binary` orders as unsigned bytes, shorter prefix first; `Uuid` orders by the most significant 64-bit half as unsigned, then the least significant half as unsigned, with nulls last. Both work as `ORDER BY`, `GROUP BY`, and join keys, and as window `PARTITION BY` and `ORDER BY` keys. Grouping keeps one null group and an empty binary counts as its own group; join keys never match nulls.

## Cells {#cells}

Each cell carries its kind: `Int32(value)`, `Int64(value)`, `Float32(value)`, `Float64(value)`, `Bool(value)`, `Utf8(value)`, `Date(days)`, `Timestamp(micros)`, `Time(micros)`, `Binary(value)`, `Uuid(msb, lsb)`, `Decimal(precision, scale, value)`, or `Null`.

## Nested columns {#nested}

Three kinds hold other values: `Struct(fields)`, `List(element)`, and `Map(key, value)`. A struct cell is `Struct(row)`, holding one value per field; a list cell is `List(values)`, holding the elements in order; a map cell is `Map(entries)`, holding key and value pairs in file order. A map key is never null.

Any level can be null, and the distinctions stay distinct: a null list, an empty list, and a list that contains a null are three different values, as are a null map and an empty map. Nested columns are read from Parquet and written back to it.

## Nulls {#nulls}

Nullability is a property of the column, not of the value type. The `nullable*` `Column` factories take a `present` mask: `false` means the cell is `Null`. In `Dataset.fromRecords`, an `Option` field is nullable and `None` is a null cell.

Nulls behave as follows:

- A null key is dropped by the pair `reduceByKey` and `groupByKey` operations and never matches in a join; a SQL `GROUP BY` keeps one null group instead. See [Joins](joins.html#null-keys).
- A null cell compares equal in `intersect` and `except`.
- In comparisons, a null does not pass, except `<> false` on a non-bool column, which keeps the null. The full comparison rules are in the SQL guide.

## From records {#records}

`Dataset.fromRecords` maps case-class fields to kinds: `Int`, `Long`, `Float`, `Double`, `Boolean`, `String`, `BigDecimal`, `LocalDate`, `LocalDateTime`, `Instant`, `LocalTime`, `UUID`, and byte arrays. Boxed Java types are nullable; `Option` fields are nullable. A field type outside this list is refused, and the message names the field.
