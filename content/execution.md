# Execution

Scala and SQL both build plans. One planner chooses how to run them.

## The plan {#plan}

A `Dataset` is lazy. Transformations such as `filter`, `map`, `reduceByKey`, joins, and SQL SELECT build a plan. Nothing executes until an action such as `collect` or `count` runs.

## Planning {#planning}

The planner lowers an eligible plan to the columnar path. A plan the columnar path does not accept is routed to the row path. `explain()` returns the plan, the chosen path, and the physical tree or refusal reason, without calling a user function.

```scala
val orders = Dataset.from(Seq(1 -> 40, 1 -> 15, 2 -> 20, 2 -> 80))

val totals = orders
  .filter { case (_, amount) => amount >= 10 }
  .reduceByKey(_ + _)

totals.explain()
```

## Columnar path {#columnar}

Eligible plans run as a vectorized tree over 8,192-row batches. Narrow filter and map chains fuse into column kernels. Wide operations — groups, joins, sorts, set operations, and windows — exchange or gather by key.

## Row fallback {#row}

A shape the columnar path refuses is not rewritten or failed. The planner records a one-line refusal, and the query runs through the row path. `explain()` names the refused node and the reason.

## Current limits {#limits}

- Single node, one JVM. There is no distributed scheduler.
- No cost-based optimizer.
- Spill to disk is opt-in and off by default.

See [Performance](performance.html) for per-query options and how to read `explain` output.
