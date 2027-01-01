# Ask questions with SQL

SQL is the main way to use Scarlet, in Java and in Scala. If you know SQL, you already know most of this chapter. It covers what is special here.

## Names come from your code {#names}

You pass a map, and its keys are the table names. Nothing is registered anywhere, so two queries cannot disturb each other:

```java
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import java.util.Map;

public class Names {
  static QueryResult byCountry(Table orders, Table customers) {
    return Sql.run("""
        select c.country, count(*) as orders, sum(o.amount) as total
        from orders o
        join customers c on o.customer = c.name
        group by c.country
        order by total desc""",
        Map.of("orders", orders, "customers", customers));
  }
}
```

Names do not depend on upper or lower case. Do not put them in double quotes: Scarlet 0.1 does not find a quoted column.

## Build a question in steps {#steps}

`with` names a step. Each step reads like a small table, which is easier to check than one deep statement:

```sql
with spend as (
  select customer, sum(amount) as total
  from orders
  group by customer
),
ranked as (
  select customer, total, rank() over (order by total desc) as place
  from spend
)
select customer, total
from ranked
where place <= 10
order by place
```

This is also how to filter on a name you made yourself. `where` and `having` cannot see a name from the same `select`, and the next step can.

## Compare a row with its neighbours {#windows}

A window function adds a column without joining rows together. It answers questions such as "what is the running total" and "what was the value before this one":

```sql
select customer, day, amount,
       sum(amount) over (partition by customer order by day) as so_far,
       lag(amount) over (partition by customer order by day) as previous
from orders
order by customer, day
```

## Choose how to read the result {#results}

| You want | Java | Scala |
| --- | --- | --- |
| Your own type | `result.as(Total.class)` | `result.as[Total]` |
| One number | `result.scalarValue()` | match on `QueryResult.Value` |
| Rows without a type | `result.rows()` | match on `QueryResult.Rows`, then `collect()` |
| A large result | `result.openCursor()` or `result.stream()` | `openColumns()` |

One number means a statement with a single `count`, or a `sum`, `min` or `max` of whole numbers, and no `group by`. Every other statement gives rows, even if there is only one.

## Read a large result in batches {#large}

`as` and `rows` make one object for each row. For millions of rows, read the arrays instead:

```java source=examples/Chapters.java#stream
```

```scala source=examples/Chapters.scala#stream
```

Close the cursor, also when you stop early.

## Never build SQL from input {#parameters}

Put a `?` where a value goes, and pass the value apart from the statement. A value is never read as SQL. [Run in a service](services.html#prepare) prepares such a statement once and uses it many times.

## Four things to remember {#surprises}

- `7 / 2` is `3.5`. Use `7 // 2` for `3`.
- Without `order by`, rows can come in any order.
- Whole numbers do not wrap around. A sum that does not fit in 64 bits fails.
- Group and join on whole numbers, decimals, text or dates. A `double` cannot be a key.

Everything else that a statement can contain is in [SQL language](sql.html).

Next: [Work in code](datasets.html).
