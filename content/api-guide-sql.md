# SQL: the API guide

`Sql.run` takes one SELECT statement and a map of table names to tables —
`Dataset[Row]` in Scala, `Table` in Java — and builds the same plans as
the Scala API. See the [SQL guide](sql.html) and
[`api-sql`](api-sql.html) for supported statements and signatures, and
the generated [Scaladoc](api/scarlet-sql/com/ewoodbury/scarlet/sql/Sql$.html)
and [Javadoc](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/Engine.html)
for complete listings.

## Running a query

Row-returning statements produce `QueryResult.Rows`, holding a lazy
`Dataset[Row]`. A scalar aggregate produces `QueryResult.Value`, holding
an `Option[Long]`; `None` is SQL NULL, returned by `sum`, `min`, and
`max` over an empty input. `QueryResult.as[A]` reads each row of a row
result as a case class `A`, matching columns to field names.

```scala source=examples/ApiGuide1504Run.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object ApiGuide1504Run:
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

In Java, an `Engine` runs statements with `sql(statement, tables)`:
`QueryResult.rows()` gives the rows, and `scalarValue()` gives a scalar
aggregate's value.

```java source=examples/ApiGuide1504Run.java
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.util.Arrays;
import java.util.Map;

public class ApiGuide1504Run {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2, 2, 3})
            .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
            .build();

    try (Engine engine = Engine.create()) {
      QueryResult grouped =
          engine.sql(
              "select customer, sum(amount) as total from orders group by customer"
                  + " order by customer",
              Map.of("orders", orders));
      for (var row : grouped.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
      QueryResult count = engine.sql("select count(*) from orders", Map.of("orders", orders));
      System.out.println("count: " + count.scalarValue());
    }
  }
}
```

Output:

```text
[1, 55]
[2, 100]
[3, 5]
count: 5
```

`QueryResult.as` in Java takes a record class and returns a list of plain
records. A scalar result is refused by `.as` in both languages.

## Parameters and prepared queries

`Sql.prepare` (or `Engine.prepare` in Java) parses a statement once.
`PreparedQuery.run` binds `?` placeholders from `SqlParam` values in Scala
or plain Java values in Java, in index order; a bound value is compared
as data, never parsed as SQL. `?2` fixes a placeholder to an index.
Mixing `?` and `?n` fails at prepare time.

```scala source=examples/ApiGuide1504Params.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.QueryOptions
import com.ewoodbury.scarlet.sql.{PreparedQuery, QueryResult, SqlParam}

object ApiGuide1504Params:
  case class Ordered(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    // Parse once, then bind different values for the placeholder.
    val prepared = PreparedQuery.prepare(
      "select customer, amount from orders where amount > ? order by amount",
    )
    for threshold <- Seq(19L, 50L) do
      val result = prepared.run(
        Map("orders" -> orders),
        Seq(SqlParam.Int(threshold)),
        QueryOptions.default,
      )
      result match
        case QueryResult.Rows(_) =>
          result.as[Ordered].foreach(o => println(s"${o.customer} ${o.amount}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")
```

Output:

```text
2 20
1 40
2 80
2 80
```

```java source=examples/ApiGuide1504Params.java
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class ApiGuide1504Params {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2, 2, 3})
            .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
            .build();

    try (Engine engine = Engine.create()) {
      // Parse once, then bind different values for the placeholder.
      PreparedQuery query =
          engine.prepare(
              "select customer, amount from orders where amount > ? order by amount");
      for (long threshold : new long[] {19L, 50L}) {
        QueryResult result =
            query.run(
                Map.of("orders", orders),
                List.of(threshold),
                QueryOptions.builder().build());
        for (var row : result.rows()) {
          System.out.println(Arrays.toString(row.values()));
        }
      }
    }
  }
}
```

Output:

```text
[2, 20]
[1, 40]
[2, 80]
[2, 80]
```

Per-query bounds are set with `QueryOptions` on the four-argument
`Sql.run` and `PreparedQuery.run`; see [Performance](performance.html)
and [Configuration](configuration.html).

## Explain without running

`Sql.explain` returns the plan and the path the planner chooses —
columnar with its physical tree, or row fallback with the refusal reason.
It executes nothing.

## Errors

A statement outside the supported set throws and names the SQL
construct; it is never silently rewritten. An empty statement is refused.
The exception types are catalogued on the [Errors](errors.html) page.

```scala source=examples/ApiGuide1504Errors.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object ApiGuide1504Errors:
  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2)),
        Column.int64("amount", Array(40L, 15L, 20L)),
      ),
    )
    // A statement outside the supported set throws and names the construct.
    try
      Sql.run("select frobnicate(amount) from orders", Map("orders" -> orders))
    catch
      case e: IllegalArgumentException => println(s"refused: ${e.getMessage}")
```

Output:

```text
refused: that function is not supported
```

## What is not supported

- One SELECT statement at a time; no multi-statement batches.
- No `SELECT` without a table, no DDL, and no data-changing statements:
  Scarlet reads and computes, it does not write back through SQL.
- No `regexp_replace` or `regexp_extract`: `regexp_matches` with a
  literal pattern only. See [SQL](sql.html#patterns).
- No whole struct, list, or map as a comparison, group, sort, or join
  key. See [SQL](sql.html#nested) and
  [Query limits](limits.html#what-0-1-does-not-do).
