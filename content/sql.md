# SQL

`Sql.run` takes one SELECT statement and a map of table names to wide collections. It builds the same wide `DistCollection` plans as the Scala API and runs them through the same planner.

## Build a table {#table}

SQL reads wide collections. Build one from typed columns with `DistCollection.ofColumns`:

```scala
import com.ewoodbury.scarlet.api.DistCollection
import com.ewoodbury.scarlet.core.WideInput
import com.ewoodbury.scarlet.sql.{Sql, SqlResult}

val orders = DistCollection.ofColumns(
  Vector(
    WideInput.ints("customer", Array(1, 1, 2, 2, 3)),
    WideInput.longs("amount", Array(40L, 15L, 20L, 80L, 5L))
  ),
  numPartitions = 2
)
```

## Run a query {#run}

Pass the statement and the table map to `Sql.run`. Row-returning statements produce `SqlResult.Rows`; scalar aggregates produce `SqlResult.Value`.

```scala
Sql.run(
  "select customer, sum(amount) as total from orders group by customer",
  Map("orders" -> orders)
) match
  case SqlResult.Rows(rows) => rows.collect().foreach(row => println(row.cells))
  case SqlResult.Value(total, _) => println(total)
```

## Explain without running {#explain}

`Sql.explain` returns the plan, the path, and the physical operator tree or refusal. It executes no action.

```scala
Sql.explain(
  "select customer, sum(amount) as total from orders group by customer",
  Map("orders" -> orders)
)
```

## Scope {#scope}

The frontend handles one SELECT statement at a time. A statement outside the supported set throws and names the node; it is not silently rewritten. SQL and the typed API share the same plan, planner, and runner.
