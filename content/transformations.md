# Transformations

Transformations return a new `Dataset` and run nothing. The plan runs at the next action.

## Map and filter {#map-filter}

`map` transforms each element; `filter` keeps the elements for which the predicate is true; `flatMap` maps each element to an iterable and concatenates the results. Expressions are ordinary Scala functions.

```scala
val orders = Dataset.from(Seq("ada" -> 40, "ada" -> 15, "grace" -> 20))
val kept = orders.filter { case (_, amount) => amount >= 10 }
val doubled = kept.map { case (customer, amount) => customer -> amount * 2 }
```

## Set operations {#sets}

- `distinct()` keeps one copy of each element.
- `union(other)` returns the elements of both datasets.
- `intersect(other, all = false)` keeps left elements that also appear in `other`. With `all`, the smaller multiplicity of each value is kept.
- `except(other, all = false)` keeps left elements that do not appear in `other`. With `all`, multiplicities are subtracted.

A null cell compares equal in `intersect` and `except`.

## Sorting {#sorting}

`sortBy(keyFunc)` sorts by the key function. The order of an unsorted dataset is unspecified; sort before collecting when order matters.

## Aggregation {#aggregation}

`reduceByKey(op)` reduces the values of each key. `op` must be associative and commutative: Scarlet may combine values before and after the shuffle. A null key is dropped and is not reduced.

`sum`, `count`, and `reduce` are actions; see [Datasets and tables](datasets.html#actions). Grouping by key into a collection of values is not part of the Scala API; use `reduceByKey` for per-key results, or SQL for grouped aggregation.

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

Output:

```scala
ada: 55
grace: 100
```

## Sums and counts {#sums}

```scala source=examples/Aggregate.scala
import com.ewoodbury.scarlet.api.Dataset

object Aggregate:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5))
    val kept = amounts.filter(_ >= 10)

    println(s"count: ${kept.count()}")
    println(s"sum: ${kept.sum}")
    println(s"first three: ${kept.take(3).mkString(", ")}")
```

Output:

```scala
count: 4
sum: 155
first three: 40, 15, 20
```
