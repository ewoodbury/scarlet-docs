# Explain

`explain()` shows what a query will do before it runs. It returns the plan, the path the planner chose, and the physical operators, without executing anything or calling a user function. Scala and SQL both build the same plan, so both can be explained the same way.

## Scala {#scala}

```scala
import com.ewoodbury.scarlet.api.Dataset

object ExplainDemo:
  def main(args: Array[String]): Unit =
    val orders = Dataset.from(Seq(1 -> 40, 1 -> 15, 2 -> 20, 2 -> 80))
    val totals = orders
      .filter { case (_, amount) => amount >= 10 }
      .reduceByKey(_ + _)
    println(totals.explain())
```

Output:

```scala
plan:
RelOp
  Aggregate
    ElemScan
      None
    <Vector0$>
    <Vector0$>
    Some
      ReduceByKey
        <function>
  FilterOp
    Source
      ::
        Partition
          <Vector1>
        Nil
      Unknown
    <function>
path: columnar
physical:
HashAggregate(Exchange(FilterRow(Scan)))
```

`path: columnar` means the plan lowered to the vectorized columnar path. `physical:` is the operator tree that will run: a scan, a row filter, an exchange by key, and a hash aggregate.

## SQL {#sql}

`Sql.explain` takes the same statement and tables as `Sql.run`:

```scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.Sql

val table = Dataset.fromColumns(
  Vector(
    Column.int32("customer", Array(1, 1, 2, 2, 3)),
    Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
  ),
)

Sql.explain(
  "select customer, sum(amount) as total from orders group by customer order by customer",
  Map("orders" -> table),
)
```

Output:

```scala
plan:
RelOp
  Project
    Sort
      Aggregate
        Scan
          Schema
            <Vector1>
          Some
            5
        <Vector1>
        <Vector1>
        None
      <Vector1>
      None
    <Vector1>
    None
  Source
    ::
      Partition
        <WideColumns>
      Nil
    Columns
cardinality:
  Project: ~1 rows
path: columnar
physical:
WideProject(WideSort(WideGroup(Scan)))
```

The `cardinality:` estimate, when present, is the planner's row estimate for a node. The physical tree reads bottom-up: `Scan`, then `WideGroup`, `WideSort`, and `WideProject`.

## Row fallback {#fallback}

A shape the columnar path does not accept is not rewritten or failed. It runs through the row path, and `explain()` says why:

```scala
Dataset.from(Seq(1, 2, 3)).flatMap(x => Seq(x, x * 10)).explain()
```

Output:

```scala
plan:
FlatMapOp
  Source
    ::
      Partition
        <Vector1>
      Nil
    Unknown
  <function>
path: row fallback
reason: lowering refused node=FlatMapOp kind=none lowering=PhysicalPlanner
```

`reason:` names the refused node. If a query is slower than expected, check `explain()` first: a row-fallback plan is usually the reason.

## Reading the output {#reading}

- `plan:` is the logical plan, before planning.
- `path:` is `columnar` or `row fallback`.
- `physical:` is the operator tree for a columnar plan.
- `reason:` appears for a row fallback and names the refused node.
- `cardinality:` appears when the planner has a row estimate.

See [Execution](execution.html) for how plans are lowered, and [Performance](performance.html) for measuring runs with `collectMeasured()`.
