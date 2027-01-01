# SQL language

Everything a statement can contain in Scarlet 0.1, and what it refuses. Each form on this page was run. Names and results follow DuckDB, except where the page says so.

To run a statement, see [Running SQL](api-sql.html). To learn by example, see [Ask questions with SQL](queries.html).

## Statement {#statement}

```sql
[WITH [RECURSIVE] name [(columns)] AS (select), ...]
SELECT [DISTINCT] * | expression [AS alias], ...
FROM table [alias] [join ...]
WHERE condition
GROUP BY key, ...
HAVING condition
WINDOW name AS (window)
ORDER BY expression [ASC | DESC] [NULLS FIRST | NULLS LAST], ...
LIMIT n OFFSET m
```

- `FROM` is required.
- Names: letters of any case. Do not use double quotes around table or column names.
- An alias from the `SELECT` list can be used in `GROUP BY` and `ORDER BY`. It cannot be used in `WHERE` or `HAVING`: repeat the expression, or use a `WITH` step.
- `GROUP BY 1` and `ORDER BY 1` mean the first item of the `SELECT` list.
- Comments: `/* … */` anywhere, and `--` up to the end of the line.

## Tables and joins {#joins}

| Form | Notes |
| --- | --- |
| `FROM t`, `FROM t a`, `FROM t AS a` | `t` is a key of the map |
| `FROM (select …) a` | The alias is required |
| `FROM (VALUES (1, 'a'), (2, 'b')) v(x, y)` | Two rows or more |
| `a JOIN b ON …`, `INNER JOIN` | Any condition. Equality in it makes the join fast. |
| `LEFT JOIN`, `RIGHT JOIN`, `FULL JOIN` | `ON` needs an equality. Other conditions can name one side only. |
| `CROSS JOIN`, `FROM a, b` | `WHERE a.x = b.y` joins on it |
| `FROM a, LATERAL (select … where b.x = a.x) l` | One equality with the outer row |
| `FROM a, unnest(a.list) u(x)` | One row for each element. See [Nested values](#nested). |

- Join keys: `Int32`, `Int64`, `Decimal`, `Utf8`, `Date`, `Timestamp`, `Time`, `Uuid`, `Binary`, and expressions that give them, such as `a.year = b.year + 1`.
- A null key matches nothing.
- An inner join without any equality compares every pair of rows. Keep one side small.
- If two output columns have the same name, the second gets a number: `id`, `id2`. Use aliases.

## Conditions {#conditions}

| Form | Notes |
| --- | --- |
| `=`, `<>`, `!=`, `<`, `<=`, `>`, `>=` | |
| `AND`, `OR`, `NOT`, a `BOOLEAN` column alone | |
| `x BETWEEN a AND b` | Includes both ends |
| `x IN (1, 2)`, `x NOT IN (1, 2)`, `(x, y) IN ((1, 2))` | |
| `x IS NULL`, `x IS NOT NULL` | |
| `x LIKE 'a%'`, `NOT LIKE`, `ILIKE` | `%` is any text, `_` is one character. `ILIKE` ignores case. |
| `regexp_matches(x, '^a')` | The pattern is a literal |
| `x IN (select …)`, `NOT IN (select …)` | One column |
| `EXISTS (select …)`, `NOT EXISTS` | |
| `x > (select avg(y) from …)` | More than one row is an error |

- A subquery can use columns of the outer row in equalities: `where o.customer = c.name`.
- `x NOT IN (…)` keeps no row if the list has a null, as in every SQL database. Use `NOT EXISTS`.
- Text next to a date column is read as a date: `day >= '2026-12-01'`.
- `NaN` equals itself and is larger than every other number.

## Operators {#operators}

| Operator | Result |
| --- | --- |
| `+`, `-`, `*` on whole numbers | The larger of the two kinds. Overflow is an error. |
| `+`, `-`, `*` with a decimal | A decimal. A `DOUBLE` on one side gives a `DOUBLE`. |
| `/` | Always a `DOUBLE`: `7 / 2` is `3.5`. Dividing by 0 gives infinity or `NaN`. |
| `//` | Whole numbers only: `7 // 2` is `3`. Dividing by 0 is an error. |
| `%`, `mod(a, b)` | The remainder, with the sign of `a`. Dividing by 0 is an error. |
| `date + 1`, `date - 1` | A date, in days |
| `date - date` | Days, as a `BIGINT` |
| `x::type` | The same as `CAST` |

`a || b` joins two texts. A null on one side gives null.

## Literals {#literals}

`42`, `1.5` (a decimal), `'text'`, `TRUE`, `FALSE`, `NULL`, `DATE '2026-12-31'`, `TIMESTAMP '2026-12-31 10:00:00'`, `?`.

`DATE '2026-01-31' + INTERVAL '1' MONTH` works on a literal. An interval next to a column is refused.

## Aggregates {#aggregates}

| Function | Takes | Gives |
| --- | --- | --- |
| `count(*)`, `count(x)` | Any but `BOOLEAN` | `BIGINT`. `count(x)` skips nulls. |
| `count(DISTINCT x)` | Whole numbers, decimals, text, dates, timestamps | `BIGINT` |
| `sum(x)` | Numbers | `BIGINT`, `DOUBLE`, or `DECIMAL(38, s)`. Overflow is an error. |
| `avg(x)` | Numbers | `DOUBLE` |
| `min(x)`, `max(x)` | Numbers, text, dates, timestamps | The kind of `x` |
| `stddev(x)`, `stddev_samp`, `stddev_pop` | Numbers | `DOUBLE` |
| `variance(x)`, `var_samp`, `var_pop` | Numbers | `DOUBLE` |
| `grouping(key)` | A key of a grouping set | 0, or 1 when the row is a total over that key |

- `count(*) FILTER (WHERE …)` and `sum(CASE WHEN … THEN x ELSE 0 END)` both work.
- Nulls are skipped. An aggregate of no values is null, and a count is 0. `stddev` and `variance` of one value are null.

## Groups {#groups}

- Keys: whole numbers, decimals, text, dates, timestamps, and expressions that give them.
- `DOUBLE`, `REAL` and `BOOLEAN` keys are refused. Use `CAST(x AS INTEGER)` for a number, and `CASE WHEN b THEN 1 ELSE 0 END` for a boolean.
- All nulls are one group.
- `GROUP BY ROLLUP (a, b)`, `CUBE (a, b)` and `GROUPING SETS ((a), (b))` work.

## Windows {#windows}

`function OVER ([PARTITION BY …] [ORDER BY …] [frame])`, or `OVER w` with `WINDOW w AS (…)`.

| Function | Notes |
| --- | --- |
| `row_number()`, `rank()`, `dense_rank()`, `ntile(n)`, `percent_rank()`, `cume_dist()` | Use them with `ORDER BY` |
| `sum`, `avg`, `min`, `max`, `count` | Without `ORDER BY`: the whole partition. With it: up to this row, and rows equal to it. |
| `lag(x [, n [, default]])`, `lead(…)` | `n` and `default` are literals |
| `first_value(x)`, `last_value(x)`, `nth_value(x, n)` | They look at the frame |

- Frames: `ROWS BETWEEN a AND b`, and `RANGE` with one numeric key. `a` and `b` are `UNBOUNDED PRECEDING`, `n PRECEDING`, `CURRENT ROW`, `n FOLLOWING` or `UNBOUNDED FOLLOWING`.
- `IGNORE NULLS` goes inside the brackets: `lag(x IGNORE NULLS) OVER (…)`.
- `PARTITION BY` takes any kind but `BOOLEAN`, structs, lists and maps.
- A window function can use an aggregate: `rank() OVER (ORDER BY sum(amount) DESC)`.
- To filter on a window, put it in a `WITH` step.

## Combining results {#set-operations}

`UNION`, `UNION ALL`, `INTERSECT`, `INTERSECT ALL`, `EXCEPT`, `EXCEPT ALL`.

Columns match by position, and names come from the first part. Two nulls are equal here. `ORDER BY` and `LIMIT` at the end apply to the whole.

`WITH RECURSIVE` takes one name and `UNION ALL`:

```sql
with recursive n(x) as (
  select id from seed
  union all
  select x + 1 from n where x < 10
)
select x from n
```

## Order {#order}

- Without `ORDER BY`, rows can come in any order.
- Nulls come last, both ascending and descending, unless you write `NULLS FIRST`.
- Text is ordered by its characters, not by the rules of a language.
- `REAL` columns, structs, lists and maps cannot be sorted.
- To sort by a long expression, give it a name in the `SELECT` list and sort by the name.

## CASE and nulls {#case}

| Form | Notes |
| --- | --- |
| `CASE WHEN c THEN a … ELSE b END` | Without `ELSE`, the rest is null |
| `CASE x WHEN 1 THEN a … ELSE b END` | |
| `coalesce(a, b, …)`, `ifnull(a, b)` | The first that is not null |
| `nullif(a, b)` | Null when they are equal |
| `greatest(a, …)`, `least(a, …)` | |

All branches must have kinds that go together, such as two numbers.

## Casts {#cast}

`CAST(x AS type)` fails when a value does not fit. `TRY_CAST` gives null.

| From | To |
| --- | --- |
| `INTEGER`, `BIGINT` | `INTEGER`, `BIGINT`, `REAL`, `DOUBLE`, `DECIMAL(p, s)`, `VARCHAR` |
| `REAL`, `DOUBLE` | `INTEGER`, `BIGINT` (rounds, and a half goes to the even number), `REAL`, `DOUBLE`, `DECIMAL(p, s)` |
| `DECIMAL` | `INTEGER`, `BIGINT` (rounds, and a half goes away from zero), `DOUBLE`, `DECIMAL(p, s)`, `VARCHAR` |
| `VARCHAR` | `INTEGER`, `BIGINT`, `REAL`, `DOUBLE`, `DECIMAL(p, s)`, `BOOLEAN`, `DATE`, `TIMESTAMP` |
| `DATE` | `TIMESTAMP`, `VARCHAR` |
| `TIMESTAMP` | `DATE`, `VARCHAR` |
| `BOOLEAN` | `VARCHAR` |

Write `VARCHAR` without a length. `DECIMAL` needs a precision of 18 or less, and a scale.

## Number functions {#numeric-functions}

`abs`, `ceil` and `ceiling`, `floor`, `round(x [, digits])`, `trunc(x [, digits])`, `sign`, `sqrt`, `cbrt`, `exp`, `ln`, `log` and `log10` (base 10), `log(base, x)`, `log2`, `power` and `pow`, `mod`, `pi()`, `greatest`, `least`.

`ceil`, `floor`, `round` and `trunc` of a decimal give a decimal.

## Text functions {#text}

| Function | Example | Result |
| --- | --- | --- |
| `upper(s)`, `lower(s)` | `upper('ada')` | `ADA` |
| `length(s)`, `char_length(s)` | `length('ada')` | `3` |
| `trim(s)`, `ltrim(s)`, `rtrim(s)` | `trim(both 'x' from 'xax')` | `a` |
| `substring(s, from [, for])`, `substr`, `substring(s from 2 for 2)` | `substring('ada', 2, 2)` | `da` |
| `left(s, n)`, `right(s, n)` | `left('ada', 1)` | `a` |
| `position(x in s)`, `strpos(s, x)`, `instr(s, x)` | `strpos('ada', 'd')` | `2`, or `0` when missing |
| `replace(s, from, to)`, `translate(s, from, to)` | `replace('ada', 'a', 'b')` | `bdb` |
| `split_part(s, separator, n)` | `split_part('a-b', '-', 2)` | `b` |
| `concat(a, …)`, `concat_ws(separator, a, …)` | `concat_ws('-', 'a', null, 'b')` | `a-b`. Nulls are skipped. |
| `lpad(s, n, fill)`, `rpad(s, n, fill)` | `lpad('7', 3, '0')` | `007` |
| `repeat(s, n)`, `reverse(s)` | `reverse('abc')` | `cba` |
| `starts_with(s, x)`, `ends_with(s, x)`, `contains(s, x)` | `contains('ada', 'd')` | `true` |
| `ascii(s)`, `chr(n)`, `md5(s)` | `chr(65)` | `A` |

Positions start at 1.

## Date functions {#date-functions}

| Function | Result |
| --- | --- |
| `extract(part from x)`, `date_part('part', x)` | A whole number. Parts: `year`, `quarter`, `month`, `week`, `day`, `dow`, `isodow`, `doy`, `isoyear`, `hour`, `minute`, `second`. |
| `year(x)`, `quarter(x)`, `month(x)`, `day(x)`, `dayofweek(x)`, `dayofyear(x)`, `week(x)`, `hour(x)`, `minute(x)`, `second(x)` | The same |
| `date_diff('day', start, end)` | How many borders of `'day'`, `'month'` or `'year'` lie between two dates |
| `date_trunc('minute', ts)` | Only `'minute'` |
| `strftime(x, '%Y-%m')` | Text |
| `make_date(y, m, d)`, `last_day(x)` | A date |
| `epoch(ts)`, `epoch_ms(ts)`, `to_timestamp(seconds)` | To and from seconds since 1970 |

To group by month, use `strftime(day, '%Y-%m')`, or `year(day)` and `month(day)`.

## Nested values {#nested}

| Form | Gives |
| --- | --- |
| `address.city`, `o.address.city`, `address['city']` | A field of a struct |
| `tags[1]`, `tags[-1]` | The first and the last element. Null when there is none. |
| `attributes['color']` | The value of a key in a map, or null |
| `len(list)`, `cardinality(list or map)` | How many elements |
| `list_contains(list, x)` | A boolean |
| `unnest(list)` in `SELECT` | One row for each element |
| `FROM t, unnest(t.list) u(x)` | The same, with `x` as a column |

- `unnest` drops rows with an empty or null list. `LEFT JOIN unnest(t.list) u(x) ON TRUE` keeps them.
- For a field of a struct in a list, write `(items[1]).price`. After `unnest(t.items) i`, write `i.price`.
- A whole struct, list or map can be selected, and written to Parquet. It cannot be compared, grouped, sorted or joined.

## Not supported {#not-supported}

Scarlet refuses these with a `ScarletUnsupportedFailure` or a `ScarletUserFailure`. The second column has a way around.

| Refused | Use |
| --- | --- |
| `"quoted"` table and column names | The name without quotes |
| An alias in `HAVING` or `WHERE` | The expression, or a `WITH` step |
| `JOIN … USING (x)`, `NATURAL JOIN` | `ON a.x = b.x` |
| An outer join with `a.x < b.y` in `ON` | An inner join in a `WITH` step, and a `LEFT JOIN` to it |
| `SELECT t.*`, `SELECT * EXCLUDE (…)` | The names of the columns |
| `SELECT` without `FROM` | |
| `GROUP BY ALL`, `DISTINCT ON`, `QUALIFY` | The keys, or `row_number()` in a `WITH` step |
| `IS DISTINCT FROM` | `a <> b or a is null or b is null`, as you need |
| `LIKE … ESCAPE`, `SIMILAR TO` | `regexp_matches` |
| `day + INTERVAL …` with a column | `day + 30` |
| `date_trunc` to an hour, day, month or year | `CAST(ts AS DATE)`, or `strftime` |
| `current_date`, `now()`, `random()` | A parameter |
| `regexp_replace`, `regexp_extract` | `replace`, `split_part`, or your own function |
| `median`, `quantile_cont`, `string_agg`, `list`, `any_value`, `arg_max`, `bool_and` | `row_number()` for the first or the largest row |
| `sum(DISTINCT x)`, `stddev(…) OVER` | A `WITH` step with `DISTINCT` |
| `if(c, a, b)` | `CASE` |
| `sin`, `cos`, `initcap`, `hash` and other functions | [Your own function](api-functions.html) |
| `CAST` of `DOUBLE` to `VARCHAR`, and between numbers and `BOOLEAN` | `CASE`, or your own function |
| `> ALL (select …)`, `> ANY (select …)` | `max` or `min` in the subquery |
| A list or struct written in SQL, `tags[1:2]`, `unnest` of a map | |
| `INSERT`, `UPDATE`, `DELETE`, `CREATE`, `EXPLAIN` | `Sql.explain` for a plan |

One case is easy to get wrong: a cast inside `CASE` also runs for the rows that the `WHEN` leaves out. Write `TRY_CAST` there.

## Example {#example}

```scala source=examples/SqlWindows.scala
```

```scala source=examples/SqlNested.scala
```
