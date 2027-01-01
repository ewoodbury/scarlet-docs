# Reading and writing: the API guide

Readers return `Dataset[Row]` tables in Scala and `Table` values in Java;
writers take a table and a path. Most readers take the schema from the
caller — a `Vector[ColumnField]` in Scala, a `Columns` builder in Java —
and the Java `Parquet.columns` reads the schema from the file itself. See
[I/O and Parquet](io.html), the
[quickstart](quickstart.html), [`api-io`](api-io.html), and
[`javaapi.io`](api-java-io.html) for the concepts and signatures, and the
generated [Scaladoc](api/scarlet-io/com/ewoodbury/scarlet/io/CsvReader$.html)
and [Javadoc](api/scarlet-io/com/ewoodbury/scarlet/javaapi/io/Io$.html)
for complete listings.

## Building a table from in-memory data

`Dataset.fromRecords` takes a sequence of case-class values: the columns
are the fields, in declaration order, and `Option` fields are nullable.
`Dataset.fromColumns` builds a table from typed `Column` factories, in one
partition. In Java, `Table.builder()` takes one method per column kind.

```scala source=examples/ApiGuide1502FromRecords.scala
import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.sql.Sql

object ApiGuide1502FromRecords:
  case class Order(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    // fromRecords takes a sequence of case-class values; the columns are
    // the fields, in declaration order. The result is a table of Rows.
    val orders = Dataset.fromRecords(
      Seq(Order(1, 40L), Order(1, 15L), Order(2, 20L)),
    )
    Sql
      .run("select customer, amount from orders", Map("orders" -> orders))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount}") }
```

Output:

```text
1 40
1 15
2 20
```

## CSV

`CsvWriter.write(collection, path)` writes a header row and comma-delimited
rows. `CsvReader.read(path, schema)` reads with a header row and the
declared schema; `delimiter`, `hasHeader`, and `projection` (a list of
column names to read) are optional, and `CsvReader.infer` samples a file
and proposes a schema. In Java, `Io.writeCsv` and `Io.readCsv` take a
`Table` and a `Columns` schema.

```scala source=examples/ApiGuide1502CsvRoundTrip.scala
import java.nio.file.{Files, Path}

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{ColumnField, ColumnKind}
import com.ewoodbury.scarlet.io.{CsvReader, CsvWriter}
import com.ewoodbury.scarlet.sql.Sql

object ApiGuide1502CsvRoundTrip:
  case class Order(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val path = Files.createTempFile("orders", ".csv")
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2)),
        Column.int64("amount", Array(40L, 15L, 20L)),
      ),
    )
    CsvWriter.write(orders, path)
    println(Files.readString(path).trim.replace("\n", "\\n"))

    val schema = Vector(
      ColumnField("customer", ColumnKind.Int32),
      ColumnField("amount", ColumnKind.Int64),
    )
    Sql
      .run("select customer, amount from read", Map("read" -> CsvReader.read(path, schema)))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount}") }
    Files.deleteIfExists(path)
```

Output:

```text
customer,amount\n1,40\n1,15\n2,20
1 40
1 15
2 20
```

```java source=examples/ApiGuide1502CsvRoundTrip.java
import com.ewoodbury.scarlet.javaapi.Columns;
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.io.Io;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class ApiGuide1502CsvRoundTrip {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build();

    Path path = Files.createTempFile("orders", ".csv");
    Io.writeCsv(orders, path);
    System.out.println(Files.readString(path).trim().replace("\n", "\\n"));

    Columns schema =
        Columns.builder().int32("customer").int64("amount").build();
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(Io.readCsv(path, schema))) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
    Files.deleteIfExists(path);
  }
}
```

Output:

```text
customer,amount\n1,40\n1,15\n2,20
[1, 40]
[1, 15]
[2, 20]
```

## NDJSON

`NdjsonReader.read(path, schema)` reads one JSON object per line, with an
optional `projection`; unknown keys are ignored and blank lines are
skipped. `NdjsonWriter.write(collection, path)` writes one object per
line. In Java, `Io.readNdjson` and `Io.writeNdjson` take the same
`Columns` schema. There is no general JSON reader: JSON files use NDJSON,
one object per line.

## Parquet

`ParquetWriter.write(collection, path)` writes with `rowGroupRows`
(default 65,536) and `ParquetCompression` (Uncompressed, Snappy, or Zstd).
The schema comes from the first row; an empty collection is refused, and
`Time` columns are refused by name. The writer collects the whole result
first, so a result must fit in memory to be written.

`ParquetReader.read(path, schema)` matches the schema positionally:
column count, names, and kinds must agree. `ParquetReader.source(path,
fields)` returns a lazy `TableSource` that opens the file on each scan,
one row group at a time. In Java, `Parquet.read(path, columns)` takes a
declared schema, `Parquet.scan(path)` reads the file's own schema, and
`Parquet.columns(path)` returns that schema for reuse.

```scala source=examples/ApiGuide1502ParquetRoundTrip.scala
import java.nio.file.Files

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{ColumnField, ColumnKind}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.Sql

object ApiGuide1502ParquetRoundTrip:
  case class Order(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val path = Files.createTempFile("orders", ".parquet")
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2)),
        Column.int64("amount", Array(40L, 15L, 20L)),
      ),
    )
    ParquetWriter.write(orders, path)

    val schema = Vector(
      ColumnField("customer", ColumnKind.Int32),
      ColumnField("amount", ColumnKind.Int64),
    )
    Sql
      .run("select customer, amount from read", Map("read" -> ParquetReader.read(path, schema)))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount}") }
    Files.deleteIfExists(path)
```

Output:

```text
1 40
1 15
2 20
```

```java source=examples/ApiGuide1502ParquetRoundTrip.java
import com.ewoodbury.scarlet.javaapi.Columns;
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class ApiGuide1502ParquetRoundTrip {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build();

    Path path = Files.createTempFile("orders", ".parquet");
    Parquet.write(orders, path);

    // Parquet.columns reads the schema from the file itself.
    Columns schema = Parquet.columns(path);
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(Parquet.read(path, schema))) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
    Files.deleteIfExists(path);
  }
}
```

Output:

```text
[1, 40]
[1, 15]
[2, 20]
```

## JDBC

`Jdbc.source(resultSet)` returns a lazy `TableSource` over a JDBC
`ResultSet`, pulling at most 4,096 rows per batch by default; it takes
ownership of the result set. SQL types map to column kinds — integers,
doubles, characters, decimals, dates, timestamps, binary, and UUID — and
unmapped types are refused, naming the column and SQL type. See
[I/O and Parquet](io.html#jdbc).

## What is not supported

- No general JSON reader: use NDJSON, one object per line.
- No schema inference for Parquet in Scala: declare the schema, or use
  the Java `Parquet.columns`/`Parquet.scan`. `CsvReader.infer` covers
  CSV only.
- No nested struct, list, or map columns in the dataset builders:
  nested data comes from Parquet. See [Types and nulls](types.html).
- No `Time` columns in Parquet output, and no writing an empty
  collection to Parquet.
