# Coming from Spark or DuckDB

Scarlet is an in-process JVM engine: one `Engine`, one JVM, no cluster,
no driver and no separate process. The shape of the work is familiar —
build a table, run SQL over it, read plain values back — but there is
no session to start and no DataFrame API to learn first. This page
moves one small analysis over, in Scala and Java side by side. For the
full statement list see the [SQL guide](sql.html), for I/O the
[I/O and Parquet](io.html) page, and for the detailed API the
[API guide](api-guide-datasets.html).

## The shape of a query

Build a table from columns or from records, run one `SELECT` over it,
and read the rows back as plain values. `Dataset.fromRecords` maps
case-class fields to column kinds; in Java a `Table` is built with
`Table.builder()` and read with `engine.collect`.

```scala source=examples/Migration1512Plain.scala
import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object Migration1512Plain:
  case class Order(customer: Int, amount: Long)
  case class Spend(customer: Int, total: Long)

  def main(args: Array[String]): Unit =
    // Records map case-class fields to column kinds directly.
    val orders = Dataset.fromRecords(
      List(
        Order(1, 40L),
        Order(1, 15L),
        Order(2, 20L),
        Order(2, 80L),
        Order(3, 5L),
      ),
    )
    val grouped = Sql.run(
      "select customer, sum(amount) as total from orders group by customer order by customer",
      Map("orders" -> orders),
    )
    grouped match
      case QueryResult.Rows(_) =>
        grouped.as[Spend].foreach(s => println(s"customer ${s.customer}: total ${s.total}"))
      case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
customer 1: total 55
customer 2: total 100
customer 3: total 5
```

```java source=examples/Migration1512Plain.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class Migration1512Plain {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2, 2, 3})
            .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
            .build();

    // One engine, reused for every action; close it when done.
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(orders)) {
        System.out.println(Arrays.toString(row.values()));
      }
      System.out.println("rows: " + engine.count(orders));
    }
  }
}
```

Output:

```text
[1, 40]
[1, 15]
[2, 20]
[2, 80]
[3, 5]
rows: 5
```

## Parquet, parameters, and one engine

Write a table to Parquet, read it back, and query it with a prepared
statement: `?` placeholders bind as data, never as SQL, so a threshold
cannot change the statement. Parse once and bind a new value each
time, and keep one engine for the process — `Engine.create()` and
`close()` are the only lifecycle steps.

```scala source=examples/Migration1512Parquet.scala
import java.nio.file.Files

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{ColumnField, ColumnKind, QueryOptions}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.{PreparedQuery, QueryResult, SqlParam}

object Migration1512Parquet:
  case class Ordered(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val path = Files.createTempFile("orders", ".parquet")
    try
      val orders = Dataset.fromColumns(
        Vector(
          Column.int32("customer", Array(1, 1, 2, 2, 3)),
          Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
        ),
      )
      ParquetWriter.write(orders, path)

      val schema = Vector(
        ColumnField("customer", ColumnKind.Int32),
        ColumnField("amount", ColumnKind.Int64),
      )
      val read = ParquetReader.read(path, schema)
      // Parse once, then bind the threshold as data.
      val prepared = PreparedQuery.prepare(
        "select customer, amount from orders where amount > ? order by amount",
      )
      for threshold <- Seq(19L, 50L) do
        val result = prepared.run(
          Map("orders" -> read),
          Seq(SqlParam.Int(threshold)),
          QueryOptions.default,
        )
        result match
          case QueryResult.Rows(_) =>
            result.as[Ordered].foreach(o => println(s"${o.customer} ${o.amount}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")
    finally Files.deleteIfExists(path)
```

Output:

```text
2 20
1 40
2 80
2 80
```

```java source=examples/Migration1512Parquet.java
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class Migration1512Parquet {
  public static void main(String[] args) throws Exception {
    Path path = Files.createTempFile("orders", ".parquet");
    try {
      Table orders =
          Table.builder()
              .int32("customer", new int[] {1, 1, 2, 2, 3})
              .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
              .build();
      Parquet.write(orders, path);

      Table read = Parquet.read(path, Parquet.columns(path));
      try (Engine engine = Engine.create()) {
        // Parse once, then bind the threshold as data.
        PreparedQuery query =
            engine.prepare(
                "select customer, amount from orders where amount > ? order by amount");
        for (long threshold : new long[] {19L, 50L}) {
          QueryResult result =
              query.run(
                  Map.of("orders", read),
                  List.of(threshold),
                  QueryOptions.builder().build());
          for (var row : result.rows()) {
            System.out.println(Arrays.toString(row.values()));
          }
        }
      }
    } finally {
      Files.deleteIfExists(path);
    }
  }
}
```

Output:

```text
[2, 20]
[1, 40]
[2, 80]
[2, 80]
```

## Differences worth knowing

| | Spark | DuckDB | Scarlet |
| --- | --- | --- | --- |
| Where it runs | A cluster, through a session | An embedded process | One JVM, one machine |
| `7 / 2` | `3.5` | `3.5` | `3.5` (`Float64`) |
| `7 div 2` / `7 // 2` | `3` | `3` | `3` (`Int32`) |
| `i / 0` | Error | `Infinity` | `Infinity` |
| `i % 0` | Error | Error | Error: `divide by zero` |
| NaN in `ORDER BY` | Last | Last | Last, after every number, in both directions |
| Nulls in `ORDER BY` | Last | Last | Last, in both directions |

Division follows DuckDB, not Spark's integer `div`: `/` widens
integers to `Float64`, and `//` truncates. A zero divisor is an error
for `%` and `//`, but `/` by zero yields `Infinity` for floating
operands and for integers too. NaN compares greater than every number,
so it sorts after them ascending and first descending; nulls sort last
in both directions. The full list of what 0.1 refuses — including
`FLOAT` and `DOUBLE` group keys and whole nested columns as keys — is
in [Query limits](limits.html#what-0-1-does-not-do).

## Next

- [Guide](guide.html) — from an empty project to a query in a service.
- [SQL guide](sql.html) — every supported statement and function.
- [I/O and Parquet](io.html) — CSV, NDJSON, Parquet and JDBC.
- [API guide: datasets](api-guide-datasets.html) — filtering, mapping,
  grouping and joins in Scala and Java.
