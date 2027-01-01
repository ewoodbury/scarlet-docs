# Types and nested types: the API guide

A table is an ordered list of named, typed columns. Each column has one
kind, and each cell carries its kind. See [Types and nulls](types.html)
and [`api-core`](api-core.html) for the data model, and the generated
[Scaladoc](api/scarlet-core/com/ewoodbury/scarlet/core/ColumnKind.html)
and [Javadoc](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Table.html)
for complete listings.

## Scalar kinds

The `Column` factories build one column per kind; the Java
`Table.builder()` has one method per kind. `Decimal` is stored as a
scaled `Long` (precision 1–18, scale 0–precision); `Date` is days since
1970-01-01, `Timestamp` microseconds, and `Time` microseconds since
midnight.

```scala source=examples/ApiGuide1506Scalars.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.Sql

object ApiGuide1506Scalars:
  case class Sample(id: Int, total: Long, score: Double, ok: Boolean, name: String, price: BigDecimal, day: java.time.LocalDate, note: Option[Long])

  def main(args: Array[String]): Unit =
    // Decimal is stored as a scaled Long (price 1.5 is 15 at scale 1);
    // Date is days since 1970-01-01. The nullable* factories take a
    // present mask: false means the cell is Null.
    val sample = Dataset.fromColumns(
      Vector(
        Column.int32("id", Array(1, 2)),
        Column.int64("total", Array(40L, 15L)),
        Column.float64("score", Array(1.5, 2.5)),
        Column.bool("ok", Array(true, false)),
        Column.utf8("name", Array("ada", "grace")),
        Column.decimal("price", 4, 1, Array(15L, 20L)),
        Column.date("day", Array(19737, 19738)),
        Column.nullableInt64("note", Array(7L, 0L), Array(true, false)),
      ),
    )
    Sql
      .run("select * from t order by id", Map("t" -> sample))
      .as[Sample]
      .foreach { s => println(s"${s.id} ${s.total} ${s.score} ${s.ok} ${s.name} ${s.price} ${s.day} ${s.note.getOrElse("Null")}") }
```

Output:

```text
1 40 1.5 true ada 1.5 2024-01-15 7
2 15 2.5 false grace 2.0 2024-01-16 Null
```

In Java, `Row.values()` boxes each cell as its plain Java type, and the
typed accessors (`decimal`, `localDate`, `instant`, `localTime`, `uuid`,
`bytes`) read the corresponding kinds. `isNull(ordinal)` reports a null
cell.

```java source=examples/ApiGuide1506Scalars.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class ApiGuide1506Scalars {
  public static void main(String[] args) throws Exception {
    Table sample =
        Table.builder()
            .int32("id", new int[] {1, 2})
            .int64("total", new long[] {40L, 15L})
            .decimal("price", 4, 1, new long[] {15L, 20L})
            .date("day", new int[] {19737, 19738})
            .nullableInt64("note", new long[] {7L, 0L}, new boolean[] {true, false})
            .build();

    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(sample)) {
        System.out.println(
            Arrays.toString(row.values())
                + " price=" + row.decimal(2)
                + " day=" + row.localDate(3)
                + " noteNull=" + row.isNull(4));
      }
    }
  }
}
```

Output:

```text
[1, 40, 15, 19737, 7] price=1.5 day=2024-01-15 noteNull=false
[2, 15, 20, 19738, null] price=2.0 day=2024-01-16 noteNull=true
```

## Nulls

Nullability is a property of the column, not of the value type. The
`nullable*` factories take a `present` mask: `false` means the cell is
`Null`. In `Dataset.fromRecords`, an `Option` field is nullable and
`None` is a null cell. A null key is dropped by the pair
`reduceByKey` and `groupByKey` operations and never matches in a join; a
SQL `GROUP BY` keeps one null group instead.

## Nested columns

Three kinds hold other values: `Struct(fields)`, `List(element)`, and
`Map(key, value)`. A null list, an empty list, and a list that contains
a null are three different values, as are a null map and an empty map.
Nested columns are read from Parquet and written back to it. In SQL, a
struct field is reached by name (`p.x`), a list element by a 1-based
index (`l[1]`, negative counts from the end), and a map value by key
(`m['k']`).

```scala source=examples/ApiGuide1506Nested.scala
import java.nio.file.Files

import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{Cell, ColumnField, ColumnKind, Row}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object ApiGuide1506Nested:
  case class Point(id: Long, x: Option[Int], y: Option[String], first: Option[Long])

  def main(args: Array[String]): Unit =
    val point = ColumnKind.Struct(
      Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
    )
    val fields = Vector(
      ColumnField("id", ColumnKind.Int64),
      ColumnField("p", point),
      ColumnField("l", ColumnKind.List(ColumnKind.Int64)),
    )
    def pt(x: Int, y: String): Cell =
      Cell.Struct(
        Row(
          Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
          Vector(Cell.Int32(x), Cell.Utf8(y)),
        ),
      )
    val rows = Vector(
      Row(fields, Vector(Cell.Int64(1L), pt(10, "a"), Cell.List(Vector(Cell.Int64(5L), Cell.Int64(7L))))),
      Row(fields, Vector(Cell.Int64(2L), pt(20, "b"), Cell.List(Vector.empty))),
      Row(fields, Vector(Cell.Int64(3L), Cell.Null, Cell.List(Vector(Cell.Int64(9L))))),
    )
    val path = Files.createTempFile("nested", ".parquet")
    try
      ParquetWriter.write(Dataset.from(rows), path)
      val tables = Map("t" -> Dataset.fromSource(ParquetReader.source(path)))
      val result = Sql.run("select id, p.x, p.y, l[1] as first from t order by id", tables)
      result match
        case QueryResult.Rows(_) => result.as[Point].foreach(p => println(s"${p.id} ${p.x.getOrElse("Null")} ${p.y.getOrElse("Null")} ${p.first.getOrElse("Null")}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")
    finally Files.deleteIfExists(path)
```

Output:

```text
1 10 a 5
2 20 b Null
3 Null Null 9
```

The same SQL reads nested values in Java once the file is scanned with
`Parquet.scan`, which reads the file's own schema. The Java builders
have no nested factories, so nested data arrives through Parquet.

```java source=examples/ApiGuide1506Nested.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

public class ApiGuide1506Nested {
  // A small Parquet file with a struct column p and a list column l,
  // embedded so this example is self-contained. Nested columns arrive
  // through Parquet; the builders have no nested factories.
  static final String NESTED_PARQUET =
      "UEFSMRUAFTwVPCwVBhUAFQYVBgAAAgAAAAYBAQAAAAAAAAACAAAAAAAAAAMAAAAAAAAAGREAGRgIAQAAAAAAAAAZGAgDAAAAAAAAABUAGRYAABkcFggVXhYAAAAVABUgFSAsFQYVABUGFQYAAAQAAAAEAgIACgAAABQAAAAZEQAZGAQKAAAAGRgEFAAAABUAGRYCABkcFrgBFUIWAAAAFQAVJBUkLBUGFQAVBhUGAAAEAAAABAICAAEAAABhAQAAAGIZEQAZGAFhGRgBYhUAGRYCABkcFr4CFUYWAAAAFQAVWBVYLBUIFQAVBhUGAAAGAAAAAgACAQQABgAAAAQDAgECAwUAAAAAAAAABwAAAAAAAAAJAAAAAAAAABkRABkYCAUAAAAAAAAAGRgICQAAAAAAAAAVABkWAgAZHBa8AxV6FgAAABUCGYxIBnNjaGVtYRUGABUEJQIYAmlkADUCGAFwFQQAFQIlAhgBeAAVDCUCGAF5JQBMHAAAADUCGAFsFQIVBkw8AAAANQQYBGxpc3QVAgAVBCUCGAdlbGVtZW50ABYGGRwZTCYIHBUEGSUABhkYAmlkFQAWBhZeFl4mCDw2ACgIAwAAAAAAAAAYCAEAAAAAAAAAAAAWpAEVFBZmFT4AJrgBHBUCGSUABhkoAXABeBUAFgYWQhZCJrgBPDYCKAQUAAAAGAQKAAAAAAAWqAIVFhb6ARUuACa+AhwVDBklAAYZKAFwAXkVABYGFkYWRia+Ajw2AigBYhgBYQAAFqYDFRYWhAMVIgAmvAMcFQQZJQAGGTgBbARsaXN0B2VsZW1lbnQVABYIFnoWeia8Azw2AigICQAAAAAAAAAYCAUAAAAAAAAAAAAW9AQVFha2BBU+ABbgAhYGACgPc2NhcmxldC1wYXJxdWV0GUwcAAAcAAAcAAAcAAAAdgEAAFBBUjE=";

  public static void main(String[] args) throws Exception {
    Path path = Files.createTempFile("nested", ".parquet");
    Files.write(path, Base64.getDecoder().decode(NESTED_PARQUET));

    // scan reads the file's own schema, including the struct and list.
    Table nested = Parquet.scan(path);
    try (Engine engine = Engine.create()) {
      var result =
          engine.sql(
              "select id, p.x, p.y, l[1] as first from nested order by id",
              Map.of("nested", nested));
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
    Files.deleteIfExists(path);
  }
}
```

Output:

```text
[1, 10, a, 5]
[2, 20, b, null]
[3, null, null, 9]
```

## What is not supported

- No nested struct, list, or map columns in the `Column` factories or
  the Java builders: nested data comes from Parquet.
- No whole struct, list, or map as a comparison, group, sort, or join
  key. Compare a field inside it instead. See
  [SQL](sql.html#nested).
- No `Float64` or `Bool` group keys, and no `ORDER BY` on `FLOAT`. See
  [Query limits](limits.html#what-0-1-does-not-do).
