# Reading and writing

Turn files and JDBC results into tables, and write tables to files.

## Import {#import}

- Java: `com.ewoodbury.scarlet.javaapi.parquet.{Parquet, Compression}` and `com.ewoodbury.scarlet.javaapi.io.{Io, Jdbc}`
- Scala: `com.ewoodbury.scarlet.parquet.*` and `com.ewoodbury.scarlet.io.*`

Parquet is in the artifact `scarlet-parquet_3`. CSV, NDJSON and JDBC are in `scarlet-io_3`. Neither comes with `scarlet_3`.

## Which method {#which}

| Source | Java | Scala | Reads rows |
| --- | --- | --- | --- |
| Parquet file or folder | `Parquet.scan(path)` | `Dataset.fromSource(ParquetReader.source(path))` | When a query runs, in parts |
| Parquet files in a list | `Parquet.scan(paths)` | `Dataset.fromSource(ParquetReader.source(paths))` | When a query runs, in parts |
| CSV | `Io.readCsv` | `CsvReader.read` | At once, the whole file |
| Large CSV | none | `Dataset.fromSource(CsvReader.source(path, schema))` | When a query runs, in parts |
| NDJSON | `Io.readNdjson` | `NdjsonReader.read` | At once, the whole file |
| Large NDJSON | none | `Dataset.fromSource(NdjsonReader.source(path, schema))` | When a query runs, in parts |
| JDBC | `Table.from(Jdbc.source(resultSet))` | `Dataset.fromSource(Jdbc.source(resultSet))` | When a query runs, one time only |

## Signatures: Java {#java}

`Parquet`:

```java
public static Table scan(Path path);
public static Table scan(java.util.List<Path> paths);
public static Table read(Path path, Columns columns);
public static Columns columns(Path path);
public static void write(Table table, Path path);
public static void write(Table table, Path path, Compression compression);
```

`Compression` is `Uncompressed`, `Snappy` or `Zstd`.

`Io` and `Jdbc`:

```java
public static Table readCsv(Path path, Columns columns);
public static Table readCsv(Path path, Columns columns, char delimiter);
public static Table readNdjson(Path path, Columns columns);
public static void writeCsv(Table table, Path path);
public static void writeCsv(Table table, Path path, char delimiter);
public static void writeNdjson(Table table, Path path);
public static TableSource source(java.sql.ResultSet resultSet);
```

## Signatures: Scala {#scala}

`ParquetReader` and `ParquetWriter`:

```scala
def source(path: Path): TableSource
def source(paths: Seq[Path]): TableSource
def source(path: Path, fields: Vector[ColumnField]): TableSource
def schema(path: Path): Vector[ColumnField]
def read(path: Path, schema: Vector[ColumnField], projection: Option[Vector[String]] = None, filter: Option[RowGroupFilter] = None): Dataset[Row]
def write(collection: Dataset[Row], path: Path, rowGroupRows: Int = 65536, compression: ParquetCompression = ParquetCompression.Uncompressed): Unit
def write(collection: Dataset[Row], out: OutputStream, rowGroupRows: Int, compression: ParquetCompression): Unit
```

`ParquetCompression` is `Uncompressed`, `Snappy` or `Zstd`.

`CsvReader` and `CsvWriter`:

```scala
def read(path: Path, schema: Vector[ColumnField], delimiter: Char = ',', hasHeader: Boolean = true, projection: Option[Vector[String]] = None): Dataset[Row]
def read(in: InputStream, schema: Vector[ColumnField]): Dataset[Row]
def source(path: Path, schema: Vector[ColumnField], chunkRows: Int = 4096, delimiter: Char = ',', hasHeader: Boolean = true): TableSource
def infer(path: Path, delimiter: Char = ',', sampleRows: Int = 1000): Vector[ColumnField]
def write(collection: Dataset[Row], path: Path, delimiter: Char = ',', includeHeader: Boolean = true): Unit
def write(collection: Dataset[Row], out: OutputStream, delimiter: Char, includeHeader: Boolean): Unit
```

`NdjsonReader`, `NdjsonWriter` and `Jdbc`:

```scala
def read(path: Path, schema: Vector[ColumnField], projection: Option[Vector[String]] = None): Dataset[Row]
def read(in: InputStream, schema: Vector[ColumnField]): Dataset[Row]
def source(path: Path, schema: Vector[ColumnField], chunkRows: Int = 4096): TableSource
def write(collection: Dataset[Row], path: Path): Unit
def write(collection: Dataset[Row], out: OutputStream): Unit
def source(resultSet: ResultSet, chunkRows: Int = 4096): TableSource
```

## Rules {#rules}

**Parquet, reading**

- A folder includes the folders below it. It uses files that end in `.parquet`, and skips names that start with `_` or `.`.
- All files must have the same column names and kinds. Their order can differ.
- The list of files is made when you call `scan` or `source`. Make a new table to see new files.
- A query reads only the columns it names. It skips row groups and pages whose smallest and largest values cannot match a `WHERE` condition.
- Compression: none, Snappy, GZIP, ZSTD. Data pages: version 1 and 2.
- Timestamps in milliseconds, microseconds, nanoseconds and INT96 are read as microseconds. A value with a smaller part than a microsecond fails.
- A file opens even if Scarlet cannot read one of its columns. Only a query that uses that column fails.

**Parquet, writing**

- Every column is written as optional.
- Structs, lists and maps can be written.
- The result of the query is in memory before it is written.

**CSV**

- The first line has the column names. They must be the same as the schema, in the same order.
- An empty field is null, also when it is written as `""`.
- `infer` can find `Int32`, `Int64`, `Bool`, `Float64` and `Utf8`. Give decimals, dates and times yourself.
- Dates are `YYYY-MM-DD`, and timestamps are `YYYY-MM-DDTHH:MM:SS`.

**NDJSON**

- One JSON object on each line. A missing key and `null` are both null. Keys that are not in the schema are ignored.

**JDBC**

| JDBC type | Kind |
| --- | --- |
| `BOOLEAN`, `BIT` | `Bool` |
| `TINYINT`, `SMALLINT`, `INTEGER` | `Int32` |
| `BIGINT` | `Int64` |
| `REAL`, `FLOAT` | `Float32` |
| `DOUBLE` | `Float64` |
| `CHAR`, `VARCHAR`, `LONGVARCHAR` and their `N` forms | `Utf8` |
| `DECIMAL`, `NUMERIC` | `Decimal(precision, scale)` |
| `DATE`, `TIME` | `Date`, `Time` |
| `TIMESTAMP`, `TIMESTAMP_WITH_TIMEZONE` | `Timestamp` |
| `BINARY`, `VARBINARY`, `LONGVARBINARY` | `Binary` |
| `OTHER` | `Uuid` |

- Scarlet closes the `ResultSet`. You close the statement and the connection.
- The table can be read once. A second query on it fails.

**All writers**

- Writing to a path replaces the file. The new file appears only when it is complete.
- Writing to an `OutputStream` does not close it.

## Errors {#errors}

| Cause | Exception |
| --- | --- |
| A file that does not exist, a damaged file, a value that does not fit its kind, a header that differs | `ScarletUserFailure`. The message names the line or the column. |
| A JDBC type that is not in the table | `ScarletUserFailure` |
| A failure of the disk | `java.io.IOException` |

## Not supported {#not-supported}

- Iceberg and Delta tables.
- Encrypted Parquet files, and the codecs LZ4, LZO and Brotli.
- JSON files that hold one array, and nested values in NDJSON.
- Structs, lists and maps in CSV and NDJSON.
- Partition values in folder names, such as `day=2026-12-01`. They do not become columns.
- Reading from object storage. Download the file, or write a [source](api-tables.html#rules).

## Example {#example}

```java source=examples/ApiGuide1502ParquetRoundTrip.java
```

```scala source=examples/ApiGuide1502CsvRoundTrip.scala
```
