# `com.ewoodbury.scarlet.core`

Types the other packages build on. See [Types and nulls](types.html) for the data model.

Method signatures are generated from Scaladoc; use the links below instead of
hand-copied listings. The prose on this page is the hand-written part.

## `Row`, `ColumnField`, `ColumnKind`, `Cell`

[Generated Scaladoc: `Row`](api/scarlet-core/com/ewoodbury/scarlet/core/Row.html)
— [`ColumnField`](api/scarlet-core/com/ewoodbury/scarlet/core/ColumnField.html)
— [`ColumnKind`](api/scarlet-core/com/ewoodbury/scarlet/core/ColumnKind.html)
— [`Cell`](api/scarlet-core/com/ewoodbury/scarlet/core/Cell.html)

`ColumnField` requires a non-empty name and a valid decimal precision (1–18) and scale (0–precision).

## `QueryOptions`

Per-query bounds for one action. The constructor is private; build with the companion. All fields default to `None` (no limit, no timeout, no cancellation).

[Generated Scaladoc: `QueryOptions`](api/scarlet-core/com/ewoodbury/scarlet/core/QueryOptions.html)

`memoryLimitBytes`, `maxInputRows`, and `maxResultRows` must be positive when set; `timeout` must be positive. See [Performance](performance.html#options).

## `CancellationToken`

[Generated Scaladoc: `CancellationToken`](api/scarlet-core/com/ewoodbury/scarlet/core/CancellationToken.html)

## `TableSource`

A lazy scan of rows. Implementations include the Parquet and JDBC sources.

[Generated Scaladoc: `TableSource`](api/scarlet-core/com/ewoodbury/scarlet/core/TableSource.html)

The three-argument `scan` defaults to ignoring the predicate hint. A source that overrides it may skip rows the predicate proves cannot match, but must keep every matching row.

[Generated Scaladoc: `TablePredicate`](api/scarlet-core/com/ewoodbury/scarlet/core/TablePredicate.html)
— [`TableCompareOp`](api/scarlet-core/com/ewoodbury/scarlet/core/TableCompareOp.html)

## `ColumnarBatch` and `ColumnarCursor`

[Generated Scaladoc: `ColumnarBatch`](api/scarlet-core/com/ewoodbury/scarlet/core/ColumnarBatch.html)
— [`ColumnarCursor`](api/scarlet-core/com/ewoodbury/scarlet/core/ColumnarCursor.html)

Accessors return copies and throw `IllegalArgumentException` when the ordinal is out of range or the column has another kind. `longs` also reads decimal columns, as unscaled values.

## `Measured` and `ExecutionMetrics`

[Generated Scaladoc: `Measured`](api/scarlet-core/com/ewoodbury/scarlet/core/Measured.html)
— [`ExecutionMetrics`](api/scarlet-core/com/ewoodbury/scarlet/core/ExecutionMetrics.html)

## `BinaryBytes`

[Generated Scaladoc: `BinaryBytes`](api/scarlet-core/com/ewoodbury/scarlet/core/BinaryBytes.html)

Immutable byte run; `toArray` returns a copy.

## Errors

[Generated Scaladoc: `ScarletException`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletException.html)
— [`ScarletUserException`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletUserException.html)
— [`ScarletUnsupportedException`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletUnsupportedException.html)
— [`ScarletResourceException`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletResourceException.html)
— [`ScarletCancelledException`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletCancelledException.html)
— [`ScarletUserFailure`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletUserFailure.html)
— [`ScarletUnsupportedFailure`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletUnsupportedFailure.html)
— [`ScarletCancellationException`](api/scarlet-core/com/ewoodbury/scarlet/core/ScarletCancellationException.html)
— [`MemoryLimitExceededException`](api/scarlet-core/com/ewoodbury/scarlet/core/MemoryLimitExceededException.html)
— [`RowLimitExceededException`](api/scarlet-core/com/ewoodbury/scarlet/core/RowLimitExceededException.html)

`MemoryLimitExceededException` and `RowLimitExceededException` are thrown when the matching `QueryOptions` bound is exceeded. User-facing failures name the construct or column that was refused.

## `QueryMetricsListener`

[Generated Scaladoc: `QueryMetricsListener`](api/scarlet-core/com/ewoodbury/scarlet/core/QueryMetricsListener.html)
— [`QueryMetricsListeners`](api/scarlet-core/com/ewoodbury/scarlet/core/QueryMetricsListeners$.html)

Register listeners with `QueryMetricsListeners`. All four callbacks have empty default implementations.
