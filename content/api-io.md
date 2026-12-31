# `com.ewoodbury.scarlet.io` and `com.ewoodbury.scarlet.parquet`

Readers and writers. See the [I/O and Parquet guide](io.html) for examples.

Method signatures are generated from Scaladoc; use the links below instead of
hand-copied listings. The prose on this page is the hand-written part.

## `CsvReader`

[Generated Scaladoc: `CsvReader`](api/scarlet-io/com/ewoodbury/scarlet/io/CsvReader$.html)

Stream reads close `in`. `source` is lazy: the file opens on each scan. `batches` yields one batch per chunk and closes itself at the end of the stream.

## `CsvWriter`

[Generated Scaladoc: `CsvWriter`](api/scarlet-io/com/ewoodbury/scarlet/io/CsvWriter$.html)

The stream form leaves `out` open; the caller owns it. An empty collection writes nothing, header included.

## `NdjsonReader`

[Generated Scaladoc: `NdjsonReader`](api/scarlet-io/com/ewoodbury/scarlet/io/NdjsonReader$.html)

One JSON object per line. Unknown keys are ignored; blank lines are skipped.

## `NdjsonWriter`

[Generated Scaladoc: `NdjsonWriter`](api/scarlet-io/com/ewoodbury/scarlet/io/NdjsonWriter$.html)

## `Jdbc`

[Generated Scaladoc: `Jdbc`](api/scarlet-io/com/ewoodbury/scarlet/io/Jdbc$.html)

A lazy source over a JDBC `ResultSet`. It takes ownership of the result set and maps SQL types to column kinds; see the [I/O guide](io.html#jdbc). Unmapped types are refused, naming the column and SQL type.

## `ParquetReader`

[Generated Scaladoc: `ParquetReader`](api/scarlet-parquet/com/ewoodbury/scarlet/parquet/ParquetReader$.html)

The schema is matched positionally: column count, names, and kinds must agree. `source` is lazy, one row group at a time. `batches` yields one batch per row group, in file order.

## `ParquetWriter`

[Generated Scaladoc: `ParquetWriter`](api/scarlet-parquet/com/ewoodbury/scarlet/parquet/ParquetWriter$.html)

The schema comes from the first row; an empty collection is refused, as are rows that disagree on schema and `Time` columns. `rowGroupRows` must be positive.

## `ParquetCompression`

[Generated Scaladoc: `ParquetCompression`](api/scarlet-parquet/com/ewoodbury/scarlet/parquet/ParquetCompression.html)

## `RowGroupFilter`

[Generated Scaladoc: `RowGroupFilter`](api/scarlet-parquet/com/ewoodbury/scarlet/parquet/RowGroupFilter.html)

A group is read only when the filter says it may contain matching rows, judged from row-group statistics. Skipping never changes the result. `between` requires `low <= high`.
