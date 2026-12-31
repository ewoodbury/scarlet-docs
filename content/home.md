# Scarlet

Scarlet is a single-node, accelerated, columnar query engine. Proudly runs 100% on the JVM.

## Key features

- Vectorized columnar engine, with SQL or type-safe datasets; `explain()` shows the plan.
- 100% Scala 3, pure JVM, in-process, no native extensions or JNI.
- Parquet, CSV, NDJSON, and JDBC I/O, with query limits and cancellation.

## Built for the JVM

- Call Java and Scala methods from SQL and datasets, with no JNI.
- About 250 ms first-query cost for a tiny query, under 1 ms once warm; the first large query in a new JVM takes 1.5 to 2.5 s on a laptop.
- About 13 MB of jars, no native libraries, two third-party dependencies with Parquet: JSqlParser and aircompressor.
- Use Scarlet from Java or Kotlin: build tables, run SQL, read rows.
- Closeable engines, caller-owned executors, JDK logging, JFR events, and per-run metrics.

## Example {#example}

The typed Scala API:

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

Output: `ada: 55`, `grace: 100`. See the [User Guide](docs/guide.html).

Continuing in the same program, the same data in SQL:

```scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

val orders = Dataset.fromColumns(
  Vector(
    Column.int32("customer", Array(1, 1, 2, 2, 3)),
    Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
  ),
)

Sql.run(
  "select customer, sum(amount) as total from orders group by customer order by customer",
  Map("orders" -> orders),
) match
  case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
  case QueryResult.Value(total, _) => println(total)
```

Output: `Int32(1) Int64(55)`, `Int32(2) Int64(100)`, `Int32(3) Int64(5)`. See [SQL](docs/sql.html).

Nothing runs until an action (`collect`, `count`, `take`, …) executes the plan.

## Benchmarks {#benchmarks}

Cluster numbers from 2026-12-30, current main `0ae269f47`, cluster run
`a-dec-main`, exit 0, two passes. Ratios are Scarlet time divided by DuckDB
time, so lower is better for Scarlet. These are warm results; a fresh process
is much slower, so do not read them as cold-start performance.

| Workload | Scarlet time relative to DuckDB |
| --- | ---: |
| TPC-H SF1 | 1.05–1.06× |
| ClickBench, 1 million rows | 0.94–0.99× |

The full board, including the individual queries where Scarlet is slower, is
on the [Benchmarks](docs/benchmarks.html) page.

## Java {#java}

Scarlet can be used from Java on JDK 17 or later. Build a typed `Table` with `Table.builder`, then run SQL with `Sql.run` — the same plans, through static JVM entry points. See [Java](docs/java.html) for a complete program.

## Development {#development}

Requires JDK 17 or newer, Scala 3.9.0 (3.10.1 is also checked), and sbt 1.10.11:

```sh
git clone https://github.com/ewoodbury/scarlet.git
cd scarlet
sbt compile
sbt test
```

Development principles:

- Type safety and purity: typed datasets down to the kernel layer, expressions as ordinary Scala functions.
- Scala 3 throughout: enums, opaque types, significant indentation.
- Lazy by default: transformations build plans, actions run them.
- Performance is consistently measured: `PerfCheck` compares columnar and row paths in CI.
- Single node by design: no distributed scheduler or cost-based optimizer.
