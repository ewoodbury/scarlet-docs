# Datasets

`Dataset[A]` is a lazy collection of Scala values. It is a Scala API only. In Java, use [SQL](api-sql.html) and [your own functions](api-functions.html).

## Import {#import}

- Scala: `com.ewoodbury.scarlet.api.Dataset`

## Signatures: create {#create}

Methods of `object Dataset`. [Tables and types](api-tables.html#scala) has the ones that make tables.

```scala
def from[A](data: Iterable[A]): Dataset[A]
def ofInts(values: Array[Int]): Dataset[Int]
def ofLongs(values: Array[Long]): Dataset[Long]
def ofDoubles(values: Array[Double]): Dataset[Double]
def ofFloats(values: Array[Float]): Dataset[Float]
def ofBools(values: Array[Boolean]): Dataset[Boolean]
def ofStrings(values: Array[String]): Dataset[String]
def ofIntPairs(keys: Array[Int], values: Array[Int]): Dataset[(Int, Int)]
def ofLongPairs(keys: Array[Long], values: Array[Long]): Dataset[(Long, Long)]
```

## Signatures: transform {#transform}

These return a new dataset and run nothing:

```scala
def map[B](f: A => B): Dataset[B]
def filter(p: A => Boolean): Dataset[A]
def flatMap[B](f: A => IterableOnce[B]): Dataset[B]
def distinct(): Dataset[A]
def union(other: Dataset[A]): Dataset[A]
def intersect(other: Dataset[A], all: Boolean = false): Dataset[A]
def except(other: Dataset[A], all: Boolean = false): Dataset[A]
def sortBy[B](keyFunc: A => B)(using ordering: Ordering[B]): Dataset[A]
```

These need a dataset of pairs, `Dataset[(K, V)]`:

```scala
def reduceByKey[K, V](using ev: A =:= (K, V))(op: (V, V) => V): Dataset[(K, V)]
def join[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (V, W))]
def leftOuterJoin[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (V, Option[W]))]
def rightOuterJoin[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (Option[V], W))]
def fullOuterJoin[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (Option[V], Option[W]))]
```

## Signatures: run {#run}

These run the plan:

```scala
def collect(): Iterable[A]
def collect(options: QueryOptions): Iterable[A]
def count(): Long
def count(options: QueryOptions): Long
def take(n: Int): List[A]
def take(n: Int, options: QueryOptions): List[A]
def first(): A
def reduce(op: (A, A) => A): A
def collectMeasured(): Measured[Iterable[A]]
def countMeasured(): Measured[Long]
```

`sum` adds a dataset of numbers. It gives a `Long` for `Int` and `Long`, a `Double` for `Double`, and a `Float` for `Float`.

For tables, `Dataset[Row]`, in batches of columns:

```scala
def collectColumns()(using ev: A =:= Row): Vector[ColumnarBatch]
def collectColumns(options: QueryOptions)(using ev: A =:= Row): Vector[ColumnarBatch]
def openColumns()(using ev: A =:= Row): ColumnarCursor
def openColumns(options: QueryOptions)(using ev: A =:= Row): ColumnarCursor
```

`explain` runs nothing:

```scala
def explain(): String
```

## Rules {#rules}

- Each action runs the plan again.
- Call the joins and `reduceByKey` without type arguments: `a.join(b)`, `a.reduceByKey(_ + _)`.
- The function of `reduceByKey` and `reduce` must be associative, and for `reduceByKey` also commutative. Scarlet combines parts in any order.
- A null key is dropped by `reduceByKey` and never matches in a join. An outer join keeps its row with `None`.
- If a key appears twice on both sides of a join, the result has all four pairs.
- `union` keeps repeated values. `intersect` and `except` drop them unless `all = true`, and treat nulls as equal.
- Order is not guaranteed without `sortBy`.
- Functions run on several threads at once. They must be thread-safe.
- A `Long` sum wraps around when it overflows. In SQL it fails.
- An action runs on the shared default engine. Use `engine.collect(data)` or `engine.scoped { … }` for [your own](api-engine.html#rules).

## Errors {#errors}

| Cause | Exception |
| --- | --- |
| `first` or `reduce` of an empty dataset | `NoSuchElementException` |
| Your function throws an exception | That exception, or one that has it as its cause |
| A limit in `QueryOptions` | See [Engine and options](api-engine.html#errors) |

## Not supported {#not-supported}

- `groupByKey`. Use `reduceByKey`, or `GROUP BY` in SQL.
- Selecting, adding or renaming columns of a table. Use SQL.
- A Java version.

## Example {#example}

```scala source=examples/Totals.scala
```

```scala source=examples/Joins.scala
```
