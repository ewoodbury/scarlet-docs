# `com.ewoodbury.scarlet.sql`

SQL entry points. See the [SQL guide](sql.html) for supported statements and examples.

## `Sql`

```scala
def prepare(statement: String): PreparedQuery
def run(statement: String, tables: Map[String, Dataset[Row]]): QueryResult
def run(statement: String, tables: Map[String, Dataset[Row]], params: Seq[SqlParam], options: QueryOptions): QueryResult
def explain(statement: String, tables: Map[String, Dataset[Row]]): String
def explain(statement: String, tables: Map[String, Dataset[Row]], params: Seq[SqlParam]): String
```

An empty statement is refused. A statement outside the supported set throws and names the SQL construct. `explain` executes nothing. The four-argument `run` binds `?` placeholders in index order; bound values are compared as data, never parsed as SQL.

## `PreparedQuery`

One statement, parsed once. The constructor is private; use `Sql.prepare`.

```scala
def run(tables: Map[String, Dataset[Row]]): QueryResult
def run(tables: Map[String, Dataset[Row]], params: Seq[SqlParam], options: QueryOptions): QueryResult
def explain(tables: Map[String, Dataset[Row]]): String
def explain(tables: Map[String, Dataset[Row]], params: Seq[SqlParam]): String
```

`prepare` fails on an empty statement, a syntax error, or mixed `?` / `?n` placeholders. Calls are safe to make concurrently.

## `QueryResult`

```scala
enum QueryResult:
  case Value(result: Option[Long], rows: Dataset[Row])
  case Rows(rows: Dataset[Row])
```

`Value` is a scalar aggregate result; `Rows` holds a lazy `Dataset[Row]`. `Value`'s `result` is an `Option[Long]`: `None` is SQL NULL, returned by `sum`, `min`, and `max` over an empty input. `Value`'s `rows` and `result` accessor are not public; match on the case instead.

```scala
def as[A <: Product](using Mirror.ProductOf[A]): List[A]
```

Reads each row of a row result as case class `A`, matching columns to field names in any order. A scalar result is refused.

## `SqlParam`

One bound value for a `?` placeholder.

```scala
enum SqlParam:
  case Null
  case Int(value: Long)
  case Fractional(value: Double)
  case Bool(value: Boolean)
  case Text(value: String)
  case Bytes(value: BinaryBytes)
  case Date(days: Int)
  case Timestamp(micros: Long)
  case Time(micros: Long)
  case Uuid(msb: Long, lsb: Long)
```

A value converts to the kind of the column it sits beside. The count and indexes must match the placeholders.

## Engine extension

Importing `com.ewoodbury.scarlet.sql.*` adds these methods to `ScarletEngine`:

```scala
extension (engine: ScarletEngine)
  def prepare(statement: String): PreparedQuery
  def sql(statement: String, tables: Map[String, Dataset[Row]]): QueryResult
  def sql(statement: String, tables: Map[String, Dataset[Row]], options: QueryOptions): QueryResult
  def sql(statement: String, tables: Map[String, Dataset[Row]], params: Seq[SqlParam]): QueryResult
  def explain(statement: String, tables: Map[String, Dataset[Row]]): String
  def explain(statement: String, tables: Map[String, Dataset[Row]], params: Seq[SqlParam]): String
```

Each runs under the engine's configuration and runtime.
