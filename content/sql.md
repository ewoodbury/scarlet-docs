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
    val queries = List(
      "select c.id, o.amount from customers c join orders o on o.customer = c.id order by c.id, o.amount",
      "select c.id, o.amount from customers c left join orders o on o.customer = c.id order by c.id, o.amount",
      "select distinct customer from orders order by customer",
      "select amount from orders union select amount from orders order by amount",
      "select customer from orders where amount in (select amount from orders where amount > 30) order by customer, amount",
      "select customer from orders o where exists (select * from customers c where c.id = o.customer) order by customer, amount",
      "with big as (select customer, amount from orders where amount > 30) select customer, amount from big order by amount",
    )
    for query <- queries do
      Sql.run(query, tables) match
        case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
        case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
Int32(1) Int64(15)
Int32(1) Int64(40)
Int32(2) Int64(20)
Int32(2) Int64(80)
Int32(3) Int64(5)
Int32(1) Int64(15)
Int32(1) Int64(40)
Int32(2) Int64(20)
Int32(2) Int64(80)
Int32(3) Int64(5)
Int32(4) Null
Int32(1)
Int32(2)
Int32(3)
Int64(5)
Int64(15)
Int64(20)
Int64(40)
Int64(80)
Int32(1)
Int32(2)
Int32(1)
Int32(1)
Int32(2)
Int32(2)
Int32(3)
Int32(1) Int64(40)
Int32(2) Int64(80)
```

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
