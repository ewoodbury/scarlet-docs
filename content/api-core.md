# API: `com.ewoodbury.scarlet.core`

Types the other packages build on. See [Types and nulls](types.html) for the data model.

## `Row`, `ColumnField`, `ColumnKind`, `Cell`

```scala
final case class ColumnField(name: String, kind: ColumnKind)
final case class Row(fields: Vector[ColumnField], cells: Vector[Cell])

enum ColumnKind:
  case Int32, Int64, Float64, Bool, Utf8, Float32, Date, Timestamp, Time, Binary, Uuid
  case Decimal(precision: Int, scale: Int)

enum Cell:
  case Int32(value: Int)
  case Int64(value: Long)
  case Float64(value: Double)
  case Bool(value: Boolean)
  case Utf8(value: String)
  case Float32(value: Float)
  case Date(days: Int)
  case Timestamp(micros: Long)
  case Time(micros: Long)
  case Binary(value: BinaryBytes)
  case Uuid(msb: Long, lsb: Long)
  case Decimal(precision: Int, scale: Int, value: Long)
  case Null
```

`ColumnField` requires a non-empty name and a valid decimal precision (1–18) and scale (0–precision).

## `QueryOptions`

Per-query bounds for one action. The constructor is private; build with the companion. All fields default to `None` (no limit, no timeout, no cancellation).

```scala
def apply(
    memoryLimitBytes: Option[Long] = None,
    timeout: Option[FiniteDuration] = None,
    cancellation: Option[CancellationToken] = None,
    maxInputRows: Option[Long] = None,
    maxResultRows: Option[Long] = None,
): QueryOptions
val default: QueryOptions
def using[A](options: QueryOptions)(body: => A): A
def current: QueryOptions
def copy(
    memoryLimitBytes: Option[Long] = this.memoryLimitBytes,
    timeout: Option[FiniteDuration] = this.timeout,
    cancellation: Option[CancellationToken] = this.cancellation,
    maxInputRows: Option[Long] = this.maxInputRows,
    maxResultRows: Option[Long] = this.maxResultRows,
): QueryOptions
```

`memoryLimitBytes`, `maxInputRows`, and `maxResultRows` must be positive when set; `timeout` must be positive. See [Performance](performance.html#options).

## `CancellationToken`

```scala
def cancel(): Unit
def isCancelled: Boolean
def throwIfCancelled(): Unit
def firedCause: Option[Throwable]
```

## `TableSource`

A lazy scan of rows. Implementations include the Parquet and JDBC sources.

```scala
trait TableSource:
  def schema: Vector[ColumnField]
  def estimatedRows: Option[Long] = None
  def scan(projection: Option[Seq[String]], limit: Option[Long]): ColumnarCursor
  def scan(projection: Option[Seq[String]], limit: Option[Long], predicate: Option[TablePredicate]): ColumnarCursor
```

The three-argument `scan` defaults to ignoring the predicate hint. A source that overrides it may skip rows the predicate proves cannot match, but must keep every matching row.

```scala
enum TableCompareOp:
  case Gt, Ge, Lt, Le, Eq, Ne, Like, Unlike

enum TablePredicate:
  case Compare(column: String, op: TableCompareOp, value: Cell)
  case IsNull(column: String)
  case IsNotNull(column: String)
  case And(left: TablePredicate, right: TablePredicate)
  case Or(left: TablePredicate, right: TablePredicate)
  case Not(input: TablePredicate)
```

## `ColumnarBatch` and `ColumnarCursor`

```scala
final class ColumnarBatch:
  val fields: Vector[ColumnField]
  def rowCount: Int
  def columnCount: Int
  def ints(ordinal: Int): Array[Int]
  def longs(ordinal: Int): Array[Long]
  def doubles(ordinal: Int): Array[Double]
  def floats(ordinal: Int): Array[Float]
  def bools(ordinal: Int): Array[Boolean]
  def strings(ordinal: Int): Array[String]
  def dates(ordinal: Int): Array[Int]
  def timestamps(ordinal: Int): Array[Long]
  def times(ordinal: Int): Array[Long]
  def binaries(ordinal: Int): Array[BinaryBytes]
  def uuidMsbs(ordinal: Int): Array[Long]
  def uuidLsbs(ordinal: Int): Array[Long]
  def presence(ordinal: Int): Array[Boolean]

def ofInt32(name: String, values: Array[Int]): ColumnarBatch

trait ColumnarCursor extends Iterator[ColumnarBatch] with AutoCloseable
def of(batches: Vector[ColumnarBatch]): ColumnarCursor
```

Accessors return copies and throw `IllegalArgumentException` when the ordinal is out of range or the column has another kind. `longs` also reads decimal columns, as unscaled values.

## `Measured` and `ExecutionMetrics`

```scala
final case class Measured[+A](result: A, metrics: ExecutionMetrics)

final case class ExecutionMetrics(
    wallTime: FiniteDuration,
    outputRows: Option[Long],
    peakAccountedBytes: Long,
    spillFileCount: Long,
    spillByteCount: Long,
    publishedBatches: Long,
    columnarPath: Boolean,
    queryId: String = "",
    inputRows: Long = -1L,
    fallbackCount: Int = 0,
)
```

## `BinaryBytes`

```scala
def length: Int
def toArray: Array[Byte]
val empty: BinaryBytes
def apply(bytes: Array[Byte]): BinaryBytes
```

Immutable byte run; `toArray` returns a copy.

## Errors

```scala
trait ScarletException extends NonRetryable
trait ScarletUserException extends ScarletException
trait ScarletUnsupportedException extends ScarletException
trait ScarletResourceException extends ScarletException
trait ScarletCancelledException extends ScarletException

final class ScarletUserFailure(message: String)
final class ScarletUnsupportedFailure(message: String)
final class ScarletCancellationException(message: String)
final class MemoryLimitExceededException(val limitBytes: Long, val observedBytes: Long)
final class RowLimitExceededException(val limitRows: Long, val observedRows: Long, input: Boolean)
```

`MemoryLimitExceededException` and `RowLimitExceededException` are thrown when the matching `QueryOptions` bound is exceeded. User-facing failures name the construct or column that was refused.

## `QueryMetricsListener`

```scala
trait QueryMetricsListener:
  def onQueryStart(queryId: String): Unit
  def onQueryEnd(queryId: String, metrics: ExecutionMetrics): Unit
  def onSpill(queryId: String, bytes: Long): Unit
  def onFallback(queryId: String, reason: String): Unit

def register(listener: QueryMetricsListener): Unit
def unregister(listener: QueryMetricsListener): Unit
```

Register listeners with `QueryMetricsListeners`. All four callbacks have empty default implementations.
