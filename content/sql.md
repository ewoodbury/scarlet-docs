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

## Functions {#functions}

This section lists common built-in functions. A statement naming an unknown function throws and names the function. Text arguments are UTF-8 unless a function says otherwise.

Aggregates (plain and windowed): `count(*)`, `count(col)`, `sum(col)`, `avg(col)`, `min(col)`, `max(col)`.

Text: `upper`/`lower` (also `ucase`/`lcase`), `trim`/`ltrim`/`rtrim`, `concat(...)`, `concat_ws(sep, ...)`, `reverse`, `length` (also `len`, `char_length`, `character_length`), `substring(s, from[, for])` (also `substr`), `position(needle IN source)`, `strpos(source, needle)` (also `instr`), `left`/`right(s, n)`, `repeat(s, n)`, `contains`, `starts_with` (also `prefix`), `ends_with` (also `suffix`), `lpad`/`rpad(s, n[, fill])`, `replace`, `translate`, `split_part(s, delimiter, index)`, `ascii`, `chr`, `md5`, and the `||` concatenation operator.

### Numeric functions {#numeric-functions}

Each example uses one row `t` with `x = -7`, `y = 2`, `d = 2026-12-31`, and
`ts = 2026-12-31 14:30:15`. Results are shown as Scarlet prints a row's
cells; the same examples were run against DuckDB 2.0.1.0, which agrees
except where noted. `round` and `trunc` return a `Decimal` in Scarlet and a
double in DuckDB.

- `abs(x)` — `select abs(x) from t` → `Int64(7)`.
- `greatest(a, ...)` / `least(a, ...)` — `greatest(x, y, 0)` → `Int64(2)`;
  `least(x, y, 0)` → `Int64(-7)`.
- `round(x)` / `round(x, digits)` — `round(2.5)` → `Decimal(2,0,3)`;
  `round(2.567, 2)` → `Decimal(4,2,257)` (2.57). DuckDB gives `3` and `2.57`.
- `trunc(x)` / `trunc(x, places)` — `trunc(2.567)` → `Decimal(4,0,2)`;
  `trunc(2.567, 1)` → `Decimal(18,1,25)` (2.5). DuckDB gives `2` and `2.5`.
- `floor(x)` / `ceil(x)` (also `ceiling`) — `floor(2.7)` → `Decimal(2,0,2)`;
  `ceil(2.2)` → `Decimal(2,0,3)`.
- `sign(x)` — `sign(x)` → `Int32(-1)`; `sign(y)` → `Int32(1)`.
- `sqrt(x)` — `sqrt(16.0)` → `Float64(4.0)`.
- `ln(x)`, `log(x)` (base 10), `log(base, x)`, `log10(x)`, `log2(x)` —
  `ln(2.718281828459045)` → `Float64(1.0)`; `log(100.0)` → `Float64(2.0)`;
  `log(2, 8.0)` → `Float64(3.0)`; `log10(1000.0)` and `log2(8.0)` →
  `Float64(3.0)`.
- `cbrt(x)` — `cbrt(27.0)` → `Float64(3.0)`. DuckDB gives
  `3.0000000000000004`.
- `exp(x)` — `exp(1.0)` → `Float64(2.718281828459045)`.
- `power(x, y)` (also `pow`) — `power(2.0, 3.0)` → `Float64(8.0)`.
- `pi()` — `pi()` → `Float64(3.141592653589793)`.
- `mod(a, b)` — `mod(x, y)` → `Int64(-1)` (the sign follows the dividend).

Refusals: `mod(x, 0)` fails with `IllegalArgumentException: divide by zero`.
A name the engine does not know, such as `frobnicate(x)`, throws
`ScarletUnsupportedFailure: that function is not supported`.

### Date and time functions {#date-functions}

- `date_trunc('minute', expr)` — `date_trunc('minute', ts)` →
  `Timestamp(1798727400000000)` (14:30:00). Only `'minute'` is accepted;
  `'hour'`, `'day'`, `'month'`, and `'second'` are refused.
- `extract(part from expr)` and `date_part('part', expr)` for `year`, `month`,
  `day`, `hour`, `minute`, `second`, `dow`, `doy`, `quarter`, `week`,
  `isodow`, and `isoyear` — `extract(year from ts)` → `Int32(2026)`;
  `extract(month from d)` → `Int32(12)`; `extract(dow from d)` → `Int32(4)`;
  `date_part('day', ts)` → `Int32(31)`; `date_part('quarter', d)` →
  `Int32(4)`. `dayname` and `monthname` are refused: `EXTRACT is not
  supported` for `extract`, `that function is not supported` for
  `date_part`.
- `date_diff('day'|'month'|'year', start, end)` (also `datediff`) —
  `date_diff('day', d, make_date(2027, 1, 1))` → `Int64(1)`. Integer
  arguments are refused: `date_diff of Int64 is not supported`.
- `epoch(ts)` — `epoch(ts)` → `Float64(1.798727415E9)` (seconds).
- `epoch_ms(ts)` — `epoch_ms(ts)` → `Int64(1798727415000)` (milliseconds).
- `to_timestamp(seconds)` — `to_timestamp(1798727415)` →
  `Timestamp(1798727415000000)`.
- `make_date(year, month, day)` — `make_date(2026, 12, 31)` → `Date(20818)`.
  An impossible date is refused: `ScarletUserFailure: make_date(2024, 2, 30)
  is not a calendar date`.
- `last_day(date)` — `last_day(d)` → `Date(20818)` (31 December is the
  month's last day).
- `strftime(expr, format)` — `strftime(d, '%Y-%m-%d')` → `Utf8(2026-12-31)`.

### Null handling {#null-handling}

- `coalesce(a, b, ...)` — the first non-null argument:
  `coalesce(null, y, 99)` → `Int64(2)`.
- `nullif(a, b)` — null when the arguments are equal:
  `nullif(y, 2)` → `Null`.
- `ifnull(a, b)` — `a` when it is not null, otherwise `b`:
  `ifnull(null, 'fallback')` → `Utf8(fallback)`.
- `iif(condition, a, b)` — `a` when the condition holds, otherwise `b`:
  `iif(x < 0, 'neg', 'non-neg')` → `Utf8(neg)`. DuckDB 2.0.1.0 has no `iif`.

```scala source=examples/SqlNumericDatesNulls.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlNumericDatesNulls:
  def main(args: Array[String]): Unit =
    val t = Dataset.fromColumns(
      Vector(
        Column.int64("x", Array(-7L)),
        Column.int64("y", Array(2L)),
        Column.date("d", Array(20818)),
        Column.timestamp("ts", Array(1798727415000000L)),
      ),
    )
    val queries = List(
      "select abs(x) from t",
      "select greatest(x, y, 0) from t",
      "select round(2.567, 2) from t",
      "select date_trunc('minute', ts) from t",
      "select extract(year from ts) from t",
      "select coalesce(null, y, 99) from t",
      "select iif(x < 0, 'neg', 'non-neg') from t",
    )
    for query <- queries do
      Sql.run(query, Map("t" -> t)) match
        case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
        case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
Int64(7)
Int64(2)
Decimal(4,2,257)
Timestamp(1798727400000000)
Int32(2026)
Int64(2)
Utf8(neg)
```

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
