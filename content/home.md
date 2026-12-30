# Scarlet

Scarlet is a single-node, accelerated, columnar query engine. Proudly runs 100% on the JVM.

## Key features

- **Fast single-node engine** — vectorized columnar execution, ~3× faster than local Spark 4.0.0 on TPC-H SF1.
- **[SQL](docs/sql.html#supported) and type-safe datasets** — one engine runs both, and `explain()` shows what will run.
- **100% Scala 3, pure JVM** — no native extensions, no JNI, no cluster; runs in-process in your app.
- **Data I/O and controls** — Parquet, CSV, NDJSON, and JDBC readers and writers, lazy plans, and per-query memory, row, timeout, and cancellation limits.

## Built for the JVM

- **Accelerated Scala and Java UDFs** — call your own JVM methods from SQL, or add them as `Dataset`/`Table` function columns, for every supported scalar type. No JNI or serialization; common signatures compile to hidden-class column loops.
- **Fast startup** — Scarlet runs in-process: an existing JVM app skips the JVM start and pays the first-query cost once (about 250 ms, 170 ms with a JDK class archive), around 3 ms per query for the first few hundred, and under 1 ms once warm.
- **Small footprint** — the umbrella pulls about 13 MB of Scarlet jars, with JSqlParser as its only third-party runtime dependency and no native libraries; `scarlet-io` and `scarlet-parquet` are optional add-ons.
- **Java 17 API** — build `Table`s, run SQL, read `Row`s and columnar `Cursor`/`Batch` views, map result rows to records with `QueryResult.as`, and use prepared queries, cancellation, and per-query limits from Java or Kotlin.
- **JVM-friendly runtime** — closeable isolated engines, caller-owned executors, `System.Logger` logging with no logging dependency, zero-dependency JFR events, and per-run metrics via `collectMeasured()` and `countMeasured()`.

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

| Query | Rows | DuckDB 2.0.0 | Scarlet | Ratio |
| --- | ---: | ---: | ---: | ---: |
| filter + sort | 1e6 | 70.981 ms | 7.122 ms | 9.97× faster |
| filter + sort | 1e7 | 687.435 ms | 70.678 ms | 9.73× faster |
| filter + distinct | 1e7 | 9.731 ms | 62.245 ms | 6.40× slower |
| filter + topn | 1e7 | 9.599 ms | 48.938 ms | 5.10× slower |

DuckDB 2.0.0, 4 threads, commit `22e90dc`, 17 Nov 2026. The full twelve-query board, including the queries where Scarlet is slower, is on the [Benchmarks](docs/benchmarks.html) page.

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
