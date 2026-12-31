# SQL

`Sql.run` takes one SELECT statement and a map of table names to `Dataset[Row]` tables. It builds the same plans as the Scala API and runs them through the same planner.

## Build a table {#table}

Tables are built from typed columns with `Dataset.fromColumns` and `Column` factories:

```scala
import com.ewoodbury.scarlet.api.{Column, Dataset}

val orders = Dataset.fromColumns(
  Vector(
    Column.int32("customer", Array(1, 1, 2, 2, 3)),
    Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
  ),
)
```

## Run a query {#run}

Row-returning statements produce `QueryResult.Rows`, holding a lazy `Dataset[Row]`. A scalar aggregate produces `QueryResult.Value`, holding an `Option[Long]`; `None` is SQL NULL, returned by `sum`, `min`, and `max` over an empty input.

```scala source=examples/SqlTotals.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.Row
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlTotals:
  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    val tables = Map("orders" -> orders)

    Sql.run(
      "select customer, sum(amount) as total from orders group by customer order by customer",
      tables,
    ) match
      case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
      case QueryResult.Value(total, _) => println(total)

    Sql.run("select count(*) from orders", tables) match
      case QueryResult.Value(total, _) => println(s"count: $total")
      case QueryResult.Rows(_) => println("unexpected rows")
```

Output:

```text
Int32(1) Int64(55)
Int32(2) Int64(100)
Int32(3) Int64(5)
count: 5
```

`QueryResult.as[A]` reads each row of a row result as a case class `A`, matching columns to field names. A scalar result is refused.

## Arithmetic {#arithmetic}

`/` divides as a decimal result: the operands are widened to a floating-point
result, as DuckDB does. `//` divides whole numbers only and drops the
fraction; a zero divisor fails.

## What is supported {#supported}

One SELECT statement at a time. Supported: projection, `WHERE`, grouping with `GROUP BY` and `HAVING`, ordering and `LIMIT`/`OFFSET`, joins, `SELECT DISTINCT`, set operations (`UNION`, `UNION ALL`, `INTERSECT`, `EXCEPT`, including `ALL` forms), `WITH` — including one recursive name over `UNION ALL` — scalar, `IN`, and `EXISTS` subqueries, `CASE`, `CAST`, and window functions. See [Functions](#functions) for the scalar and aggregate names.

A statement outside the supported set throws and names the SQL construct. It is not silently rewritten.

## Windows {#windows}

Window functions append one column. `row_number` numbers rows within each partition; `rank` and `dense_rank` need an `ORDER BY`. `lag(col[, offset[, default]])` and `lead(...)` shift a column by a literal offset; `first_value(col)` and `last_value(col)` pick the frame's edge row. `percent_rank`, `cume_dist`, and `ntile(n)` rank rows within the partition. `sum`, `count`, `avg`, `min`, and `max` run over the partition (or a frame), and `nth_value(col, n)` picks the n-th row of the frame. Named windows, explicit frames, and `IGNORE NULLS` on `lag`/`lead`/`first_value`/`last_value` are supported.

```scala source=examples/SqlWindows.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlWindows:
  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )

    Sql.run(
      "select customer, amount, row_number() over (partition by customer order by amount) as n from orders",
      Map("orders" -> orders),
    ) match
      case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
      case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
Int32(1) Int64(15) Int64(1)
Int32(1) Int64(40) Int64(2)
Int32(2) Int64(20) Int64(1)
Int32(2) Int64(80) Int64(2)
Int32(3) Int64(5) Int64(1)
```

## CASE {#case}

A searched `CASE` tests conditions in order and takes the first `THEN` whose condition is true; a simple `CASE` compares its switch value against each `WHEN` value. The examples below share one table:

```scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

val t = Dataset.fromColumns(
  Vector(
    Column.int32("id", Array(1, 2, 3, 4, 5, 6)),
    Column.int32("k", Array(1, 1, 2, 2, 3, 3)),
    Column.int64("v", Array(10L, 20L, 30L, 40L, 50L, 60L)),
    Column.utf8("s", Array("alpha", "beta", "gamma", "delta", "ab", "a-b-c")),
  ),
)
val tables = Map("t" -> t)

def show(sql: String): Unit =
  Sql.run(sql, tables) match
    case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
    case QueryResult.Value(value, _) => println(value)
```

```scala
show("select case when v < 20 then 'small' when v < 40 then 'mid' else 'big' end from t order by id")
show("select case k when 1 then 'one' when 2 then 'two' else 'other' end from t order by id")
```

Output:

```text
Utf8(small)
Utf8(mid)
Utf8(mid)
Utf8(big)
Utf8(big)
Utf8(big)
Utf8(one)
Utf8(one)
Utf8(two)
Utf8(two)
Utf8(other)
Utf8(other)
```

A searched arm may test `LIKE`, and the arms may be numbers:

```scala
show("select case when s like 'a%' then 'starts-a' else 'other' end from t order by id")
show("select case v when 10 then 1 when 20 then 2 else 0 end from t order by id")
```

Output:

```text
Utf8(starts-a)
Utf8(other)
Utf8(other)
Utf8(other)
Utf8(starts-a)
Utf8(starts-a)
Int32(1)
Int32(2)
Int32(0)
Int32(0)
Int32(0)
Int32(0)
```

`ELSE` is optional. When no arm matches and there is no `ELSE`, the result is NULL:

```scala
show("select case when v > 50 then 'big' end from t order by id")
show("select case k when 1 then 'one' when 2 then 'two' end from t order by id")
```

Output:

```text
Null
Null
Null
Null
Null
Utf8(big)
Utf8(one)
Utf8(one)
Utf8(two)
Utf8(two)
Null
Null
```

## CAST {#cast}

`CAST(expr AS type)` and the `::type` shorthand convert between kinds. Integers widen among themselves, integers convert to `float`/`double` and to `decimal(p, s)`, and unsized text targets (`varchar`, `text`, `string`) accept integers and text.

```scala
show("select cast(v as varchar), cast(v as text), v::varchar, cast(s as varchar) from t order by id")
show("select cast(v as double), cast(v as float), cast(id as bigint), cast(id as double), cast(v as string) from t order by id")
show("select cast(v as decimal(10, 2)) from t order by id")
```

Output:

```text
Utf8(10) Utf8(10) Utf8(10) Utf8(alpha)
Utf8(20) Utf8(20) Utf8(20) Utf8(beta)
Utf8(30) Utf8(30) Utf8(30) Utf8(gamma)
Utf8(40) Utf8(40) Utf8(40) Utf8(delta)
Utf8(50) Utf8(50) Utf8(50) Utf8(ab)
Utf8(60) Utf8(60) Utf8(60) Utf8(a-b-c)
Float64(10.0) Float32(10.0) Int64(1) Float64(1.0) Utf8(10)
Float64(20.0) Float32(20.0) Int64(2) Float64(2.0) Utf8(20)
Float64(30.0) Float32(30.0) Int64(3) Float64(3.0) Utf8(30)
Float64(40.0) Float32(40.0) Int64(4) Float64(4.0) Utf8(40)
Float64(50.0) Float32(50.0) Int64(5) Float64(5.0) Utf8(50)
Float64(60.0) Float32(60.0) Int64(6) Float64(6.0) Utf8(60)
Decimal(10, 2, 1000)
Decimal(10, 2, 2000)
Decimal(10, 2, 3000)
Decimal(10, 2, 4000)
Decimal(10, 2, 5000)
Decimal(10, 2, 6000)
```

Text parses to numbers and temporal kinds — `YYYY-MM-DD` for `DATE` (days since the epoch) and `YYYY-MM-DD HH:MM:SS` for `TIMESTAMP` (epoch seconds). A decimal converts on to `double` with `::`:

```scala
show("select cast('42' as int), cast('42' as bigint), cast('1.5' as double), cast('2024-01-15' as date), cast('2024-01-15 10:30:00' as timestamp) from t order by id limit 1")
show("select cast(v as decimal(10, 2))::double from t order by id limit 1")
show("select id::bigint, v::double, s::varchar from t order by id limit 1")
```

Output:

```text
Int32(42) Int64(42) Float64(1.5) Int32(19737) Int64(1705314600)
Float64(10.0)
Int64(1) Float64(10.0) Utf8(alpha)
```

Refused casts fail with `CAST is not supported`: a float or decimal to an integer (`cast(1.5 as int)`, `cast(cast(v as double) as int)` — DuckDB rounds, Scarlet refuses), a sized `varchar(10)`, a boolean target, a number to `date`, and a `decimal` with more than 18 digits. A text literal that does not parse fails at run time: `cast('x' as int)` gives `x is not a number`, and `cast(s as date)` on `alpha` gives `alpha is not a DATE, expected YYYY-MM-DD`.

## Arithmetic operators {#arithmetic-operators}

`+`, `-`, `*`, and unary `-` keep the operand kind: `Int32` stays `Int32`, `Int64` stays `Int64`. `/` divides as a decimal result, widened to a floating-point result, as DuckDB does; `//` divides whole numbers only and drops the fraction; `%` is the remainder.

```scala
show("select id + 1, id - 1, k * 2, v + v from t order by id")
show("select -v, -id from t order by id")
show("select v / 2, v / 10, id / 2 from t order by id")
```

Output:

```text
Int32(2) Int32(0) Int32(2) Int64(20)
Int32(3) Int32(1) Int32(2) Int64(40)
Int32(4) Int32(2) Int32(4) Int64(60)
Int32(5) Int32(3) Int32(4) Int64(80)
Int32(6) Int32(4) Int32(6) Int64(100)
Int32(7) Int32(5) Int32(6) Int64(120)
Int64(-10) Int32(-1)
Int64(-20) Int32(-2)
Int64(-30) Int32(-3)
Int64(-40) Int32(-4)
Int64(-50) Int32(-5)
Int64(-60) Int32(-6)
Float64(5.0) Float64(1.0) Float64(0.5)
Float64(10.0) Float64(2.0) Float64(1.0)
Float64(15.0) Float64(3.0) Float64(1.5)
Float64(20.0) Float64(4.0) Float64(2.0)
Float64(25.0) Float64(5.0) Float64(2.5)
Float64(30.0) Float64(6.0) Float64(3.0)
```

A decimal literal makes the result a decimal; `/` by zero is `Infinity`, in both engines:

```scala
show("select 2 * v, v * 1.5, id + 1.5 from t order by id")
show("select v / 0 from t order by id limit 1")
```

Output:

```text
Int64(20) Decimal(18, 1, 150) Decimal(12, 1, 25)
Int64(40) Decimal(18, 1, 300) Decimal(12, 1, 35)
Int64(60) Decimal(18, 1, 450) Decimal(12, 1, 45)
Int64(80) Decimal(18, 1, 600) Decimal(12, 1, 55)
Int64(100) Decimal(18, 1, 750) Decimal(12, 1, 65)
Int64(120) Decimal(18, 1, 900) Decimal(12, 1, 75)
Float64(Infinity)
```

`//` and `%` drop the fraction; a zero divisor fails with `divide by zero` for both:

```scala
show("select v // 2, id // 2, v // 10 from t order by id")
show("select v % 2, id % 2, v % 10 from t order by id")
```

Output:

```text
Int64(5) Int32(0) Int64(1)
Int64(10) Int32(1) Int64(2)
Int64(15) Int32(1) Int64(3)
Int64(20) Int32(2) Int64(4)
Int64(25) Int32(2) Int64(5)
Int64(30) Int32(3) Int64(6)
Int64(0) Int32(1) Int64(0)
Int64(0) Int32(0) Int64(0)
Int64(0) Int32(1) Int64(0)
Int64(0) Int32(0) Int64(0)
Int64(0) Int32(1) Int64(0)
Int64(0) Int32(0) Int64(0)
```

Arithmetic on text is refused: `s + 'x'` and `v + s` fail with an `Add(...) does not apply` error. Use `||` or `concat` to join text instead.

## Functions {#functions}

This section lists common built-in functions. A statement naming an unknown function throws and names the function. Text arguments are UTF-8 unless a function says otherwise.

Aggregates (plain and windowed): `count(*)`, `count(col)`, `sum(col)`, `avg(col)`, `min(col)`, `max(col)`.

Text: `upper`/`lower` (also `ucase`/`lcase`), `trim`/`ltrim`/`rtrim`, `concat(...)`, `concat_ws(sep, ...)`, `reverse`, `length` (also `len`, `char_length`, `character_length`), `substring(s, from[, for])` (also `substr`), `position(needle IN source)`, `strpos(source, needle)` (also `instr`), `left`/`right(s, n)`, `repeat(s, n)`, `contains`, `starts_with` (also `prefix`), `ends_with` (also `suffix`), `lpad`/`rpad(s, n[, fill])`, `replace`, `translate`, `split_part(s, delimiter, index)`, `ascii`, `chr`, `md5`, and the `||` concatenation operator.

Numeric: `abs`, `greatest(...)`, `least(...)`, `round(x[, digits])`, `trunc(x[, places])`, `floor`, `ceil` (also `ceiling`), `sign`, `sqrt`, `ln`, `log` (base-10, or two-argument with a base), `log10`, `log2`, `cbrt`, `exp`, `power` (also `pow`), `pi()`, `mod(a, b)`.

Date and time: `date_trunc('minute', col)`, `extract(part from expr)` and `date_part('part', expr)` for `year`, `month`, `day`, `hour`, `minute`, `second`, `dow`, `doy`, `quarter`, `week`, `isodow`, `isoyear`, `dayname`, `monthname`, `date_diff('day'|'month'|'year', start, end)` (also `datediff`), `epoch` and `epoch_ms`, `to_timestamp`, `make_date(year, month, day)`, `last_day(date)`, `strftime(col, format)`.

Null handling: `coalesce(a, b, ...)`, `nullif(a, b)`, `ifnull(a, b)`, and `iif(condition, a, b)`.

Pattern matching: `regexp_matches(source, 'pattern')` with a literal pattern. `regexp_replace` and `regexp_extract` are refused.

## Parameters and prepared queries {#params}

`Sql.prepare` parses a statement once. `PreparedQuery.run` binds `?` placeholders from `SqlParam` values in index order; a bound value is compared as data, never parsed as SQL. `?2` fixes a placeholder to an index. Mixing `?` and `?n` fails at prepare time.

```scala source=examples/SqlParams.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{PreparedQuery, QueryResult, SqlParam}

object SqlParams:
  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(Vector(
      Column.int32("customer", Array(1, 1, 2, 2, 3)),
      Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
    ))
    val prepared = PreparedQuery.prepare("select customer, amount from orders where amount > ? order by amount")
    prepared.run(Map("orders" -> orders), Seq(SqlParam.Int(19)), com.ewoodbury.scarlet.core.QueryOptions.default) match
      case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
      case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
Int32(2) Int64(20)
Int32(1) Int64(40)
Int32(2) Int64(80)
```

## Explain without running {#explain}

`Sql.explain` returns the plan and the path the planner chooses — columnar with its physical tree, or row fallback with the refusal reason. It executes nothing.

```scala
Sql.explain(
  "select customer, sum(amount) as total from orders group by customer",
  Map("orders" -> orders),
)
```

Per-query bounds are set with `QueryOptions` on the four-argument `Sql.run` and `PreparedQuery.run`; see [Performance](performance.html).
