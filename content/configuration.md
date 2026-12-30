# Configuration

Every engine starts with the default configuration: four worker threads and
8192-row columnar batches. `QueryOptions` sets bounds for one action without
changing the configuration for other queries. This page covers engine defaults,
per-query options, and spilling.

## Per-query options

`QueryOptions` is built with the companion `apply`, or with `QueryOptions()`
for the defaults. Every field defaults to `None`, which keeps today's
behavior: no limit, no timeout, no cancellation.

| Setting | Type | Default | Valid values | Meaning |
| --- | --- | --- | --- | --- |
| `memoryLimitBytes` | `Option[Long]` | `None` | `> 0` when set | Bounds the working set the engine accounts for the query: group, sort, and live column-batch reservations. It is not a hard heap cap. Exceeding it fails the action with `MemoryLimitExceededException`. |
| `timeout` | `Option[FiniteDuration]` | `None` | positive duration | Fires the query's cancellation token when it elapses; the action fails at its next checkpoint with `java.util.concurrent.TimeoutException`. Cancellation is cooperative: a single long user function is not preempted. |
| `cancellation` | `Option[CancellationToken]` | `None` | any token | A token another thread can cancel. The action fails at its next checkpoint with `java.util.concurrent.CancellationException`. |
| `maxInputRows` | `Option[Long]` | `None` | `> 0` when set | Bounds the leaf source rows of the action. Exceeding it fails the action with `RowLimitExceededException`. |
| `maxResultRows` | `Option[Long]` | `None` | `> 0` when set | Bounds the rows an action returns. A count or other scalar aggregate returns one value and is not bounded by it. |

A value outside the valid range fails when the options are built, with
`IllegalArgumentException`. `QueryOptions.default` is the all-`None` instance,
`QueryOptions.using(options)(body)` binds options for one body and restores
the previous binding when it returns or throws, and `QueryOptions.current`
returns the binding in effect on the thread. Pool workers inherit the binding
through the worker snapshot, so nested work of the same query sees the same
options.

The Java API builds the same five settings with a builder:

```java
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import java.time.Duration;

public class ConfigureQuery {
  public static void main(String[] args) throws Exception {
    QueryOptions options = QueryOptions.builder()
        .memoryLimitBytes(64L * 1024L * 1024L)
        .maxResultRows(10_000L)
        .timeout(Duration.ofSeconds(30))
        .build();
  }
}
```

Pass options to an action: `Dataset.collect(options)`,
`Dataset.count(options)`, `Dataset.take(n, options)`, the four-argument
`Sql.run`, or on the Java side `engine.collect(table, options)` and
`engine.count(table, options)`.

## Precedence

1. **Defaults.** `QueryOptions.default` (all `None`) when no options are bound.
2. **Retained SQL options.** A `Rows` result from `Sql.run(statement, tables,
   params, options)` keeps the options for later no-options actions on that
   result. A later transformation builds a new plan and does not keep them.
3. **Explicit options.** An action given its own options overrides any
   retained options. `QueryOptions.using` binds for its body only; an inner
   binding wins for its own body.

Per-query options never mutate engine configuration for other queries.

## Spill

Spilling to disk is opt-in and off by default. With spill enabled, an
over-budget bucket, build table, or sorted side is written to spill files
instead of staying in memory; with spill off, each stays in memory.

The spill caps are process-wide engine defaults, not per-query settings:
one spill store may publish at most one file fewer than `spillMaxFiles`
(default 1024) and fewer than `spillMaxBytes` (default 8 GiB), and a single
bucket or sorted side over `spillBudgetBytes` (default 64 MiB) spills. Spill
files go to `java.io.tmpdir/scarlet-spill` unless a spill directory is
configured. Neither the Scala nor the Java `QueryOptions` API sets these
caps.

## Threads and executors

There is no thread-count setting. An engine created with
`ScarletEngine.create()` owns its row scheduler and morsel pool, sized four
threads each from the default configuration. An engine created with
`ScarletEngine.create(executor)` borrows the host's `ExecutorService` for row
tasks: the pool keeps running when the engine closes, while the engine still
owns its morsel pool.

## Engines

`ScarletEngine` is a closeable engine over the default configuration. Create
one with `ScarletEngine.create()` (Scala and Java), or
`ScarletEngine.create(executor)` to borrow a host pool. Actions run under the
engine's conf and runtime on the calling thread; a collection created by an
engine also runs through the static facade. `close()` stops admitting
actions and is idempotent; an action already inside finishes, owned pools
shut down when the last in-flight action leaves, and a host-supplied pool
keeps running. Actions after `close()` fail with `IllegalStateException`.

## Environment and system properties

Three external inputs affect defaults:

- `SCARLET_TRACE_LOWERING=1` turns on lowering traces. Any other value, or an
  unset variable, leaves tracing off.
- The system property `scarlet.memory.limit` sets the process-wide memory
  pool, half the heap by default: a share such as `-Dscarlet.memory.limit=60%`
  or a size such as `-Dscarlet.memory.limit=4g`. It is read once, when the
  first query starts.

- The system property `scarlet.preload` controls background loading of the
  classes used by the first SQL query. Set `-Dscarlet.preload=false` to turn
  this loading off.

There is no configuration file or service loader that overrides engine
configuration.

## Example

Bound one query in Scala, then run it:

```scala
import com.ewoodbury.scarlet.core.QueryOptions
import scala.concurrent.duration.*

val options = QueryOptions(
  memoryLimitBytes = Some(64L * 1024L * 1024L),
  timeout = Some(30.seconds),
  maxResultRows = Some(10_000L),
)

val totals = Dataset.fromColumns(Vector(Column.int64("amount", Array(40L, 15L, 20L))))
val rows = totals.collect(options)
```

The Java form of the same bound query uses the builder above and
`engine.collect(table, options)`.
