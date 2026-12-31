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
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlTotals:
  case class Spend(customer: Int, total: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    val tables = Map("orders" -> orders)

    val grouped = Sql.run(
      "select customer, sum(amount) as total from orders group by customer order by customer",
      tables,
    )
    grouped match
      case QueryResult.Rows(_) => grouped.as[Spend].foreach(spend => println(s"${spend.customer} ${spend.total}"))
      case QueryResult.Value(total, _) => println(total)

    Sql.run("select count(*) from orders", tables) match
      case QueryResult.Value(total, _) => println(s"count: $total")
      case QueryResult.Rows(_) => println("unexpected rows")
```

Output:

```text
1 55
2 100
3 5
count: Some(5)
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
import com.ewoodbury.scarlet.core.Cell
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
    case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.map(plain).mkString(" ")))
    case QueryResult.Value(value, _) => println(value)

def plain(cell: Cell): String =
  cell match
    case Cell.Int32(value) => value.toString
    case Cell.Int64(value) => value.toString
    case Cell.Float64(value) => value.toString
    case Cell.Float32(value) => value.toString
    case Cell.Bool(value) => value.toString
    case Cell.Utf8(value) => value
    case Cell.Date(days) => java.time.LocalDate.ofEpochDay(days.toLong).toString
    case Cell.Timestamp(micros) => java.time.Instant.ofEpochSecond(micros / 1_000_000, (micros % 1_000_000) * 1000).toString
    case Cell.Time(micros) => java.time.LocalTime.ofNanoOfDay(micros * 1000).toString
    case Cell.Decimal(_, scale, value) => new java.math.BigDecimal(java.math.BigInteger.valueOf(value), scale).toPlainString
    case Cell.WideDecimal(_, scale, value) => new java.math.BigDecimal(value, scale).toPlainString
    case Cell.Binary(value) => value.toString
    case Cell.Uuid(msb, lsb) => new java.util.UUID(msb, lsb).toString
    case Cell.Null => "Null"
```

`row_number()` numbers rows inside each partition, in `ORDER BY` order:

```scala
show("select k, v, row_number() over (partition by k order by v) as n from t order by k, v")
```

Output:

```text
1 10 1
1 20 2
2 30 1
2 40 2
3 50 1
3 60 2
```

`rank()` and `dense_rank()` rank by the `ORDER BY` keys; both are refused without one:

```scala
show("select v, rank() over (order by v) as r, dense_rank() over (order by v) as d from t order by v")
```

Output:

```text
10 1 1
20 2 2
30 3 3
40 4 4
50 5 5
60 6 6
```

`lag` and `lead` look at neighbouring rows in the partition; the default offset is 1 and the default value is NULL. A literal third argument replaces the default:

```scala
show("select k, v, lag(v) over (partition by k order by v) as prev, lead(v) over (partition by k order by v) as next from t order by k, v")
show("select k, v, lag(v, 1, 0) over (partition by k order by v) as prev from t order by k, v")
```

Output:

```text
1 10 Null 20
1 20 10 Null
2 30 Null 40
2 40 30 Null
3 50 Null 60
3 60 50 Null
1 10 0
1 20 10
2 30 0
2 40 30
3 50 0
3 60 50
```

`first_value` and `last_value` pick the frame's first and last rows. With no explicit frame, the frame runs from the partition start to the current row, so `last_value` is the current row:

```scala
show("select k, v, first_value(v) over (partition by k order by v) as f, last_value(v) over (partition by k order by v) as l from t order by k, v")
```

Output:

```text
1 10 10 10
1 20 10 20
2 30 30 30
2 40 30 40
3 50 50 50
3 60 50 60
```

`percent_rank` is `(rank - 1) / (count - 1)`, `cume_dist` is the share of rows at or before the current one, and `ntile(n)` splits the partition into `n` buckets:

```scala
show("select v, percent_rank() over (order by v) as p, cume_dist() over (order by v) as c, ntile(2) over (order by v) as n from t order by v")
```

Output:

```text
10 0.0 0.16666666666666666 1
20 0.2 0.3333333333333333 1
30 0.4 0.5 1
40 0.6 0.6666666666666666 2
50 0.8 0.8333333333333334 2
60 1.0 1.0 2
```

`nth_value(col, n)` picks the n-th row of the frame; it is NULL when the frame has fewer than `n` rows. An explicit frame names its bounds with `UNBOUNDED PRECEDING`/`FOLLOWING`, `CURRENT ROW`, or `N PRECEDING`/`FOLLOWING`, in `ROWS` or `RANGE`:

```scala
show("select k, v, nth_value(v, 2) over (partition by k order by v rows between unbounded preceding and current row) as n from t order by k, v")
show("select k, v, sum(v) over (partition by k order by v rows between 1 preceding and 1 following) as s from t order by k, v")
```

Output:

```text
1 10 Null
1 20 20
2 30 Null
2 40 40
3 50 Null
3 60 60
1 10 30
1 20 30
2 30 70
2 40 70
3 50 110
3 60 110
```

Aggregates windowed over a partition repeat the partition total on every row. With an `ORDER BY`, the default frame runs from the partition start to the current row, peers included:

```scala
show("select k, v, sum(v) over (partition by k) as s from t order by k, v")
show("select k, v, avg(v) over (partition by k order by v rows between 1 preceding and current row) as a from t order by k, v")
```

Output:

```text
1 10 30
1 20 30
2 30 70
2 40 70
3 50 110
3 60 110
1 10 10.0
1 20 15.0
2 30 30.0
2 40 35.0
3 50 50.0
3 60 55.0
```

A named window is defined once with `WINDOW w AS (...)` and reused with `OVER w`:

```scala
show("select k, v, sum(v) over w as s from t window w as (partition by k) order by k, v")
```

Output:

```text
1 10 30
1 20 30
2 30 70
2 40 70
3 50 110
3 60 110
```

```scala source=examples/SqlWindows.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlWindows:
  case class Ranked(customer: Int, amount: Long, n: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )

    val result = Sql.run(
      "select customer, amount, row_number() over (partition by customer order by amount) as n from orders",
      Map("orders" -> orders),
    )
    result match
      case QueryResult.Rows(_) => result.as[Ranked].foreach(rank => println(s"${rank.customer} ${rank.amount} ${rank.n}"))
      case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
1 15 1
1 40 2
2 20 1
2 80 2
3 5 1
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
35.0
a-b-c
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
1 2 30
2 2 70
3 2 110
1 2
2 2
3 2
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
ALPHA alpha
BETA beta
GAMMA gamma
DELTA delta
AB ab
A-B-C a-b-c
ALPHA alpha
BETA beta
GAMMA gamma
DELTA delta
AB ab
A-B-C a-b-c
```

`trim`, `ltrim`, and `rtrim` remove whitespace, or a character set when one is given:

```scala
show("select trim(s), ltrim(s), rtrim(s) from t order by id")
show("select trim('  ab '), ltrim('  ab ', ' a'), rtrim('ab  ', 'b ') from t order by id limit 1")
show("select trim(both 'a' from s) from t order by id")
```

Output:

```text
alpha alpha alpha
beta beta beta
gamma gamma gamma
delta delta delta
ab ab ab
a-b-c a-b-c a-b-c
ab b  a
lph
bet
gamm
delt
b
-b-c
```

`concat` joins its arguments, `concat_ws` joins with a separator, and `reverse` reverses a string:

```scala
show("select concat(s, '-', s) from t order by id")
show("select concat_ws('-', s, s) from t order by id")
show("select reverse(s) from t order by id")
```

Output:

```text
alpha-alpha
beta-beta
gamma-gamma
delta-delta
ab-ab
a-b-c-a-b-c
alpha-alpha
beta-beta
gamma-gamma
delta-delta
ab-ab
a-b-c-a-b-c
ahpla
ateb
ammag
atled
ba
c-b-a
```

`length`, `len`, `char_length`, and `character_length` count characters; Scarlet returns an `Int32` (DuckDB returns an `Int64`):

```scala
show("select length(s), len(s), char_length(s), character_length(s) from t order by id")
```

Output:

```text
5 5 5 5
4 4 4 4
5 5 5 5
5 5 5 5
2 2 2 2
5 5 5 5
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
lpha
eta
amma
elta
b
-b-c
alp
bet
gam
del
ab
a-b
lp
et
am
el
b
-b
al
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
1
4
2
5
1
1
1
4
2
5
1
1
1
4
2
5
1
1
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
al a
be a
ga a
de a
ab b
a- c
alphaalpha
betabeta
gammagamma
deltadelta
abab
a-b-ca-b-c
alph

```

`contains`, `starts_with` (also `prefix`), and `ends_with` (also `suffix`) test for a substring:

```scala
show("select contains(s, 'a'), starts_with(s, 'a'), prefix(s, 'a') from t order by id")
show("select ends_with(s, 'a'), suffix(s, 'a') from t order by id")
```

Output:

```text
true true true
true false false
true false false
true false false
true true true
true true true
true true
true true
true true
true true
false false
false false
```

`lpad`/`rpad` pad to `n` characters with a fill string. The three-argument form is required; the two-argument form is refused with `that function is not supported`:

```scala
show("select lpad(s, 7, '*') from t order by id")
show("select rpad(s, 7, '*') from t order by id")
```

Output:

```text
**alpha
***beta
**gamma
**delta
*****ab
**a-b-c
alpha**
beta***
gamma**
delta**
ab*****
a-b-c**
```

`replace` substitutes every occurrence; `translate` maps characters one by one:

```scala
show("select replace(s, 'a', 'X') from t order by id")
show("select translate(s, 'ab', 'XY') from t order by id")
```

Output:

```text
XlphX
betX
gXmmX
deltX
Xb
X-b-c
XlphX
YetX
gXmmX
deltX
XY
X-Y-c
```

`split_part(s, delimiter, index)` returns the 1-based field; a negative index counts from the end:

```scala
show("select split_part(s, '-', 1), split_part(s, '-', 2) from t order by id")
show("select split_part(s, '-', -1) from t order by id")
```

Output:

```text
alpha 
beta 
gamma 
delta 
ab 
a b
alpha
beta
gamma
delta
ab
c
```

`ascii` returns the first character's code, or 0 for an empty string; `chr` takes an `Int32` code. `md5` returns the hex digest of a text argument:

```scala
show("select ascii(s), chr(97) from t order by id")
show("select md5(s) from t order by id")
```

Output:

```text
97 a
98 a
103 a
100 a
97 a
97 a
2c1743a391305fbf367df8e4f069f9f9
987bcab01b929eb2c07877b224215c92
05b048d7242cb7b8b57cfa3b1d65ecea
63bcabf86a9a991864777c631c5b7617
187ef4436122d1cc2f40dc2b92f0eba0
7b193b3d33184464106f41ddf733783b
```

`chr(v)` on an `Int64` column is refused with `chr of Int64 is not supported`; `md5(v)` is refused with `md5 of Int64 is not supported`.

The `||` operator concatenates text:

```scala
show("select s || '-' || s from t order by id")
```

Output:

```text
alpha-alpha
beta-beta
gamma-gamma
delta-delta
ab-ab
a-b-c-a-b-c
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
true
false
false
false
true
true
false
false
false
false
false
false
true
true
true
true
true
true
```

The pattern must be a literal string: `regexp_matches(s, 'a' || 'b')` is refused with `that SQL syntax is not supported`.

`regexp_replace` and `regexp_extract` are refused: `regexp_replace(s, 'a', 'X')` fails with `regexp_replace is not supported`, and `regexp_extract(s, 'a(.)')` fails with `regexp_extract is not supported`. DuckDB answers both; Scarlet does not.

## Joins {#joins}

The examples below use `customers` (ids 1–4: ada, grace, linus, nobody) and
`orders` (amounts 40, 15, 20, 80, 5). Customer 4 has no orders. Results
are shown as Scarlet prints a row's cells; the same examples were run
against DuckDB 2.0.1.0, which agrees except where noted. See the
[Joins](joins.html) page for join semantics and null-key rules.

- Inner: `... join ... on` (also `inner join`) keeps only matched rows:
  `select c.id, o.amount from customers c join orders o on o.customer = c.id`
  gives `(1, 15), (1, 40), (2, 20), (2, 80), (3, 5)`.
- Left: `left join` (also `left outer join`) keeps every left row, with
  `Null` for the right columns when unmatched: the same query with
  `left join` adds `(4, Null)`.
- Right: `right join` (also `right outer join`) keeps every right row,
  with `Null` for the left columns when unmatched. On this data every
  order matches, so it gives the same five rows as the inner join.
- Full: `full join` (also `full outer join`) keeps unmatched rows from
  both sides: here `(1, 15), (1, 40), (2, 20), (2, 80), (3, 5), (4, Null)`.

Refusals: `cross join` is refused — `ScarletUnsupportedFailure: JOIN is
not supported` (DuckDB accepts it). `natural join` is refused with the
same error. `semi join` and `apply` do not parse: a
`ScarletUserFailure` naming the unexpected token.

## `SELECT DISTINCT` {#distinct}

`select distinct customer from orders order by customer` gives
`Int32(1)`, `Int32(2)`, `Int32(3)` — one row per distinct value, in the
given order.

## Set operations {#set-operations}

`UNION`, `UNION ALL`, `INTERSECT`, and `EXCEPT`, each with an `ALL`
form. The plain forms remove duplicates; the `ALL` forms keep them.
Both sides must have the same number of columns.

- `union` (distinct): `select amount from orders union select amount
  from orders order by amount` gives `5, 15, 20, 40, 80`.
- `union all`: the same with `union all` gives each amount twice:
  `5, 5, 15, 15, 20, 20, 40, 40, 80, 80`.
- `intersect`: `select amount from orders intersect select amount from
  orders where amount > 10 order by amount` gives `15, 20, 40, 80`.
- `except`: the same with `except` gives `5`.
- `intersect all` / `except all` keep multiplicity: `intersect all` of
  the two sides above gives `5, 15, 20, 40, 80` (each side has each
  amount once); `except all` of a table against itself gives no rows.

Refusal: mismatched column counts throw `ScarletUserFailure: union
columns disagree`.

## Subqueries {#subqueries}

- Scalar: a subquery returning one value, used as an expression —
  `select (select max(amount) from orders) from customers limit 1` gives
  `Int64(80)`.
- `IN`: `select customer from orders where amount in (select amount
  from orders where amount > 30) order by customer, amount` gives
  `Int32(1)`, `Int32(2)`.
- `NOT IN`: the same with `not in` gives `Int32(1)`, `Int32(2)`,
  `Int32(3)` (the amounts 15, 20, and 5).
- `EXISTS`: `select customer from orders o where exists (select * from
  customers c where c.id = o.customer) order by customer, amount` gives
  one row per order: `1, 1, 2, 2, 3`.

## `WITH` {#with}

A named query, referenced by name in the main query:

```text
with big as (select customer, amount from orders where amount > 30)
select customer, amount from big order by amount
```

gives `(1, 40)` and `(2, 80)`.

Recursive `WITH` is refused at current main: both
`with recursive fib(n, a, b) as (select 0, 0, 1 union all select n + 1,
b, a + b from fib where n < 5)` and the form without a column list fail
with `ScarletUnsupportedFailure: that SQL syntax is not supported`. A
recursive body over plain `union` (not `union all`) is refused with
`a recursive with must be union all`, and two recursive names with
`a recursive with has one name`. DuckDB runs the first form and gives
the Fibonacci rows `0, 1, 1, 2, 3, 5`.

```scala source=examples/SqlJoinsSetsSubqueries.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlJoinsSetsSubqueries:
  case class Joined(id: Int, amount: Option[Long])
  case class Customer(customer: Int)
  case class Amount(amount: Long)
  case class CustomerAmount(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val customers = Dataset.fromColumns(
      Vector(
        Column.int32("id", Array(1, 2, 3, 4)),
        Column.utf8("name", Array("ada", "grace", "linus", "nobody")),
      ),
    )
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    val tables = Map("customers" -> customers, "orders" -> orders)

    def joined(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[Joined].foreach(j => println(s"${j.id} ${j.amount.getOrElse("Null")}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def customersOnly(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[Customer].foreach(c => println(c.customer))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def amounts(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[Amount].foreach(a => println(a.amount))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def customerAmounts(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[CustomerAmount].foreach(c => println(s"${c.customer} ${c.amount}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    joined("select c.id, o.amount from customers c join orders o on o.customer = c.id order by c.id, o.amount")
    joined("select c.id, o.amount from customers c left join orders o on o.customer = c.id order by c.id, o.amount")
    customersOnly("select distinct customer from orders order by customer")
    amounts("select amount from orders union select amount from orders order by amount")
    customersOnly("select customer from orders where amount in (select amount from orders where amount > 30) order by customer, amount")
    customersOnly("select customer from orders o where exists (select * from customers c where c.id = o.customer) order by customer, amount")
    customerAmounts("with big as (select customer, amount from orders where amount > 30) select customer, amount from big order by amount")
```

Output:

```text
1 15
1 40
2 20
2 80
3 5
1 15
1 40
2 20
2 80
3 5
4 Null
1
2
3
5
15
20
40
80
1
2
1
1
2
2
3
1 40
2 80
```

## Nested columns {#nested}

A struct, list or map column can be read and written, so a Parquet file that holds one can be queried directly. A struct field is reached by name with `p.x`, or by bracket, `p['x']`; a list element is reached by a 1-based index, `l[1]`, with negative indexes counting from the end, so `l[-1]` is the last element; a map value is reached by key, `m['k']`. An index or key that is not present, and any step through a null, gives `Null`, not an error. The whole value can also be selected, and a `where` on a field inside a struct works as it would on a plain column.

`len` and `cardinality` give the size of a list or a map; `len` of a map and `cardinality` of a struct are refused. `list_contains` tests a list for a value. `unnest` in the select list expands a list, one row per element, and in `FROM` it produces a column of its own; an empty or null list produces no rows from that position.

A null list, an empty list, and a list that contains a null stay different values, as do a null map and an empty map. What a nested value cannot do yet: compare whole values (`l = l` is refused), group or sort by a whole struct, list or map, or use one as a join key. Build a nested value in SQL, lambdas over lists, and unions are not supported either.

The example below writes four rows to Parquet and reads them back, so the nested columns arrive through the file the way they would from any other source:

```scala source=examples/SqlNested.scala
import java.nio.file.Files

import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{Cell, ColumnField, ColumnKind, Row}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlNested:
  case class Point(id: Long, x: Option[Int], y: Option[String])
  case class Indexed(id: Long, first: Option[Long], second: Option[Long], last: Option[Long], zero: Option[Long], past: Option[Long])
  case class Keyed(id: Long, k: Option[Long], missing: Option[Long])
  case class Sized(id: Long, n: Option[Long], c: Option[Long])
  case class MapSized(id: Long, n: Option[Long])
  case class Has(id: Long, has: Option[Boolean])
  case class Unnested(id: Long, v: Option[Long])
  case class Shadowed(id: Long, x: Option[Int])

  def plain[T](value: Option[T]): String = value match
    case Some(v) => String.valueOf(v)
    case None => "Null"

  def main(args: Array[String]): Unit =
    val point = ColumnKind.Struct(
      Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
    )
    val fields = Vector(
      ColumnField("id", ColumnKind.Int64),
      ColumnField("p", point),
      ColumnField("l", ColumnKind.List(ColumnKind.Int64)),
      ColumnField("m", ColumnKind.Map(ColumnKind.Utf8, ColumnKind.Int64)),
    )
    def row(id: Long, p: Cell, l: Cell, m: Cell): Row = Row(fields, Vector(Cell.Int64(id), p, l, m))
    def pt(x: Int, y: String): Cell =
      Cell.Struct(
        Row(
          Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
          Vector(Cell.Int32(x), Cell.Utf8(y)),
        ),
      )
    val path = Files.createTempFile("nested", ".parquet")
    try
      ParquetWriter.write(
        Dataset.from(
          Vector(
            row(
              1L,
              pt(10, "a"),
              Cell.List(Vector(Cell.Int64(5L), Cell.Int64(7L), Cell.Null)),
              Cell.Map(Vector(Cell.Utf8("k") -> Cell.Int64(42L))),
            ),
            row(2L, pt(20, "b"), Cell.List(Vector.empty), Cell.Map(Vector.empty)),
            row(3L, Cell.Null, Cell.Null, Cell.Null),
            row(
              4L,
              pt(40, "d"),
              Cell.List(Vector(Cell.Int64(9L))),
              Cell.Map(Vector(Cell.Utf8("k") -> Cell.Null)),
            ),
          ),
        ),
        path,
      )
      val tables = Map("t" -> Dataset.fromSource(ParquetReader.source(path)))

      def points(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Point].foreach(p => println(s"${p.id} ${plain(p.x)} ${plain(p.y)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def indexed(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) =>
            result.as[Indexed].foreach(r =>
              println(s"${r.id} ${plain(r.first)} ${plain(r.second)} ${plain(r.last)} ${plain(r.zero)} ${plain(r.past)}"),
            )
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def keyed(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Keyed].foreach(k => println(s"${k.id} ${plain(k.k)} ${plain(k.missing)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def sized(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Sized].foreach(s => println(s"${s.id} ${plain(s.n)} ${plain(s.c)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def mapSized(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[MapSized].foreach(s => println(s"${s.id} ${plain(s.n)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def has(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Has].foreach(h => println(s"${h.id} ${plain(h.has)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def unnested(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Unnested].foreach(u => println(s"${u.id} ${plain(u.v)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def shadowed(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Shadowed].foreach(s => println(s"${s.id} ${plain(s.x)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      points("select id, p.x, p.y from t order by id")
      indexed("select id, l[1] as first, l[2] as second, l[-1] as last, l[0] as zero, l[99] as past from t order by id")
      keyed("select id, m['k'] as k, m['missing'] as missing from t order by id")
      sized("select id, len(l) as n, cardinality(l) as c from t order by id")
      mapSized("select id, cardinality(m) as n from t order by id")
      has("select id, list_contains(l, 7) as has from t order by id")
      unnested("select id, unnest(l) as v from t order by id")
      shadowed("select id, a.p.x from t a order by id")
    finally Files.deleteIfExists(path)
```

Output:

```text
1 10 a
2 20 b
3 Null Null
4 40 d
1 5 7 Null Null Null
2 Null Null Null Null Null
3 Null Null Null Null Null
4 9 Null 9 Null Null
1 42 Null
2 Null Null
3 Null Null
4 Null Null
1 3 3
2 0 0
3 Null Null
4 1 1
1 1
2 0
3 Null
4 1
1 true
2 false
3 Null
4 false
1 5
1 7
1 Null
4 9
1 10
2 20
3 Null
4 40
```

## CASE {#case}

A searched `CASE` tests conditions in order and takes the first `THEN` whose condition is true; a simple `CASE` compares its switch value against each `WHEN` value. The examples below reuse the table and `show` from [Windows](#windows):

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

Aggregates (plain and windowed): `count(*)`, `count(col)`, `count(DISTINCT col)`, `sum(col)`, `avg(col)`, `min(col)`, `max(col)`. See [Aggregates](#aggregates) for plain aggregates and [Windows](#windows) for windowed ones.

Text: `upper`/`lower` (also `ucase`/`lcase`), `trim`/`ltrim`/`rtrim`, `concat(...)`, `concat_ws(sep, ...)`, `reverse`, `length` (also `len`, `char_length`, `character_length`), `substring(s, from[, for])` (also `substr`), `position(needle IN source)`, `strpos(source, needle)` (also `instr`), `left`/`right(s, n)`, `repeat(s, n)`, `contains`, `starts_with` (also `prefix`), `ends_with` (also `suffix`), `lpad`/`rpad(s, n, fill)`, `replace`, `translate`, `split_part(s, delimiter, index)`, `ascii`, `chr`, `md5`, and the `||` concatenation operator. See [Text functions](#text).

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
  case class LongValue(v: Long)
  case class DecimalValue(v: scala.math.BigDecimal)
  case class InstantValue(v: java.time.Instant)
  case class IntValue(v: Int)
  case class TextValue(v: String)

  def main(args: Array[String]): Unit =
    val t = Dataset.fromColumns(
      Vector(
        Column.int64("x", Array(-7L)),
        Column.int64("y", Array(2L)),
        Column.date("d", Array(20818)),
        Column.timestamp("ts", Array(1798727415000000L)),
      ),
    )

    def longs(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[LongValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def decimals(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[DecimalValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def instants(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[InstantValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def ints(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[IntValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def texts(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[TextValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    longs("select abs(x) as v from t")
    longs("select greatest(x, y, 0) as v from t")
    decimals("select round(2.567, 2) as v from t")
    instants("select date_trunc('minute', ts) as v from t")
    ints("select extract(year from ts) as v from t")
    longs("select coalesce(null, y, 99) as v from t")
    texts("select iif(x < 0, 'neg', 'non-neg') as v from t")
```

Output:

```text
7
2
2.57
2026-12-31T14:30:00Z
2026
2
neg
```

Pattern matching: `regexp_matches(source, 'pattern')` with a literal pattern. `regexp_replace` and `regexp_extract` are refused. See [Pattern matching](#patterns).

## Parameters and prepared queries {#params}

`Sql.prepare` parses a statement once. `PreparedQuery.run` binds `?` placeholders from `SqlParam` values in index order; a bound value is compared as data, never parsed as SQL. `?2` fixes a placeholder to an index. Mixing `?` and `?n` fails at prepare time.

```scala source=examples/SqlParams.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{PreparedQuery, QueryResult, SqlParam}

object SqlParams:
  case class Ordered(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(Vector(
      Column.int32("customer", Array(1, 1, 2, 2, 3)),
      Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
    ))
    val prepared = PreparedQuery.prepare("select customer, amount from orders where amount > ? order by amount")
    val result = prepared.run(Map("orders" -> orders), Seq(SqlParam.Int(19)), com.ewoodbury.scarlet.core.QueryOptions.default)
    result match
      case QueryResult.Rows(_) => result.as[Ordered].foreach(o => println(s"${o.customer} ${o.amount}"))
      case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
2 20
1 40
2 80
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
