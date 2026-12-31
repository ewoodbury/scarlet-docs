# `com.ewoodbury.scarlet.javaapi`

The Java-facing API. See the [Java page](java.html) for setup and a complete program, and the [API Reference](api-dataset.html) for the Scala equivalents.

Method signatures are generated from Scaladoc; use the links below instead of
hand-copied listings. The prose on this page is the hand-written part.

## `Table`

`Table` is immutable once built. The builder copies the arrays it is given.

[Generated Scaladoc: `Table`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Table.html)
— [companion](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Table$.html)
— [builder](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Table$$Builder.html)

### `Table.Builder`

One method per column kind, each returning the builder. Every `nullable*` method takes a `present` mask of the same length; `false` is a null cell.

Column names must be unique. `build()` runs nothing; the table is a plan until an action executes it.

## `Columns`

A schema: named columns with kinds, built with `Columns.builder()`.

[Generated Scaladoc: `Columns`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Columns.html)
— [builder](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Columns$$Builder.html)

## `Row`

[Generated Scaladoc: `Row`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Row.html)

Typed accessors return `null` for a null cell and refuse a cell of another kind.

## `ScarletEngine` {#engine}

[Generated Scaladoc: `ScarletEngine`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/ScarletEngine.html)

The constructor is private. Create one with `ScarletEngine.create()` or `ScarletEngine.create(ExecutorService executor)`; a borrowed executor keeps running when the engine closes. `close` is idempotent; an action after `close` fails with `IllegalStateException`.

## `Cursor`, `Batch`, `ColumnView`

`Cursor` behaves like an iterator over `Batch` values (`hasNext`/`next`) and is `AutoCloseable`; it does not implement `java.util.Iterator`. Close it when done.

[Generated Scaladoc: `Cursor`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Cursor.html)
— [`Batch`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Batch.html)
— [`ColumnView`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/ColumnView.html)

`ColumnView` exposes one column of a batch: `name()`, `kind()`, `present()`, and typed value arrays — `intValues()`, `longValues()`, `doubleValues()`, `floatValues()`, `boolValues()`, `stringValues()`, `dateDays()`, `timestampMicros()`, `timeMicros()`, `decimalUnscaled()`, `binaryValues()`, `uuidMsbs()`, `uuidLsbs()`.

## `QueryOptions`

[Generated Scaladoc: `QueryOptions`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/QueryOptions.html)
— [builder](api/scarlet-api/com/ewoodbury/scarlet/javaapi/QueryOptions$$Builder.html)

Builder methods, each returning the builder: `memoryLimitBytes(long)`, `maxInputRows(long)`, `maxResultRows(long)`, `timeout(Duration)`, `cancellation(Cancellation)`. All default to unset. See [Performance](performance.html#options).

## `Cancellation`

[Generated Scaladoc: `Cancellation`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Cancellation.html)

## `TableSource`

[Generated Scaladoc: `TableSource`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/TableSource.html)

Subclass it, name the columns with `columns()`, and return boxed rows from `read()`. Register the subclass with `Table.from(source)`. A scan runs when an action runs; `projection` is null when every column is read, `limit` is null when there is no hint.

## `Measured` and `ExecutionMetrics`

[Generated Scaladoc: `Measured`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/Measured.html)
— [`ExecutionMetrics`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/ExecutionMetrics.html)

## `MetricsListener`

[Generated Scaladoc: `MetricsListener`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/MetricsListener.html)
— [`MetricsListeners`](api/scarlet-api/com/ewoodbury/scarlet/javaapi/MetricsListeners$.html)

Extend `MetricsListener` and override the events you need. Register with `MetricsListeners.register(listener)` and remove with `MetricsListeners.unregister(listener)`. All callbacks have empty defaults.
