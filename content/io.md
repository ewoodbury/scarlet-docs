# I/O and Parquet

Readers return `Dataset[Row]` tables. Writers take a `Dataset[Row]` and a path. Most readers take the schema from the caller as a `Vector[ColumnField]`; the Java `Parquet.scan` reads Parquet columns from the file instead. See [Types and nulls](types.html) for the kinds.

## CSV {#csv}

`CsvReader.read(path, schema)` reads a CSV file with a header row, comma delimiter, and one partition. `delimiter`, `hasHeader`, and `projection` (a list of column names to read) are optional. `CsvReader.infer` samples a file and proposes a schema. `CsvWriter.write(collection, path)` writes rows with a header.

```scala source=examples/CsvRoundTrip.scala
import java.nio.file.{Files, Path}

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{ColumnField, ColumnKind}
import com.ewoodbury.scarlet.io.{CsvReader, CsvWriter}
import com.ewoodbury.scarlet.sql.Sql

object CsvRoundTrip:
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

## NDJSON {#ndjson}

`NdjsonReader.read(path, schema)` reads one JSON object per line, with an optional `projection`. Unknown keys are ignored, blank lines are skipped, and a nested object or array under a projected key is refused. `NdjsonWriter.write(collection, path)` writes one object per line. There is no JSON reader: JSON files use NDJSON, one object per line.

## Parquet {#parquet}

`ParquetReader.read(path, schema)` reads a Parquet file positionally: column count, names, and kinds must agree, decimals down to precision and scale. `projection` reads only the named columns. `RowGroupFilter.between(column, low, high)` and `RowGroupFilter.notNull(column)` skip row groups whose statistics prove they hold no matching rows; skipping never changes the result.

`ParquetReader.source(path, fields)` returns a lazy `TableSource` that opens the file on each scan, one row group at a time. `ParquetReader.batches` yields one column batch per row group.

The reader accepts UNCOMPRESSED, SNAPPY, GZIP, and ZSTD files with PLAIN, RLE_DICTIONARY, or DELTA_BINARY_PACKED values, and v1 and v2 data pages. Struct, list, and map columns can be read, and `ParquetWriter` writes nested columns too. Other codecs and encodings, `TIMESTAMP(NANOS)`, `TIME`, and INT96 columns are refused by name, but only when a query uses the column: a column Scarlet cannot read does not stop a query that never touches it. The grouped-scan cursor path still refuses v2 data pages.

`ParquetWriter.write(collection, path)` writes with `rowGroupRows` (default 65,536) and `ParquetCompression` (Uncompressed, Snappy, or Zstd). The schema comes from the first row; an empty collection is refused, and `Time` columns are refused by name.

```scala source=examples/ParquetRoundTrip.scala
import java.nio.file.Files

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{ColumnField, ColumnKind}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.Sql

object ParquetRoundTrip:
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

## JDBC {#jdbc}

`Jdbc.source(resultSet)` returns a lazy `TableSource` over a JDBC `ResultSet`, pulling at most 4,096 rows per batch by default. It takes ownership of the result set. SQL types map to column kinds: `BOOLEAN` and `BIT` to `Bool`, `TINYINT`, `SMALLINT`, and `INT` to `Int32`, `BIGINT` to `Int64`, `REAL`/`FLOAT` to `Float32`, `DOUBLE` to `Float64`, character types to `Utf8`, `DECIMAL`/`NUMERIC` to `Decimal`, `DATE` to `Date`, `TIME` to `Time`, `TIMESTAMP` and `TIMESTAMP_WITH_TIMEZONE` to `Timestamp`, binary types to `Binary`, and `OTHER` to `Uuid`. SQL NULL is an absent cell. Unmapped types are refused, naming the column and SQL type.
