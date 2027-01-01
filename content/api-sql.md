# Running SQL

Run a `SELECT` over tables that you name, and read its result.

## Import {#import}

- Java: `com.ewoodbury.scarlet.javaapi.sql.{Sql, Engine, PreparedQuery, QueryResult}`
- Scala: `com.ewoodbury.scarlet.sql.*`. The star import also adds `sql`, `prepare`, `explain` and `withFunctions` to `ScarletEngine`.

## Signatures: Java {#java}

`Sql` has static methods and uses a shared default engine:

```java
public static QueryResult run(String sql, java.util.Map<String, Table> tables);
public static QueryResult run(String sql, java.util.Map<String, Table> tables, java.util.List<?> params, QueryOptions options);
public static String explain(String sql, java.util.Map<String, Table> tables);
public static String explain(String sql, java.util.Map<String, Table> tables, java.util.List<?> params);
```

`Engine` is `AutoCloseable` and has its own threads, options and functions:

```java
public static Engine create();
public static Engine create(EngineOptions options);
public static Engine create(EngineOptions options, SqlFunctions functions);
public static Engine create(SqlFunctions functions);
public static Engine create(ExecutorService executor);
public static Engine create(ExecutorService executor, SqlFunctions functions);
public PreparedQuery prepare(String sql);
public QueryResult sql(String sql, java.util.Map<String, Table> tables);
public QueryResult sql(String sql, java.util.Map<String, Table> tables, java.util.List<?> params);
public QueryResult sql(String sql, java.util.Map<String, Table> tables, QueryOptions options);
public QueryResult sql(String sql, java.util.Map<String, Table> tables, java.util.List<?> params, QueryOptions options);
public String explain(String sql, java.util.Map<String, Table> tables);
public String explain(String sql, java.util.Map<String, Table> tables, java.util.List<?> params);
public void close();
```

`PreparedQuery`, from `Engine.prepare`:

```java
public QueryResult run(java.util.Map<String, Table> tables);
public QueryResult run(java.util.Map<String, Table> tables, java.util.List<?> params, QueryOptions options);
public String explain(java.util.Map<String, Table> tables);
public String explain(java.util.Map<String, Table> tables, java.util.List<?> params);
```

`QueryResult`:

```java
public boolean isScalar();
public long scalarValue();
public Row[] rows();
public <R> java.util.List<R> as(Class<R> recordClass);
public java.util.stream.Stream<Row> stream();
public Cursor openCursor();
```

## Signatures: Scala {#scala}

`object Sql`, and `class PreparedQuery` from `Sql.prepare` or `engine.prepare`:

```scala
def run(statement: String, tables: Map[String, Dataset[Row]]): QueryResult
def run(statement: String, tables: Map[String, Dataset[Row]], params: Seq[SqlParam], options: QueryOptions): QueryResult
def prepare(statement: String): PreparedQuery
def explain(statement: String, tables: Map[String, Dataset[Row]]): String
def explain(statement: String, tables: Map[String, Dataset[Row]], params: Seq[SqlParam]): String
```

```scala
final class PreparedQuery
def run(tables: Map[String, Dataset[Row]]): QueryResult
def run(tables: Map[String, Dataset[Row]], params: Seq[SqlParam], options: QueryOptions): QueryResult
def explain(tables: Map[String, Dataset[Row]]): String
def explain(tables: Map[String, Dataset[Row]], params: Seq[SqlParam]): String
```

Methods added to `ScarletEngine`:

```scala
def sql(statement: String, tables: Map[String, Dataset[Row]]): QueryResult
def sql(statement: String, tables: Map[String, Dataset[Row]], options: QueryOptions): QueryResult
def sql(statement: String, tables: Map[String, Dataset[Row]], params: Seq[SqlParam]): QueryResult
def prepare(statement: String): PreparedQuery
def withFunctions(functions: SqlFunctions): ScarletEngine
```

For parameters and options together, prepare the statement first.

`QueryResult` is an enum with the cases `Value(result: Option[Long], …)` and `Rows(rows: Dataset[Row])`:

```scala
inline def as[A <: Product](using Mirror.ProductOf[A]): List[A]
```

`SqlParam` is an enum: `Null`, `Int(value: Long)`, `Fractional(value: Double)`, `Bool(value: Boolean)`, `Text(value: String)`, `Bytes(value: BinaryBytes)`, `Date(days: Int)`, `Timestamp(micros: Long)`, `Time(micros: Long)`, `Uuid(msb: Long, lsb: Long)`.

## Rules {#rules}

**Statement**

- One `SELECT`, which can start with `WITH`. One `;` at the end is allowed.
- The keys of the map are the table names. Upper and lower case are the same.

**When it runs**

- Parsing and checking of names and types happen in `run` or `sql`. Rows are read by `rows`, `as`, `stream`, `openCursor` or a Scala action.
- Each of those calls runs the query again.
- A scalar result is computed in `run` or `sql`.

**Scalar or rows**

- Scalar: the only output is `count(*)`, `count(x)`, `count(distinct x)`, or `sum`, `min` or `max` of an `Int32` or `Int64` column, with no `GROUP BY`. Everything else gives rows. `avg` and a sum of decimals or doubles give one row.
- Java: `isScalar()` says which. `scalarValue()` throws `IllegalStateException` when the value is null, which happens for `sum`, `min` and `max` of no rows. `rows()` of a scalar also throws it.
- Scala: `Value(None, _)` is null. Match on both cases, or use `as` when you know there are rows.

**Mapping to your type with `as`**

- Column names match field names. Order does not matter. Give each expression an alias.
- Java takes a record class. Scala takes a case class.
- Kinds must match exactly: an `Int64` column needs `long` or `Long`, not `int`. [Tables and types](api-tables.html#kinds) has the list. `count` and a sum of whole numbers are `Int64`.
- A column that can be null needs a boxed type in Java and `Option` in Scala.
- A scalar result is refused.

**Parameters**

- `?` takes the next value. `?1`, `?2` take a value by position, and each position can appear once. Do not mix the two forms.
- The number of values must equal the number of placeholders.
- A value takes the kind of the column beside it.
- Java values: `null`, `Byte`, `Short`, `Integer`, `Long`, `Float`, `Double`, `Boolean`, `String`, `byte[]`, `UUID`, `LocalDate`, `LocalTime`, `LocalDateTime`, `Instant`, and a `BigDecimal` without a fraction.
- `limit ?` works too.
- For a decimal with a fraction, pass text and cast it: `amount > cast(? as decimal(9,2))`.
- A table name or a column name cannot be a parameter.

**Options**

- The options given to `run` or `sql` also apply when the rows are read.

**Threads**

- `Engine`, `ScarletEngine`, `PreparedQuery` and tables are safe to share. A `Cursor` and a `Stream` belong to one thread.
- Close the cursor or the stream. `rows` and `as` need no closing.

## Errors {#errors}

| Cause | Exception | Raised by |
| --- | --- | --- |
| Syntax error, unknown table or column, wrong number of parameters | `ScarletUserFailure` | `run`, `sql`, `prepare` |
| A clause or function that is not supported | `ScarletUnsupportedFailure` | `run`, `sql` |
| A wrong field name or kind in `as` | `ScarletUserFailure` | `as` |
| Division by zero with `//` or `%`, integer overflow, a cast that does not fit | `IllegalArgumentException` | reading the rows |
| A closed engine | `IllegalStateException` | every call |

## Not supported {#not-supported}

- `INSERT`, `UPDATE`, `DELETE`, `CREATE`, and more than one statement.
- Java: a `QueryResult` as a `Table`. To write a result or to query it again, read it with `as` and use `Table.fromRecords`. In Scala, `QueryResult.Rows` holds a table.

## Example {#example}

```java source=examples/ApiGuide1504Params.java
```

```scala source=examples/ApiGuide1504Params.scala
```
