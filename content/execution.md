# Execution

Scala and SQL build the same plan. One rewrite engine simplifies it, and one planner chooses how to run it.

## The plan {#plan}

A `DistCollection` is lazy. Transformations such as `filter`, `map`, `reduceByKey`, joins, and SQL SELECT build a tree of `Plan` nodes. Nothing executes until an action such as `collect` or `count` runs.

## Rewrite and planning {#rewrite}

`Optimize.simplify` is the one rewrite engine. `PhysicalPlanner` lowers an eligible plan to a `PhysicalOp` tree; plans the columnar path does not accept are routed to the row path. `explain()` returns the logical plan, the chosen path, and the physical tree or refusal reason, without calling a user function.

```scala
val orders = DistCollection(Seq(1 -> 40, 1 -> 15, 2 -> 20, 2 -> 80), 2)

val totals = orders
  .filter { case (_, amount) => amount >= 10 }
  .reduceByKey(_ + _)

totals.explain()
// path: columnar
// physical: HashAggregate(Exchange(FilterValue(Scan)))
```

## Columnar path {#columnar}

Eligible plans run as a vectorized `PhysicalOp` tree. Narrow filter and map chains fuse into column kernels over 8,192-row batches. Wide operations — groups, joins, sorts, set operations, and windows — exchange by key.

## Row fallback {#row}

A shape the columnar path refuses is not rewritten or failed. The planner records a one-line refusal, and the query runs through the row path (`StageBuilder` and `DAGScheduler`). `explain()` names the refused node and the reason.

## Current limits {#limits}

- Single node, one JVM. There is no distributed scheduler.
- No cost-based optimizer. Join strategy comes from a hint: shuffle-hash, broadcast, or sort-merge.
- Spill to disk is opt-in. `spillEnabled` defaults to `false`.
