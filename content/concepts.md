# Concepts

Scarlet is a single-JVM data processing engine. You build a query, then run
it. Nothing runs until you ask for results.

## Datasets are lazy and immutable

A `Dataset` is an immutable description of a query: a plan tree. The
transformations (`filter`, `map`, `reduceByKey`, joins, sorting) only add
nodes to that tree. An action — `collect()`, `count()`, `take(n)`, or
`explain()` — runs the query. Building a dataset runs nothing, so the same
dataset can be reused and combined freely; two datasets with the same shape
are still two plans.

SQL is a frontend onto the same planner: `Sql.run` builds a wide `Dataset`
plan from a statement, so a SQL query and a `Dataset` query follow the same
execution path.

## Columnar execution, and the row fallback

Most plans run on the columnar path: batches of columns flow through
physical operators such as `HashAggregate` and `Exchange`. A plan the
columnar planner refuses runs through the row fallback instead, with the
refusal reason in the plan. Arbitrary Scala lambdas over strings, for
example, run on rows.

`explain()` shows which path a query takes and the physical operators it
will use. A columnar plan:

```scala
val orders = Dataset.ofIntPairs(Array(1, 1, 2, 3), Array(40, 15, 20, 5))
println(orders.filter(_._2 >= 10).reduceByKey(_ + _).explain())
```

```text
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
          <IntPairArrays>
        Nil
      Pairs
    <function>
path: columnar
physical:
HashAggregate(Exchange(FilterRow(Scan)))
```

A row fallback names the node it refused:

```scala
val words = Dataset.from(Seq("a", "bb", "ccc"))
println(words.map(_.length).explain())
```

```text
plan:
MapOp
  Source
    ::
      Partition
        <Vector1>
      Nil
    Unknown
  <function>
path: row fallback
reason: lowering refused node=MapOp kind=none lowering=PhysicalPlanner
```

`explain()` executes nothing and calls no user function.

## Where to go next

- [Datasets and tables](datasets.html) — building datasets and tables of
  rows.
- [Execution](execution.html) — the plan, the rewrite engine, the physical
  planner, and the row fallback in detail.
- [Explain](explain.html) — example plans from `explain()`.
- [Performance](performance.html) — per-query options and measuring runs.
