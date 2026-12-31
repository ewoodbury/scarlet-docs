# Scala quickstart

New to Scarlet? Start with the [Guide](guide.html). This page is a short tour of the Scala API. Scarlet 0.1.0-SNAPSHOT is built from source. You need JDK 17 or newer, Scala 3.9.0 (3.10.1 is also checked), and sbt 1.10.11.

AGENT-COPY-BUTTON

## Build from source {#build}

Run this from the repository root. It installs the publishable modules in your local Ivy repository; there is no Maven Central release yet.

```sh
sbt publishLocal
```

The full test suite is optional: `sbt test` takes over ten minutes and is not needed to run the first program.

Then add the umbrella dependency to your build:

```scala
libraryDependencies += "com.ewoodbury" %% "scarlet" % "0.1.0-SNAPSHOT"
```

## The core idea {#idea}

A `Dataset[A]` is a lazy, immutable collection. Transformations (`map`, `filter`, `reduceByKey`, joins) build a plan and run nothing; actions (`collect`, `count`, `take`, `first`, `sum`) execute the plan. A `Table` is a `Dataset[Row]`: rows of typed cells, built from `Column` factories. SQL runs over tables and builds the same plans as the Scala API.

## First Scala program {#scala}

Key-value datasets come from plain collections. Filter, map, and reduce by key, then collect:

```scala
import com.ewoodbury.scarlet.api.Dataset

object Totals:
  def main(args: Array[String]): Unit =
    val orders = Dataset.from(
      Seq("ada" -> 40, "ada" -> 15, "grace" -> 20, "grace" -> 80, "linus" -> 5),
    )

    val totals = orders
      .filter { case (_, amount) => amount >= 10 }
      .map { case (customer, amount) => customer -> amount.toLong }
      .reduceByKey(_ + _)
      .sortBy(_._1)

    totals.collect().foreach { case (customer, total) => println(s"$customer: $total") }
```

Output:

```text
ada: 55
grace: 100
```

`reduceByKey` needs an associative, commutative `op`; a null key is dropped. Unsorted order is unspecified, so sort before collecting when order matters. See [Transformations](transformations.html) and [Joins](joins.html).

## Tables and columns {#tables}

`Dataset.fromColumns` builds a table from typed `Column` factories. Every factory copies the caller's arrays; the `nullable*` variants take a `present` mask where `false` is a null cell.

```scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.Sql

object Table:
  case class Order(customer: Int, amount: Long, note: String)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
        Column.utf8("note", Array("first", "second", "first", "second", "first")),
      ),
    )

    println(s"rows: ${orders.count()}")
    Sql
      .run("select customer, amount, note from orders", Map("orders" -> orders))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount} ${order.note}") }
```

Output:

```text
rows: 5
1 40 first
1 15 second
2 20 first
2 80 second
3 5 first
```

See [Datasets and tables](datasets.html) and [Types and nulls](types.html) for the full kind list and null rules.

## SQL {#sql}

`Sql.run` takes one `SELECT` statement and a map of table names to tables. Row results come back as `QueryResult.Rows` holding a lazy `Dataset[Row]`; scalar aggregates come back as `QueryResult.Value`.

```scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlTotals:
  case class Total(customer: Int, total: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    val tables = Map("orders" -> orders)

    Sql
      .run(
        "select customer, sum(amount) as total from orders group by customer order by customer",
        tables,
      )
      .as[Total]
      .foreach { total => println(s"${total.customer} ${total.total}") }

    Sql.run("select count(*) from orders", tables) match
      case QueryResult.Value(Some(total), _) => println(s"count: $total")
      case QueryResult.Value(None, _) => println("count: null")
      case QueryResult.Rows(_) => println("unexpected rows")
```

Output:

```text
1 55
2 100
3 5
count: 5
```

Supported: joins, grouping, windows, CTEs, set operations, and parameters via `Sql.prepare`. See [SQL](sql.html).

## I/O {#io}

Readers return `Dataset[Row]` tables; writers take a table and a path. Most readers take the schema from the caller as a `Vector[ColumnField]` (the Java `Parquet.scan` reads Parquet columns from the file); the writer derives its schema from the collection's first row. Parquet lives in its own module, so add `"com.ewoodbury" %% "scarlet-parquet" % "0.1.0-SNAPSHOT"` alongside the umbrella dependency. Parquet, CSV, and NDJSON round-trip through the same table:

```scala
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

See [I/O and Parquet](io.html).

## Inspecting a plan {#explain}

`explain()` returns the plan and the path the planner chooses, columnar or row fallback, without running user functions. Per-query bounds (memory, row limits, timeout) go on actions as `QueryOptions`. See [Performance](performance.html).

## Where next {#next}

- [Datasets and tables](datasets.html), [Transformations](transformations.html), [Joins](joins.html) and [Types and nulls](types.html) for the typed Scala API.
- [SQL](sql.html) for the statement set, windows, and parameters.
- [API Reference](api-dataset.html) for every public type and method.
- [Java](java.html) if you are calling Scarlet from Java 17+.
