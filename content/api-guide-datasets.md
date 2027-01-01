# DataFrames and datasets: the API guide

A `Dataset[A]` is a lazy, immutable collection. Transformations build a plan
and run nothing; actions run the plan. A `Table` is a `Dataset[Row]`: rows of
typed cells. In Scala, datasets hold plain values; in Java, a `Table` is built
with a builder and read through an engine. See
[Datasets and tables](datasets.html), [Transformations](transformations.html),
[Joins](joins.html), [`api-dataset`](api-dataset.html), and
[`javaapi`](api-java.html) for the concepts and signatures, and the generated
[Scaladoc](api/scarlet-api/com/ewoodbury/scarlet/api/Dataset.html) and
[Javadoc](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Table.html) for
complete listings.

## Filtering and mapping

`filter` keeps the elements for which the predicate is true, and `map`
transforms each element. `flatMap` maps each element to an iterable and
concatenates the results. The order of an unsorted dataset is unspecified, so
sort before collecting when order matters.

```scala source=examples/ApiGuide1503FilterMap.scala
import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503FilterMap:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5))

    // filter keeps the elements that pass, map transforms each one.
    val doubled = amounts.filter(_ >= 10).map(_ * 2).sortBy(identity)
    doubled.collect().foreach(amount => println(amount))
```

Output:

```text
30
40
80
160
```

The Java API has no `filter` or `map`: it builds tables and runs actions on
them, so use SQL or the Scala API for transformations. See below.

## Grouping with reduceByKey

`reduceByKey(op)` folds the values of each key. The operation must be
associative and commutative, because Scarlet may combine values before and
after the shuffle. A null key is dropped and is not reduced.

```scala source=examples/ApiGuide1503Reduce.scala
import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503Reduce:
  def main(args: Array[String]): Unit =
    val orders = Dataset.from(
      Seq("ada" -> 40, "ada" -> 15, "grace" -> 20, "grace" -> 80),
    )

    // reduceByKey folds the values of each key with an associative, commutative op.
    val totals = orders.reduceByKey(_ + _).sortBy(_._1)
    totals.collect().foreach { case (customer, total) => println(s"$customer: $total") }
```

Output:

```text
ada: 55
grace: 100
```

Grouping by key into a collection of values is not part of the Scala API:
`reduceByKey` gives per-key results, and SQL gives grouped aggregation. See
[SQL](sql.html).

## Set operations

`distinct()` keeps one copy of each element. `union`, `intersect`, and
`except` combine two datasets of the same type; `all = true` keeps
multiplicities. A null cell compares equal in `intersect` and `except`.

```scala source=examples/ApiGuide1503Sets.scala
import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503Sets:
  def main(args: Array[String]): Unit =
    val first = Dataset.ofInts(Array(1, 2, 2, 3))
    val second = Dataset.ofInts(Array(2, 4))

    println(s"distinct: ${first.distinct().collect().toSeq.sorted.mkString(", ")}")
    println(s"union: ${first.union(second).collect().toSeq.sorted.mkString(", ")}")
    println(s"intersect: ${first.intersect(second).collect().toSeq.sorted.mkString(", ")}")
    println(s"except: ${first.except(second).collect().toSeq.sorted.mkString(", ")}")
```

Output:

```text
distinct: 1, 2, 3
union: 1, 2, 2, 2, 3, 4
intersect: 2
except: 1, 3
```

## Joins

Joins work on key-value datasets: `join`, `leftOuterJoin`, `rightOuterJoin`,
and `fullOuterJoin`. Matching keys emit the cartesian product, and a null key
never matches. Sort before collecting when order matters.

```scala source=examples/ApiGuide1503Join.scala
import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503Join:
  def main(args: Array[String]): Unit =
    val orders = Dataset.ofIntPairs(Array(1, 1, 2, 3), Array(40, 15, 20, 5))
    val names = Dataset.from(Seq(1 -> "ada", 2 -> "grace"))

    // A left outer join keeps every left row; an unmatched one gets None.
    val joined = orders.leftOuterJoin(names).sortBy(_._1)
    joined.collect().foreach { case (customer, (amount, name)) =>
      println(s"$customer: $amount ${name.getOrElse("<none>")}")
    }
```

Output:

```text
1: 40 ada
1: 15 ada
2: 20 grace
3: 5 <none>
```

## Actions

Actions run the plan: `collect`, `count`, `take`, `first`, `reduce`, `sum`,
`explain`, and, on a `Table`, `collectColumns` and `openColumns`. `sum` on an
`Int` dataset returns a `Long`. `first` and `reduce` throw
`NoSuchElementException` on an empty dataset.

```scala source=examples/ApiGuide1503Actions.scala
import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503Actions:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5))

    // Actions run the plan. sum on an Int dataset returns a Long.
    println(s"count: ${amounts.count()}")
    println(s"sum: ${amounts.sum}")
    println(s"first: ${amounts.first()}")
    println(s"first two: ${amounts.take(2).mkString(", ")}")
```

Output:

```text
count: 5
sum: 160
first: 40
first two: 40, 15
```

## Reading results as plain objects

`collect` on a key-value or scalar dataset gives plain values, as in the
examples above. A `Table` gives `Row`s of typed cells; pattern-match the cells
to print plain field values, or use SQL with `QueryResult.as[A]` for a case
class. In Java, `Row.values()` boxes each cell as its plain Java type.

## Tables and engines in Java

Build a table with `Table.builder()`, one method per column kind, then run
actions through a `ScarletEngine`. The engine is closeable; use it with
try-with-resources. `collect` returns an array of `Row`s, and `count` returns
the number of rows.

```java source=examples/ApiGuide1503Table.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class ApiGuide1503Table {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build();

    try (ScarletEngine engine = ScarletEngine.create()) {
      System.out.println("count: " + engine.count(orders));
      for (Row row : engine.collect(orders)) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
```

Output:

```text
count: 3
[1, 40]
[1, 15]
[2, 20]
```

For columnar batches, `openCursor` returns a `Cursor` of `Batch` values.
`Batch.column(name)` gives a `ColumnView` with typed value arrays.

```java source=examples/ApiGuide1503Cursor.java
import com.ewoodbury.scarlet.javaapi.Batch;
import com.ewoodbury.scarlet.javaapi.ColumnView;
import com.ewoodbury.scarlet.javaapi.Cursor;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;

public class ApiGuide1503Cursor {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build();

    try (ScarletEngine engine = ScarletEngine.create();
        Cursor cursor = engine.openCursor(orders)) {
      while (cursor.hasNext()) {
        Batch batch = cursor.next();
        ColumnView customer = batch.column("customer");
        ColumnView amount = batch.column("amount");
        for (int i = 0; i < batch.rowCount(); i++) {
          System.out.println(customer.intValues()[i] + " " + amount.longValues()[i]);
        }
      }
    }
  }
}
```

Output:

```text
1 40
1 15
2 20
```

## What is not supported

- No group-by-into-collection in the Scala API: use `reduceByKey` or SQL.
- No transformations in the Java API: build tables, then run actions, or use
  SQL. See [Java](java.html) and
  [Java and Parquet](java-service-parquet.html).
- No `select` or `project` on a `Table`: tables are built from `Column`
  factories and read as `Row`s of cells.
- No nested struct, list, or map columns in the Scala or Java dataset
  builders; nested data comes from Parquet. See [Types and nulls](types.html).
