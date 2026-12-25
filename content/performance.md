# Execution and performance

Scarlet runs on one JVM, on one node. There is no distributed scheduler and no cost-based optimizer.

## Reading `explain` {#explain}

`explain()` on a `Dataset`, and `Sql.explain` for a statement, return the plan and the path the planner chooses. A columnar plan shows its physical operator tree. A plan the columnar path refuses shows the refusal reason and runs through the row path instead. `explain` executes nothing and calls no user function.

```scala
val totals = Dataset.from(Seq(1 -> 40, 1 -> 15, 2 -> 20, 2 -> 80))
  .filter { case (_, amount) => amount >= 10 }
  .reduceByKey(_ + _)

println(totals.explain())
```

## Per-query options {#options}

`QueryOptions` bounds one action. Options never mutate configuration for other queries. All fields default to `None`, which keeps today's behavior: no limit, no timeout, no cancellation.

| Field | Effect |
| --- | --- |
| `memoryLimitBytes` | Bounds the accounted working set (groups, sorts, live column batches). Exceeding it fails with `MemoryLimitExceededException`. It is not a hard heap cap. |
| `maxInputRows` | Bounds leaf source rows. Exceeding it fails with `RowLimitExceededException`. |
| `maxResultRows` | Bounds returned rows. Scalar aggregates return one value and are not bounded by it. |
| `timeout` | Fires the query's cancellation token when it elapses; the action fails with `TimeoutException` at the next checkpoint. |
| `cancellation` | A cooperative `CancellationToken` checked at query start, task attempts, and morsel dispatches. |

Pass options to an action, for example `dataset.collect(options)`, `dataset.count(options)`, or the four-argument `Sql.run`. A row result from a parameterized `Sql.run` keeps its options for later no-options actions unless the action is given its own.

Spill to disk is opt-in and off by default. Per-query spill caps in `QueryOptions` apply only while spill is enabled.

## Measuring {#measuring}

`collectMeasured()` and `countMeasured()` return the result together with execution metrics for that run. Use them when a number needs to be recorded; do not quote timings you did not run.

## Practical guidance {#guidance}

- Build tables once and reuse them; `Sql.prepare` parses a statement once.
- Sort before collecting when order matters; unsorted order is unspecified.
- Use `explain` before optimizing. If a plan falls back to the row path, the refusal names the node.
- Keep the build current: Scarlet is `0.1.0-SNAPSHOT`, not on Maven Central yet. `sbt publishLocal` in the Scarlet checkout publishes the modules to the local Ivy repository.
