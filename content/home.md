# Scarlet

Scarlet is a single-node data processing engine written in Scala 3. It has lazy, immutable collections, shuffle-based wide operations, vectorized column kernels, and SQL over the same plans.

## Example {#example}

```scala source=examples/Totals.scala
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

The SQL frontend builds the same plans from wide collections:

```scala source=examples/SqlTotals.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.Row
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlTotals:
  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    val tables = Map("orders" -> orders)

    Sql.run(
      "select customer, sum(amount) as total from orders group by customer order by customer",
      tables,
    ) match
      case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
      case QueryResult.Value(total, _) => println(total)

    Sql.run("select count(*) from orders", tables) match
      case QueryResult.Value(total, _) => println(s"count: $total")
      case QueryResult.Rows(_) => println("unexpected rows")
```

Java 17+ uses the same wide and SQL APIs through static JVM entry points. Artifact: `com.ewoodbury:scarlet_3:0.1.0-SNAPSHOT` (build from source for now):

```java source=examples/Totals.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import java.util.Arrays;
import java.util.Map;

public class Totals {
  public static void main(String[] args) {
    Table orders = Table.builder()
        .int32("customer", new int[] {1, 1, 2, 2, 3})
        .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
        .build();

    QueryResult result = Sql.run(
        "select customer, sum(amount) as total from orders group by customer order by customer",
        Map.of("orders", orders)
    );

    if (result.isScalar()) {
      System.out.println(result.scalarValue());
    } else {
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
```

Complete class, Maven and Gradle setup, and output: [docs/java](docs/java.html).

## Benchmarks {#benchmarks}

| Query | Rows | DuckDB 2.0.0 | Scarlet | Ratio |
| --- | ---: | ---: | ---: | ---: |
| filter + sort | 1e6 | 70.981 ms | 7.122 ms | 9.97× faster |
| filter + sort | 1e7 | 687.435 ms | 70.678 ms | 9.73× faster |
| filter + distinct | 1e7 | 9.731 ms | 62.245 ms | 6.40× slower |
| filter + topn | 1e7 | 9.599 ms | 48.938 ms | 5.10× slower |

DuckDB 2.0.0, 4 threads, commit `22e90dc`, 17 Nov 2026. Full protocol: [docs/CROSS-ENGINE.md](https://github.com/ewoodbury/scarlet/blob/main/docs/CROSS-ENGINE.md).

## How it runs {#how}

- Transformations build a lazy plan. Nothing runs until an action executes it.
- Narrow filter and map chains fuse into vectorized kernels over 8,192-row batches. Wide operations exchange by key.
- Plans the columnar path does not accept run on the row path. `explain()` reports the chosen path and any refusal.

## Getting it {#get}

There is no Maven Central release yet. Build from source with `sbt publishLocal`, then add `"com.ewoodbury" %% "scarlet" % "0.1.0-SNAPSHOT"` to your build. Spill to disk is opt-in and off by default.
