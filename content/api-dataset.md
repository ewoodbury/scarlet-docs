# `com.ewoodbury.scarlet.api`

The core Scala API. See [Datasets and tables](datasets.html) for concepts and examples.

## `Dataset[A]`

A lazy, immutable collection. Transformations build a plan; actions run it. The constructor is private; build datasets with the companion.

### Transformations

```scala
def map[B](f: A => B): Dataset[B]
def filter(p: A => Boolean): Dataset[A]
def flatMap[B](f: A => IterableOnce[B]): Dataset[B]
def distinct(): Dataset[A]
def union(other: Dataset[A]): Dataset[A]
def intersect(other: Dataset[A], all: Boolean = false): Dataset[A]
def except(other: Dataset[A], all: Boolean = false): Dataset[A]
def sortBy[B](keyFunc: A => B)(using ordering: Ordering[B]): Dataset[A]
def reduceByKey[K, V](using ev: A =:= (K, V))(op: (V, V) => V): Dataset[(K, V)]
```

`reduceByKey` requires `op` to be associative and commutative; a null key is dropped. `intersect` and `except` treat a null cell as equal. See [Transformations](transformations.html) and [Joins](joins.html).

### Joins

```scala
def join[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (V, W))]
def leftOuterJoin[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (V, Option[W]))]
def rightOuterJoin[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (Option[V], W))]
def fullOuterJoin[K, V, W](other: Dataset[(K, W)])(using ev: A =:= (K, V)): Dataset[(K, (Option[V], Option[W]))]
```

A null key never matches. See [Joins](joins.html#null-keys).

### Actions

```scala
def collect(): Iterable[A]
def collect(options: QueryOptions): Iterable[A]
def count(): Long
def count(options: QueryOptions): Long
def take(n: Int): List[A]
def take(n: Int, options: QueryOptions): List[A]
def first(): A
def reduce(op: (A, A) => A): A
def sum: (A match { case Int => Long; case Long => Long; case Double => Double; case Float => Float })
def explain(): String
def collectMeasured(): Measured[Iterable[A]]
def countMeasured(): Measured[Long]
def collectColumns()(using ev: A =:= Row): Vector[ColumnarBatch]
def collectColumns(options: QueryOptions)(using ev: A =:= Row): Vector[ColumnarBatch]
def openColumns()(using ev: A =:= Row): ColumnarCursor
def openColumns(options: QueryOptions)(using ev: A =:= Row): ColumnarCursor
```

`first` and `reduce` throw `NoSuchElementException` on an empty dataset. `sum` applies to `Int`, `Long`, `Double`, and `Float` datasets; an `Int` sum returns `Long`. `explain` runs nothing. See [Datasets and tables](datasets.html#actions) and [Performance](performance.html).

### `Dataset` companion

```scala
def from[A](data: Iterable[A]): Dataset[A]
def ofInts(values: Array[Int]): Dataset[Int]
def ofLongs(values: Array[Long]): Dataset[Long]
def ofBools(values: Array[Boolean]): Dataset[Boolean]
def ofStrings(values: Array[String]): Dataset[String]
def ofDoubles(values: Array[Double]): Dataset[Double]
def ofFloats(values: Array[Float]): Dataset[Float]
def ofIntPairs(keys: Array[Int], values: Array[Int]): Dataset[(Int, Int)]
def ofLongPairs(keys: Array[Long], values: Array[Long]): Dataset[(Long, Long)]
def fromRecords[A <: Product](values: Iterable[A])(using Mirror.ProductOf[A]): Dataset[Row]
def fromColumns(columns: Vector[Column]): Dataset[Row]
def fromSource(source: TableSource): Dataset[Row]
```

Each `of*` source is one partition and copies the caller's arrays. `fromRecords` refuses a null collection, a null element, or an unmapped field type, naming the field. See [Datasets and tables](datasets.html#build).

## `Table`

```scala
type Table = Dataset[Row]
```

A table is a dataset of rows. SQL and the readers speak this type.

## `Column`

One named, typed column. The constructor is private; build columns with the companion. Every factory copies the caller's arrays.

```scala
def name: String
```

### `Column` companion

```scala
def int32(name: String, values: Array[Int]): Column
def nullableInt32(name: String, values: Array[Int], present: Array[Boolean]): Column
def int64(name: String, values: Array[Long]): Column
def nullableInt64(name: String, values: Array[Long], present: Array[Boolean]): Column
def float32(name: String, values: Array[Float]): Column
def nullableFloat32(name: String, values: Array[Float], present: Array[Boolean]): Column
def float64(name: String, values: Array[Double]): Column
def nullableFloat64(name: String, values: Array[Double], present: Array[Boolean]): Column
def bool(name: String, values: Array[Boolean]): Column
def nullableBool(name: String, values: Array[Boolean], present: Array[Boolean]): Column
def utf8(name: String, values: Array[String]): Column
def nullableUtf8(name: String, values: Array[String], present: Array[Boolean]): Column
def decimal(name: String, precision: Int, scale: Int, values: Array[Long]): Column
def nullableDecimal(name: String, precision: Int, scale: Int, values: Array[Long], present: Array[Boolean]): Column
def date(name: String, values: Array[Int]): Column
def nullableDate(name: String, values: Array[Int], present: Array[Boolean]): Column
def timestamp(name: String, values: Array[Long]): Column
def nullableTimestamp(name: String, values: Array[Long], present: Array[Boolean]): Column
def time(name: String, values: Array[Long]): Column
def nullableTime(name: String, values: Array[Long], present: Array[Boolean]): Column
def binary(name: String, values: Array[BinaryBytes]): Column
def nullableBinary(name: String, values: Array[BinaryBytes], present: Array[Boolean]): Column
def uuid(name: String, msbs: Array[Long], lsbs: Array[Long]): Column
def nullableUuid(name: String, msbs: Array[Long], lsbs: Array[Long], present: Array[Boolean]): Column
def batch(columns: Vector[Column]): ColumnarBatch
```

The `nullable*` factories take a `present` mask of the same length; `false` is a null cell. See [Types and nulls](types.html).

## `ScarletEngine`

An isolated, closeable engine. The constructor is private and there is no public Scala factory; create one through the Java entry point `com.ewoodbury.scarlet.javaapi.ScarletEngine.create()`. Actions run under the engine's own configuration and runtime.

```scala
def isClosed: Boolean
def collect[A](collection: Dataset[A]): Iterable[A]
def collect[A](collection: Dataset[A], options: QueryOptions): Iterable[A]
def count[A](collection: Dataset[A]): Long
def count[A](collection: Dataset[A], options: QueryOptions): Long
def explain[A](collection: Dataset[A]): String
def collectMeasured[A](collection: Dataset[A]): Measured[Iterable[A]]
def countMeasured[A](collection: Dataset[A]): Measured[Long]
def collectColumns[A](collection: Dataset[A])(using ev: A =:= Row): Vector[ColumnarBatch]
def collectColumns[A](collection: Dataset[A], options: QueryOptions)(using ev: A =:= Row): Vector[ColumnarBatch]
def openColumns[A](collection: Dataset[A])(using ev: A =:= Row): ColumnarCursor
def openColumns[A](collection: Dataset[A], options: QueryOptions)(using ev: A =:= Row): ColumnarCursor
def scoped[A](body: => A): A
def close(): Unit
```

`close` is idempotent. An action after `close` fails with `IllegalStateException`. See the [Guide](guide.html#engines).
