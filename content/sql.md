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

Window functions append one column. `row_number` numbers rows within each partition; `rank` and `dense_rank` need an `ORDER BY`. `lag(col[, offset[, default]])` and `lead(...)` shift a column by a literal offset; `first_value(col)` and `last_value(col)` pick the frame's edge row. `percent_rank`, `cume_dist`, and `ntile(n)` rank rows within the partition. `sum`, `count`, `avg`, `min`, and `max` run over the partition (or a frame), and `nth_value(col, n)` picks the n-th row of the frame. Named windows, explicit frames, and `IGNORE NULLS` on `lag`/`lead`/`first_value`/`last_value` are supported. `FILTER` before `OVER`, a frame on `lag`/`lead` or a ranking function, and `rank`/`dense_rank` without an `ORDER BY` are refused.

The examples below share one table:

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

`row_number()` numbers rows inside each partition, in `ORDER BY` order:

```scala
show("select k, v, row_number() over (partition by k order by v) as n from t order by k, v")
```

Output:

```text
Int32(1) Int64(10) Int64(1)
Int32(1) Int64(20) Int64(2)
Int32(2) Int64(30) Int64(1)
Int32(2) Int64(40) Int64(2)
Int32(3) Int64(50) Int64(1)
Int32(3) Int64(60) Int64(2)
```

`rank()` and `dense_rank()` rank by the `ORDER BY` keys; both are refused without one:

```scala
show("select v, rank() over (order by v) as r, dense_rank() over (order by v) as d from t order by v")
```

Output:

```text
Int64(10) Int64(1) Int64(1)
Int64(20) Int64(2) Int64(2)
Int64(30) Int64(3) Int64(3)
Int64(40) Int64(4) Int64(4)
Int64(50) Int64(5) Int64(5)
Int64(60) Int64(6) Int64(6)
```

`lag` and `lead` look at neighbouring rows in the partition; the default offset is 1 and the default value is NULL. A literal third argument replaces the default:

```scala
show("select k, v, lag(v) over (partition by k order by v) as prev, lead(v) over (partition by k order by v) as next from t order by k, v")
show("select k, v, lag(v, 1, 0) over (partition by k order by v) as prev from t order by k, v")
```

Output:

```text
Int32(1) Int64(10) Null Int64(20)
Int32(1) Int64(20) Int64(10) Null
Int32(2) Int64(30) Null Int64(40)
Int32(2) Int64(40) Int64(30) Null
Int32(3) Int64(50) Null Int64(60)
Int32(3) Int64(60) Int64(50) Null
Int32(1) Int64(10) Int64(0)
Int32(1) Int64(20) Int64(10)
Int32(2) Int64(30) Int64(0)
Int32(2) Int64(40) Int64(30)
Int32(3) Int64(50) Int64(0)
Int32(3) Int64(60) Int64(50)
```

`first_value` and `last_value` pick the frame's first and last rows. With no explicit frame, the frame runs from the partition start to the current row, so `last_value` is the current row:

```scala
show("select k, v, first_value(v) over (partition by k order by v) as f, last_value(v) over (partition by k order by v) as l from t order by k, v")
```

Output:

```text
Int32(1) Int64(10) Int64(10) Int64(10)
Int32(1) Int64(20) Int64(10) Int64(20)
Int32(2) Int64(30) Int64(30) Int64(30)
Int32(2) Int64(40) Int64(30) Int64(40)
Int32(3) Int64(50) Int64(50) Int64(50)
Int32(3) Int64(60) Int64(50) Int64(60)
```

`percent_rank` is `(rank - 1) / (count - 1)`, `cume_dist` is the share of rows at or before the current one, and `ntile(n)` splits the partition into `n` buckets:

```scala
show("select v, percent_rank() over (order by v) as p, cume_dist() over (order by v) as c, ntile(2) over (order by v) as n from t order by v")
```

Output:

```text
Int64(10) Float64(0.0) Float64(0.16666666666666666) Int64(1)
Int64(20) Float64(0.2) Float64(0.3333333333333333) Int64(1)
Int64(30) Float64(0.4) Float64(0.5) Int64(1)
Int64(40) Float64(0.6) Float64(0.6666666666666666) Int64(2)
Int64(50) Float64(0.8) Float64(0.8333333333333334) Int64(2)
Int64(60) Float64(1.0) Float64(1.0) Int64(2)
```

`nth_value(col, n)` picks the n-th row of the frame; it is NULL when the frame has fewer than `n` rows. An explicit frame names its bounds with `UNBOUNDED PRECEDING`/`FOLLOWING`, `CURRENT ROW`, or `N PRECEDING`/`FOLLOWING`, in `ROWS` or `RANGE`:

```scala
show("select k, v, nth_value(v, 2) over (partition by k order by v rows between unbounded preceding and current row) as n from t order by k, v")
show("select k, v, sum(v) over (partition by k order by v rows between 1 preceding and 1 following) as s from t order by k, v")
```

Output:

```text
Int32(1) Int64(10) Null
Int32(1) Int64(20) Int64(20)
Int32(2) Int64(30) Null
Int32(2) Int64(40) Int64(40)
Int32(3) Int64(50) Null
Int32(3) Int64(60) Int64(60)
Int32(1) Int64(10) Int64(30)
Int32(1) Int64(20) Int64(30)
Int32(2) Int64(30) Int64(70)
Int32(2) Int64(40) Int64(70)
Int32(3) Int64(50) Int64(110)
Int32(3) Int64(60) Int64(110)
```

Aggregates windowed over a partition repeat the partition total on every row. With an `ORDER BY`, the default frame runs from the partition start to the current row, peers included:

```scala
show("select k, v, sum(v) over (partition by k) as s from t order by k, v")
show("select k, v, avg(v) over (partition by k order by v rows between 1 preceding and current row) as a from t order by k, v")
```

Output:

```text
Int32(1) Int64(10) Int64(30)
Int32(1) Int64(20) Int64(30)
Int32(2) Int64(30) Int64(70)
Int32(2) Int64(40) Int64(70)
Int32(3) Int64(50) Int64(110)
Int32(3) Int64(60) Int64(110)
Int32(1) Int64(10) Float64(10.0)
Int32(1) Int64(20) Float64(15.0)
Int32(2) Int64(30) Float64(30.0)
Int32(2) Int64(40) Float64(35.0)
Int32(3) Int64(50) Float64(50.0)
Int32(3) Int64(60) Float64(55.0)
```

A named window is defined once with `WINDOW w AS (...)` and reused with `OVER w`:

```scala
show("select k, v, sum(v) over w as s from t window w as (partition by k) order by k, v")
```

Output:

```text
Int32(1) Int64(10) Int64(30)
Int32(1) Int64(20) Int64(30)
Int32(2) Int64(30) Int64(70)
Int32(2) Int64(40) Int64(70)
Int32(3) Int64(50) Int64(110)
Int32(3) Int64(60) Int64(110)
```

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

## Aggregates {#aggregates}

`count(*)` counts rows, `count(col)` counts rows, and `count(DISTINCT col)` counts distinct values. `sum(col)`, `min(col)`, and `max(col)` return a scalar result; `avg(col)` returns a row. The examples below reuse the table and `show` from [Windows](#windows):

```scala
show("select count(*) from t")
show("select count(v) from t")
show("select count(distinct k) from t")
show("select count(distinct s) from t")
show("select sum(v) from t")
show("select avg(v) from t")
show("select min(s) from t")
show("select max(v) from t")
show("select count(v) from t where v > 100")
```

Output:

```text
Some(6)
Some(6)
Some(3)
Some(6)
Some(210)
Float64(35.0)
Utf8(a-b-c)
Some(60)
Some(0)
```

A scalar result is `None` when the input is empty. `DISTINCT` is accepted only on `count`: `sum(distinct v)` is refused with `sum(distinct) is not supported`. Aggregating a text column is refused: `sum(s)` fails with `sum of Utf8 is not supported`.

With `GROUP BY`, each group emits one row, and `HAVING` filters groups after aggregation:

```scala
show("select k, count(*) as n, sum(v) as total from t group by k order by k")
show("select k, count(*) as n from t group by k having count(*) > 1 order by k")
```

Output:

```text
Int32(1) Int64(2) Int64(30)
Int32(2) Int64(2) Int64(70)
Int32(3) Int64(2) Int64(110)
Int32(1) Int64(2)
Int32(2) Int64(2)
Int32(3) Int64(2)
```

Aggregates also run over partitions with `OVER`; see [Windows](#windows) for windowed `sum`, `count`, `avg`, `min`, and `max`.

## Text functions {#text}

Text functions take UTF-8 strings. The examples below reuse the table and `show` from [Windows](#windows).

`upper`/`lower` and the aliases `ucase`/`lcase`:

```scala
show("select upper(s), lower(s) from t order by id")
show("select ucase(s), lcase(s) from t order by id")
```

Output:

```text
Utf8(ALPHA) Utf8(alpha)
Utf8(BETA) Utf8(beta)
Utf8(GAMMA) Utf8(gamma)
Utf8(DELTA) Utf8(delta)
Utf8(AB) Utf8(ab)
Utf8(A-B-C) Utf8(a-b-c)
Utf8(ALPHA) Utf8(alpha)
Utf8(BETA) Utf8(beta)
Utf8(GAMMA) Utf8(gamma)
Utf8(DELTA) Utf8(delta)
Utf8(AB) Utf8(ab)
Utf8(A-B-C) Utf8(a-b-c)
```

`trim`, `ltrim`, and `rtrim` remove whitespace, or a character set when one is given:

```scala
show("select trim(s), ltrim(s), rtrim(s) from t order by id")
show("select trim('  ab '), ltrim('  ab ', ' a'), rtrim('ab  ', 'b ') from t order by id limit 1")
show("select trim(both 'a' from s) from t order by id")
```

Output:

```text
Utf8(alpha) Utf8(alpha) Utf8(alpha)
Utf8(beta) Utf8(beta) Utf8(beta)
Utf8(gamma) Utf8(gamma) Utf8(gamma)
Utf8(delta) Utf8(delta) Utf8(delta)
Utf8(ab) Utf8(ab) Utf8(ab)
Utf8(a-b-c) Utf8(a-b-c) Utf8(a-b-c)
Utf8(ab) Utf8(b ) Utf8(a)
Utf8(lph)
Utf8(bet)
Utf8(gamm)
Utf8(delt)
Utf8(b)
Utf8(-b-c)
```

`concat` joins its arguments, `concat_ws` joins with a separator, and `reverse` reverses a string:

```scala
show("select concat(s, '-', s) from t order by id")
show("select concat_ws('-', s, s) from t order by id")
show("select reverse(s) from t order by id")
```

Output:

```text
Utf8(alpha-alpha)
Utf8(beta-beta)
Utf8(gamma-gamma)
Utf8(delta-delta)
Utf8(ab-ab)
Utf8(a-b-c-a-b-c)
Utf8(alpha-alpha)
Utf8(beta-beta)
Utf8(gamma-gamma)
Utf8(delta-delta)
Utf8(ab-ab)
Utf8(a-b-c-a-b-c)
Utf8(ahpla)
Utf8(ateb)
Utf8(ammag)
Utf8(atled)
Utf8(ba)
Utf8(c-b-a)
```

`length`, `len`, `char_length`, and `character_length` count characters; Scarlet returns an `Int32` (DuckDB returns an `Int64`):

```scala
show("select length(s), len(s), char_length(s), character_length(s) from t order by id")
```

Output:

```text
Int32(5) Int32(5) Int32(5) Int32(5)
Int32(4) Int32(4) Int32(4) Int32(4)
Int32(5) Int32(5) Int32(5) Int32(5)
Int32(5) Int32(5) Int32(5) Int32(5)
Int32(2) Int32(2) Int32(2) Int32(2)
Int32(5) Int32(5) Int32(5) Int32(5)
```

`substring` takes a start and an optional length. The comma form is `substring(s, from[, len])` (also `substr`); the SQL form is `substring(s FROM from FOR len)`, and `FOR` may appear without `FROM`:

```scala
show("select substring(s, 2) from t order by id")
show("select substr(s, 1, 3) from t order by id")
show("select substring(s from 2 for 2) from t order by id")
show("select substring(s for 2) from t order by id limit 1")
```

Output:

```text
Utf8(lpha)
Utf8(eta)
Utf8(amma)
Utf8(elta)
Utf8(b)
Utf8(-b-c)
Utf8(alp)
Utf8(bet)
Utf8(gam)
Utf8(del)
Utf8(ab)
Utf8(a-b)
Utf8(lp)
Utf8(et)
Utf8(am)
Utf8(el)
Utf8(b)
Utf8(-b)
Utf8(al)
```

`substring(s, 2 for 2)` — a `FOR` without `FROM` in the comma form — is refused with `substring without FROM is not supported`.

`position(needle IN source)` is 1-based, and returns 0 when the needle is absent. `strpos(source, needle)` and `instr(source, needle)` take the arguments in the other order:

```scala
show("select position('a' in s) from t order by id")
show("select strpos(s, 'a') from t order by id")
show("select instr(s, 'a') from t order by id")
```

Output:

```text
Int32(1)
Int32(4)
Int32(2)
Int32(5)
Int32(1)
Int32(1)
Int32(1)
Int32(4)
Int32(2)
Int32(5)
Int32(1)
Int32(1)
Int32(1)
Int32(4)
Int32(2)
Int32(5)
Int32(1)
Int32(1)
```

The comma form `position('a', s)` is refused with `that function is not supported`.

`left`/`right` take `n` characters from an end; a negative `n` takes that many from the other end. `repeat` joins a string to itself `n` times; `repeat(s, 0)` is empty:

```scala
show("select left(s, 2), right(s, 1) from t order by id")
show("select repeat(s, 2) from t order by id")
show("select left(s, -1) from t order by id limit 1")
show("select repeat(s, 0) from t order by id limit 1")
```

Output:

```text
Utf8(al) Utf8(a)
Utf8(be) Utf8(a)
Utf8(ga) Utf8(a)
Utf8(de) Utf8(a)
Utf8(ab) Utf8(b)
Utf8(a-) Utf8(c)
Utf8(alphaalpha)
Utf8(betabeta)
Utf8(gammagamma)
Utf8(deltadelta)
Utf8(abab)
Utf8(a-b-ca-b-c)
Utf8(alph)
Utf8()
```

`contains`, `starts_with` (also `prefix`), and `ends_with` (also `suffix`) test for a substring:

```scala
show("select contains(s, 'a'), starts_with(s, 'a'), prefix(s, 'a') from t order by id")
show("select ends_with(s, 'a'), suffix(s, 'a') from t order by id")
```

Output:

```text
Bool(true) Bool(true) Bool(true)
Bool(true) Bool(false) Bool(false)
Bool(true) Bool(false) Bool(false)
Bool(true) Bool(false) Bool(false)
Bool(true) Bool(true) Bool(true)
Bool(true) Bool(true) Bool(true)
Bool(true) Bool(true)
Bool(true) Bool(true)
Bool(true) Bool(true)
Bool(true) Bool(true)
Bool(false) Bool(false)
Bool(false) Bool(false)
```

`lpad`/`rpad` pad to `n` characters with a fill string. The three-argument form is required; the two-argument form is refused with `that function is not supported`:

```scala
show("select lpad(s, 7, '*') from t order by id")
show("select rpad(s, 7, '*') from t order by id")
```

Output:

```text
Utf8(**alpha)
Utf8(***beta)
Utf8(**gamma)
Utf8(**delta)
Utf8(*****ab)
Utf8(**a-b-c)
Utf8(alpha**)
Utf8(beta***)
Utf8(gamma**)
Utf8(delta**)
Utf8(ab*****)
Utf8(a-b-c**)
```

`replace` substitutes every occurrence; `translate` maps characters one by one:

```scala
show("select replace(s, 'a', 'X') from t order by id")
show("select translate(s, 'ab', 'XY') from t order by id")
```

Output:

```text
Utf8(XlphX)
Utf8(betX)
Utf8(gXmmX)
Utf8(deltX)
Utf8(Xb)
Utf8(X-b-c)
Utf8(XlphX)
Utf8(YetX)
Utf8(gXmmX)
Utf8(deltX)
Utf8(XY)
Utf8(X-Y-c)
```

`split_part(s, delimiter, index)` returns the 1-based field; a negative index counts from the end:

```scala
show("select split_part(s, '-', 1), split_part(s, '-', 2) from t order by id")
show("select split_part(s, '-', -1) from t order by id")
```

Output:

```text
Utf8(alpha) Utf8()
Utf8(beta) Utf8()
Utf8(gamma) Utf8()
Utf8(delta) Utf8()
Utf8(ab) Utf8()
Utf8(a) Utf8(b)
Utf8(alpha)
Utf8(beta)
Utf8(gamma)
Utf8(delta)
Utf8(ab)
Utf8(c)
```

`ascii` returns the first character's code, or 0 for an empty string; `chr` takes an `Int32` code. `md5` returns the hex digest of a text argument:

```scala
show("select ascii(s), chr(97) from t order by id")
show("select md5(s) from t order by id")
```

Output:

```text
Int32(97) Utf8(a)
Int32(98) Utf8(a)
Int32(103) Utf8(a)
Int32(100) Utf8(a)
Int32(97) Utf8(a)
Int32(97) Utf8(a)
Utf8(2c1743a391305fbf367df8e4f069f9f9)
Utf8(987bcab01b929eb2c07877b224215c92)
Utf8(05b048d7242cb7b8b57cfa3b1d65ecea)
Utf8(63bcabf86a9a991864777c631c5b7617)
Utf8(187ef4436122d1cc2f40dc2b92f0eba0)
Utf8(7b193b3d33184464106f41ddf733783b)
```

`chr(v)` on an `Int64` column is refused with `chr of Int64 is not supported`; `md5(v)` is refused with `md5 of Int64 is not supported`.

The `||` operator concatenates text:

```scala
show("select s || '-' || s from t order by id")
```

Output:

```text
Utf8(alpha-alpha)
Utf8(beta-beta)
Utf8(gamma-gamma)
Utf8(delta-delta)
Utf8(ab-ab)
Utf8(a-b-c-a-b-c)
```

## Pattern matching {#patterns}

`regexp_matches(source, 'pattern')` returns whether the literal pattern matches anywhere in the source:

```scala
show("select regexp_matches(s, '^a') from t order by id")
show("select regexp_matches(s, '^[ab]$') from t order by id")
show("select regexp_matches(s, 'a') from t order by id")
```

Output:

```text
Bool(true)
Bool(false)
Bool(false)
Bool(false)
Bool(true)
Bool(true)
Bool(false)
Bool(false)
Bool(false)
Bool(false)
Bool(false)
Bool(false)
Bool(true)
Bool(true)
Bool(true)
Bool(true)
Bool(true)
Bool(true)
```

The pattern must be a literal string: `regexp_matches(s, 'a' || 'b')` is refused with `that SQL syntax is not supported`.

`regexp_replace` and `regexp_extract` are refused: `regexp_replace(s, 'a', 'X')` fails with `regexp_replace is not supported`, and `regexp_extract(s, 'a(.)')` fails with `regexp_extract is not supported`. DuckDB answers both; Scarlet does not.

## Functions {#functions}

This section lists common built-in functions. A statement naming an unknown function throws and names the function. Text arguments are UTF-8 unless a function says otherwise.

Aggregates (plain and windowed): `count(*)`, `count(col)`, `count(DISTINCT col)`, `sum(col)`, `avg(col)`, `min(col)`, `max(col)`. See [Aggregates](#aggregates) for plain aggregates and [Windows](#windows) for windowed ones.

Text: `upper`/`lower` (also `ucase`/`lcase`), `trim`/`ltrim`/`rtrim`, `concat(...)`, `concat_ws(sep, ...)`, `reverse`, `length` (also `len`, `char_length`, `character_length`), `substring(s, from[, for])` (also `substr`), `position(needle IN source)`, `strpos(source, needle)` (also `instr`), `left`/`right(s, n)`, `repeat(s, n)`, `contains`, `starts_with` (also `prefix`), `ends_with` (also `suffix`), `lpad`/`rpad(s, n, fill)`, `replace`, `translate`, `split_part(s, delimiter, index)`, `ascii`, `chr`, `md5`, and the `||` concatenation operator. See [Text functions](#text).

Numeric: `abs`, `greatest(...)`, `least(...)`, `round(x[, digits])`, `trunc(x[, places])`, `floor`, `ceil` (also `ceiling`), `sign`, `sqrt`, `ln`, `log` (base-10, or two-argument with a base), `log10`, `log2`, `cbrt`, `exp`, `power` (also `pow`), `pi()`, `mod(a, b)`.

Date and time: `date_trunc('minute', col)`, `extract(part from expr)` and `date_part('part', expr)` for `year`, `month`, `day`, `hour`, `minute`, `second`, `dow`, `doy`, `quarter`, `week`, `isodow`, `isoyear`, `dayname`, `monthname`, `date_diff('day'|'month'|'year', start, end)` (also `datediff`), `epoch` and `epoch_ms`, `to_timestamp`, `make_date(year, month, day)`, `last_day(date)`, `strftime(col, format)`.

Null handling: `coalesce(a, b, ...)`, `nullif(a, b)`, `ifnull(a, b)`, and `iif(condition, a, b)`.

Pattern matching: `regexp_matches(source, 'pattern')` with a literal pattern. `regexp_replace` and `regexp_extract` are refused. See [Pattern matching](#patterns).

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
