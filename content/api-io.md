# API: `com.ewoodbury.scarlet.io` and `com.ewoodbury.scarlet.parquet`

Readers and writers. See the [I/O and Parquet guide](io.html) for examples.

## `CsvReader`

```scala
def read(path: Path, schema: Vector[ColumnField], delimiter: Char = ',', hasHeader: Boolean = true, projection: Option[Vector[String]] = None): Dataset[Row]
def read(in: InputStream, schema: Vector[ColumnField]): Dataset[Row]
def read(in: InputStream, schema: Vector[ColumnField], delimiter: Char, hasHeader: Boolean, projection: Option[Vector[String]]): Dataset[Row]
def infer(path: Path, delimiter: Char = ',', sampleRows: Int = 1000): Vector[ColumnField]
def infer(in: InputStream, delimiter: Char, sampleRows: Int): Vector[ColumnField]
def source(path: Path, schema: Vector[ColumnField], chunkRows: Int = 4096, delimiter: Char = ',', hasHeader: Boolean = true): TableSource
def batches(path: Path, schema: Vector[ColumnField], chunkRows: Int = 4096, delimiter: Char = ',', hasHeader: Boolean = true, projection: Option[Vector[String]] = None): Iterator[Vector[Column]] & AutoCloseable
def batches(in: InputStream, schema: Vector[ColumnField], chunkRows: Int, delimiter: Char, hasHeader: Boolean, projection: Option[Vector[String]]): Iterator[Vector[Column]] & AutoCloseable
```

Stream reads close `in`. `source` is lazy: the file opens on each scan. `batches` yields one batch per chunk and closes itself at the end of the stream.

## `CsvWriter`

```scala
def write(collection: Dataset[Row], path: Path, delimiter: Char = ',', includeHeader: Boolean = true): Unit
def write(collection: Dataset[Row], out: OutputStream, delimiter: Char, includeHeader: Boolean): Unit
```

The stream form leaves `out` open; the caller owns it. An empty collection writes nothing, header included.

## `NdjsonReader`

```scala
def read(path: Path, schema: Vector[ColumnField], projection: Option[Vector[String]] = None): Dataset[Row]
def read(in: InputStream, schema: Vector[ColumnField]): Dataset[Row]
def read(in: InputStream, schema: Vector[ColumnField], projection: Option[Vector[String]]): Dataset[Row]
def source(path: Path, schema: Vector[ColumnField], chunkRows: Int = 4096): TableSource
def batches(path: Path, schema: Vector[ColumnField], chunkRows: Int = 4096, projection: Option[Vector[String]] = None): Iterator[Vector[Column]] & AutoCloseable
def batches(in: InputStream, schema: Vector[ColumnField], chunkRows: Int, projection: Option[Vector[String]]): Iterator[Vector[Column]] & AutoCloseable
```

One JSON object per line. Unknown keys are ignored; blank lines are skipped.

## `NdjsonWriter`

```scala
def write(collection: Dataset[Row], path: Path): Unit
def write(collection: Dataset[Row], out: OutputStream): Unit
```

## `Jdbc`

```scala
def source(resultSet: ResultSet, chunkRows: Int = 4096): TableSource
```

A lazy source over a JDBC `ResultSet`. It takes ownership of the result set and maps SQL types to column kinds; see the [I/O guide](io.html#jdbc). Unmapped types are refused, naming the column and SQL type.

## `ParquetReader`

```scala
def read(path: Path, schema: Vector[ColumnField], projection: Option[Vector[String]] = None, filter: Option[RowGroupFilter] = None): Dataset[Row]
def source(path: Path, fields: Vector[ColumnField]): TableSource
def batches(path: Path, schema: Vector[ColumnField], projection: Option[Vector[String]] = None): Iterator[Vector[Column]] & AutoCloseable
```

The schema is matched positionally: column count, names, and kinds must agree. `source` is lazy, one row group at a time. `batches` yields one batch per row group, in file order.

## `ParquetWriter`

```scala
def write(collection: Dataset[Row], path: Path, rowGroupRows: Int = 65536, compression: ParquetCompression = ParquetCompression.Uncompressed): Unit
def write(collection: Dataset[Row], out: OutputStream, rowGroupRows: Int): Unit
def write(collection: Dataset[Row], out: OutputStream, rowGroupRows: Int, compression: ParquetCompression): Unit
```

The schema comes from the first row; an empty collection is refused, as are rows that disagree on schema and `Time` columns. `rowGroupRows` must be positive.

## `ParquetCompression`

```scala
enum ParquetCompression:
  case Uncompressed, Snappy, Zstd
```

## `RowGroupFilter`

```scala
enum RowGroupFilter:
  case IntRange(column: String, low: Long, high: Long)
  case NotNull(column: String)

def between(column: String, low: Long, high: Long): RowGroupFilter
def notNull(column: String): RowGroupFilter
```

A group is read only when the filter says it may contain matching rows, judged from row-group statistics. Skipping never changes the result. `between` requires `low <= high`.
