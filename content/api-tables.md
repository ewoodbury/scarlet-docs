# Tables and types

Build tables in memory, choose column kinds, and read rows and cells.

## Import {#import}

- Java: `com.ewoodbury.scarlet.javaapi.{Table, Columns, Row, Cursor, Batch, ColumnView, TableSource}`
- Scala: `com.ewoodbury.scarlet.api.{Dataset, Table, Column}` and `com.ewoodbury.scarlet.core.{Row, Cell, ColumnKind, ColumnField, BinaryBytes}`

In Scala, `Table` is another name for `Dataset[Row]`.

## Column kinds {#kinds}

| Kind | SQL type | Java record field | Java `Row.values()` | Scala case class field | Scala `Cell` |
| --- | --- | --- | --- | --- | --- |
| `Int32` | `INTEGER` | `int`, `Integer` | `Integer` | `Int` | `Int32(value)` |
| `Int64` | `BIGINT` | `long`, `Long` | `Long` | `Long` | `Int64(value)` |
| `Float32` | `REAL` | `float`, `Float` | `Float` | `Float` | `Float32(value)` |
| `Float64` | `DOUBLE` | `double`, `Double` | `Double` | `Double` | `Float64(value)` |
| `Bool` | `BOOLEAN` | `boolean`, `Boolean` | `Boolean` | `Boolean` | `Bool(value)` |
| `Utf8` | `VARCHAR` | `String` | `String` | `String` | `Utf8(value)` |
| `Decimal(p, s)` | `DECIMAL(p, s)` | `BigDecimal` | `Long`, or `BigInteger` over 18 digits: the value without its decimal point | `BigDecimal` | `Decimal(precision, scale, value: Long)`, or `WideDecimal` over 18 digits |
| `Date` | `DATE` | `LocalDate` | `Integer`: days since 1970-01-01 | `LocalDate` | `Date(days)` |
| `Timestamp` | `TIMESTAMP` | `LocalDateTime`, `Instant` | `Long`: microseconds since 1970-01-01T00:00 | `LocalDateTime`, `Instant` | `Timestamp(micros)` |
| `Time` | `TIME` | `LocalTime` | `Long`: microseconds since midnight | `LocalTime` | `Time(micros)` |
| `Uuid` | `UUID` | `UUID` | `UUID` | `UUID` | `Uuid(msb, lsb)` |
| `Binary` | `BLOB` | `byte[]` | `byte[]` | `Array[Byte]` | `Binary(BinaryBytes)` |
| `Struct(fields)` | `STRUCT` | none | `Row` | none | `Struct(row)` |
| `List(element)` | `LIST` | none | `java.util.List` | none | `List(values)` |
| `Map(key, value)` | `MAP` | none | `java.util.Map` | none | `Map(entries)` |

A missing value is `null` in Java and `Cell.Null` in Scala. In a Scala case class, use `Option`.

## Signatures: Java {#java}

`Table`:

```java
public static Table.Builder builder();
public static <R> Table fromRecords(Class<R> recordClass, Iterable<R> rows);
public static Table from(TableSource source);
public int columnCount();
public String[] columnNames();
```

`Table.Builder` has two methods for each kind, and then `build()`:

| Method | Values |
| --- | --- |
| `int32(name, values)` | `int[]` |
| `int64(name, values)` | `long[]` |
| `float32(name, values)` | `float[]` |
| `float64(name, values)` | `double[]` |
| `bool(name, values)` | `boolean[]` |
| `utf8(name, values)` | `String[]` |
| `decimal(name, precision, scale, values)` | `long[]` without the decimal point: `1.50` at scale 2 is `150` |
| `date(name, values)` | `int[]`, days since 1970-01-01 |
| `timestamp(name, values)` | `long[]`, microseconds since 1970-01-01T00:00 |
| `time(name, values)` | `long[]`, microseconds since midnight |
| `binary(name, values)` | `byte[][]` |
| `uuid(name, msbs, lsbs)` | `long[]`, `long[]` |

`nullableInt32(name, values, present)` and the others like it take a `boolean[]` as their last argument. `false` means null, and the value at that place is ignored.

`Columns.builder()` describes columns without values: `int32(name)`, `int64(name)`, `float32(name)`, `float64(name)`, `bool(name)`, `utf8(name)`, `decimal(name, precision, scale)`, `date(name)`, `timestamp(name)`, `time(name)`, `binary(name)`, `uuid(name)`, and then `build()`.

`Row`, with positions from 0:

```java
public int columnCount();
public Object[] values();
public boolean isNull(int ordinal);
public java.math.BigDecimal decimal(int ordinal);
public java.time.LocalDate localDate(int ordinal);
public java.time.LocalDateTime localDateTime(int ordinal);
public java.time.Instant instant(int ordinal);
public java.time.LocalTime localTime(int ordinal);
public java.util.UUID uuid(int ordinal);
public byte[] bytes(int ordinal);
```

For other kinds, cast an element of `values()`. Each of the typed methods returns `null` for a null.

`Cursor` is `AutoCloseable` and gives `Batch` objects, and a `Batch` has a `ColumnView` for each column:

```java
public boolean hasNext();
public Batch next();
public void close();
public int rowCount();
public int columnCount();
public String[] columnNames();
public ColumnView column(int ordinal);
public ColumnView column(String name);
public Row row(int index);
public String kind();
public boolean[] present();
public int[] intValues();
public long[] longValues();
public double[] doubleValues();
public float[] floatValues();
public boolean[] boolValues();
public String[] stringValues();
public int[] dateDays();
public long[] timestampMicros();
public long[] timeMicros();
public long[] decimalUnscaled();
public java.math.BigDecimal[] decimals();
public byte[][] binaryValues();
public long[] uuidMsbs();
public long[] uuidLsbs();
```

## Signatures: Scala {#scala}

`object Dataset`, for tables:

```scala
inline def fromRecords[A <: Product](values: Iterable[A])(using Mirror.ProductOf[A]): Dataset[Row]
def fromColumns(columns: Vector[Column]): Dataset[Row]
def fromSource(source: TableSource): Dataset[Row]
def from[A](data: Iterable[A]): Dataset[A]
```

`object Column`. Each has a `nullable…` form with a last argument `present: Array[Boolean]`:

```scala
def int32(name: String, values: Array[Int]): Column
def int64(name: String, values: Array[Long]): Column
def float32(name: String, values: Array[Float]): Column
def float64(name: String, values: Array[Double]): Column
def bool(name: String, values: Array[Boolean]): Column
def utf8(name: String, values: Array[String]): Column
def decimal(name: String, precision: Int, scale: Int, values: Array[Long]): Column
def date(name: String, values: Array[Int]): Column
def timestamp(name: String, values: Array[Long]): Column
def time(name: String, values: Array[Long]): Column
def binary(name: String, values: Array[BinaryBytes]): Column
def uuid(name: String, msbs: Array[Long], lsbs: Array[Long]): Column
def nullableInt32(name: String, values: Array[Int], present: Array[Boolean]): Column
```

Rows and schemas:

```scala
final case class Row(fields: Vector[ColumnField], cells: Vector[Cell])
final case class ColumnField(name: String, kind: ColumnKind)
```

`ColumnarBatch`, from `collectColumns` and `openColumns`, with positions from 0. Each call returns a copy:

```scala
def rowCount: Int
def columnCount: Int
def presence(ordinal: Int): Array[Boolean]
def ints(ordinal: Int): Array[Int]
def longs(ordinal: Int): Array[Long]
def doubles(ordinal: Int): Array[Double]
def floats(ordinal: Int): Array[Float]
def bools(ordinal: Int): Array[Boolean]
def strings(ordinal: Int): Array[String]
def dates(ordinal: Int): Array[Int]
def timestamps(ordinal: Int): Array[Long]
def times(ordinal: Int): Array[Long]
def decimals(ordinal: Int): Array[java.math.BigDecimal]
def binaries(ordinal: Int): Array[BinaryBytes]
def uuidMsbs(ordinal: Int): Array[Long]
def uuidLsbs(ordinal: Int): Array[Long]
```

## Rules {#rules}

- Column names must be different. All arrays of one table must have the same length.
- The builders copy your arrays. `fromRecords` reads the list at once.
- `fromRecords` makes one column for each field, in order. All decimals of one field share one precision and scale, which fits all its values.
- In batches, check `present` before you use a value. The value at a null place means nothing.
- `ColumnView` methods and `ColumnarBatch` methods must fit the kind of the column. `longs` and `decimalUnscaled` read a decimal of up to 18 digits without its decimal point, and `decimals` reads any decimal.
- A null list, an empty list and a list with a null in it are three different values.
- Timestamps have no time zone. `Instant` is read and written as UTC.
- `NaN` equals itself and is larger than every other number.

**Your own source.** To read from somewhere else, extend `javaapi.TableSource` (or `core.TableSource` in Scala) and pass it to `Table.from` (or `Dataset.fromSource`):

```java
public abstract Columns columns();
public Long estimatedRows();
public abstract java.util.Iterator<Object[]> read(String[] projection, Long limit);
```

`projection` holds the names to return, in order, or is null for all. `limit` is a hint and can be null. The values of a row are the types in the column "Java `Row.values()`". An iterator that is `AutoCloseable` is closed after the scan.

## Errors {#errors}

| Cause | Exception |
| --- | --- |
| Arrays of different lengths, a repeated name, a field type that is not in the table above | `IllegalArgumentException`. The message names the column. |
| A position outside the row, or a method that does not fit the kind | `IllegalArgumentException` |

## Not supported {#not-supported}

- Structs, lists and maps in `Table.builder`, `Column` and record fields. They come from Parquet files, or in Scala from `Dataset.from(Seq(Row(…)))`.
- Decimals over 18 digits in `Table.builder` and `Column`. Results and Parquet files can have 38.
- Adding, dropping or renaming columns of a table directly. Use SQL.

## Example {#example}

```java source=examples/ApiGuide1506Scalars.java
```

```scala source=examples/ApiGuide1506Scalars.scala
```
