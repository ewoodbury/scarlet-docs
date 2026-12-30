# `com.ewoodbury.scarlet.javaapi`

The Java-facing API. See the [Java page](java.html) for setup and a complete program, and the [API Reference](api-dataset.html) for the Scala equivalents.

## `Table`

```java
Table.builder()                       // starts an empty builder
Table.from(TableSource source)        // lazy table over a source
Table.fromRecords(Class<R> recordClass, Iterable<R> rows)
```

`Table` is immutable once built. The builder copies the arrays it is given.

```java
int columnCount()
String[] columnNames()
```

### `Table.Builder`

One method per column kind, each returning the builder. Every `nullable*` method takes a `present` mask of the same length; `false` is a null cell.

```java
Builder int32(String name, int[] values)
Builder nullableInt32(String name, int[] values, boolean[] present)
Builder int64(String name, long[] values)
Builder nullableInt64(String name, long[] values, boolean[] present)
Builder float32(String name, float[] values)
Builder nullableFloat32(String name, float[] values, boolean[] present)
Builder float64(String name, double[] values)
Builder nullableFloat64(String name, double[] values, boolean[] present)
Builder bool(String name, boolean[] values)
Builder nullableBool(String name, boolean[] values, boolean[] present)
Builder utf8(String name, String[] values)
Builder nullableUtf8(String name, String[] values, boolean[] present)
Builder decimal(String name, int precision, int scale, long[] values)
Builder nullableDecimal(String name, int precision, int scale, long[] values, boolean[] present)
Builder decimal(String name, int precision, int scale, BigDecimal[] values)
Builder nullableDecimal(String name, int precision, int scale, BigDecimal[] values, boolean[] present)
Builder date(String name, int[] values)
Builder nullableDate(String name, int[] values, boolean[] present)
Builder date(String name, LocalDate[] values)
Builder nullableDate(String name, LocalDate[] values, boolean[] present)
Builder timestamp(String name, long[] values)
Builder nullableTimestamp(String name, long[] values, boolean[] present)
Builder timestamp(String name, Instant[] values)
Builder nullableTimestamp(String name, Instant[] values, boolean[] present)
Builder time(String name, long[] values)
Builder nullableTime(String name, long[] values, boolean[] present)
Builder time(String name, LocalTime[] values)
Builder nullableTime(String name, LocalTime[] values, boolean[] present)
Builder binary(String name, byte[][] values)
Builder nullableBinary(String name, byte[][] values, boolean[] present)
Builder uuid(String name, UUID[] values)
Builder nullableUuid(String name, UUID[] values, boolean[] present)
Builder uuid(String name, long[] msbs, long[] lsbs)
Builder nullableUuid(String name, long[] msbs, long[] lsbs, boolean[] present)
Table build()
```

Column names must be unique. `build()` runs nothing; the table is a plan until an action executes it.

## `Columns`

A schema: named columns with kinds, built with `Columns.builder()`.

```java
Columns.Builder int32(String name)
Columns.Builder int64(String name)
Columns.Builder float32(String name)
Columns.Builder float64(String name)
Columns.Builder bool(String name)
Columns.Builder utf8(String name)
Columns.Builder decimal(String name, int precision, int scale)
Columns.Builder date(String name)
Columns.Builder timestamp(String name)
Columns.Builder time(String name)
Columns.Builder binary(String name)
Columns.Builder uuid(String name)
Columns build()
int size()
String[] names()
```

## `Row`

```java
int columnCount()
Object[] values()        // boxed values; decimal is Long (unscaled), null is Java null
boolean isNull(int ordinal)
BigDecimal decimal(int ordinal)
LocalDate localDate(int ordinal)
LocalDateTime localDateTime(int ordinal)
Instant instant(int ordinal)
LocalTime localTime(int ordinal)
UUID uuid(int ordinal)
byte[] bytes(int ordinal)
```

Typed accessors return `null` for a null cell and refuse a cell of another kind.

## `ScarletEngine` {#engine}

```java
long count(Table table)
long count(Table table, QueryOptions options)
Row[] collect(Table table)
Row[] collect(Table table, QueryOptions options)
Cursor openCursor(Table table)
Cursor openCursor(Table table, QueryOptions options)
Measured<Row[]> collectMeasured(Table table)
Measured<Long> countMeasured(Table table)
String explain(Table table)
boolean isClosed()
void close()
```

The constructor is private. Create one with `ScarletEngine.create()` or `ScarletEngine.create(ExecutorService executor)`; a borrowed executor keeps running when the engine closes. `close` is idempotent; an action after `close` fails with `IllegalStateException`.

## `Cursor`, `Batch`, `ColumnView`

`Cursor` behaves like an iterator over `Batch` values (`hasNext`/`next`) and is `AutoCloseable`; it does not implement `java.util.Iterator`. Close it when done.

```java
boolean hasNext()
Batch next()
```

```java
int rowCount()
int columnCount()
String[] columnNames()
ColumnView column(int ordinal)
ColumnView column(String name)
Row row(int index)
```

`ColumnView` exposes one column of a batch: `name()`, `kind()`, `present()`, and typed value arrays — `intValues()`, `longValues()`, `doubleValues()`, `floatValues()`, `boolValues()`, `stringValues()`, `dateDays()`, `timestampMicros()`, `timeMicros()`, `decimalUnscaled()`, `binaryValues()`, `uuidMsbs()`, `uuidLsbs()`.

## `QueryOptions`

```java
QueryOptions.Builder builder()
QueryOptions build()
```

Builder methods, each returning the builder: `memoryLimitBytes(long)`, `maxInputRows(long)`, `maxResultRows(long)`, `timeout(Duration)`, `cancellation(Cancellation)`. All default to unset. See [Performance](performance.html#options).

## `Cancellation`

```java
Cancellation create()
void cancel()
boolean isCancelled()
```

## `TableSource`

```java
abstract class TableSource {
  abstract Columns columns();
  Long estimatedRows();                    // default null
  abstract Iterator<Object[]> read(String[] projection, Long limit);
}
```

Subclass it, name the columns with `columns()`, and return boxed rows from `read()`. Register the subclass with `Table.from(source)`. A scan runs when an action runs; `projection` is null when every column is read, `limit` is null when there is no hint.

## `Measured` and `ExecutionMetrics`

```java
T result()
ExecutionMetrics metrics()

long wallNanos()
Long outputRows()
long peakAccountedBytes()
long spillFileCount()
long spillByteCount()
long publishedBatches()
boolean columnarPath()
String queryId()
long inputRows()
int fallbackCount()
```

## `MetricsListener`

```java
abstract class MetricsListener {
  void onQueryStart(String queryId);
  void onQueryEnd(String queryId, ExecutionMetrics metrics);
  void onSpill(String queryId, long bytes);
  void onFallback(String queryId, String reason);
}
```

Extend `MetricsListener` and override the events you need. Register with `MetricsListeners.register(listener)` and remove with `MetricsListeners.unregister(listener)`. All callbacks have empty defaults.
