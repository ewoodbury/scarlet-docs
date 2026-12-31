# Query limits

A query can fail because it hits a limit: too many rows, too much working
memory, or too much time. Each limit has a public setting, a default, and an
exception that names the limit and what was observed. This page covers the
limits you can set and the ones you cannot, and how to recover from them.

The exception types themselves are catalogued on the [Errors](errors.html) page; this page
is about the limits behind them.

## What 0.1 does not do

- One machine only: no cluster or distributed execution.
- No Iceberg or Delta tables.
- Comparing, grouping by, sorting by, or joining on a whole struct, list, or map is refused.
- `GROUP BY`, `count(distinct)`, and joins on `FLOAT` or `DOUBLE` keys are refused, and
  `ORDER BY` on `FLOAT` is refused.
- A `sum` over `Int64` that passes the 64-bit range fails with "sum overflows 64-bit integer".

## Memory limits

Two memory limits apply.

- **Per query:** `QueryOptions.memoryLimitBytes` bounds the working set the
  engine accounts for the query: group, sort, and live column-batch
  reservations. It is not a hard heap cap. The default is `None` (no limit).
  Exceeding it throws `MemoryLimitExceededException`, whose message and
  public `limitBytes` and `observedBytes` fields name both numbers.
- **Per process:** every query of a JVM shares one memory pool, half the heap
  by default, set with `-Dscarlet.memory.limit=60%` or
  `-Dscarlet.memory.limit=4g`. It is read once, when the first query starts.
  A query that needs more than the pool holds fails with the same exception.

Both failures are permanent: the engine never retries a memory limit. Spill,
when enabled, moves data out of the accounted working set and can keep a
query under its limit.

## Row limits

`QueryOptions.maxInputRows` bounds the leaf source rows of an action, and
`QueryOptions.maxResultRows` bounds the rows it returns. Both default to
`None` (unbounded) and must be positive when set. Exceeding either throws
`RowLimitExceededException`, whose message names which limit tripped and the
observed and limit counts. A count or other scalar aggregate returns one
value, so `maxResultRows` does not bound it; `maxInputRows` still does.
Row-limit failures are permanent and are never retried.

## Timeouts and cancellation

`QueryOptions.timeout` (a positive duration, default `None`) fires the
query's cancellation token when it elapses; the action fails at its next
checkpoint with `TimeoutException`. Cancellation is cooperative: checkpoints
sit at query start, task attempts, and morsel dispatches, so a single long
user function is not preempted. A query timeout is permanent and is not
retried.

`QueryOptions.cancellation` takes a `CancellationToken` another thread can
cancel. The action fails at its next checkpoint with
`CancellationException`, which is likewise permanent.

## Retries

Task failures retry by default: up to three retries with exponential backoff from
one second to thirty seconds. Retries happen only for transient failures —
`IOException`, `UncheckedIOException`, and a plain `TimeoutException` — and
never for permanent ones: both limit exceptions above, query timeouts,
`InterruptedException`, or `CancellationException`.

## Other numeric limits

Input decimals cap at precision and scale 18: a declared precision or scale
past 18 is refused. Results can be wider: a sum reaches up to 38 digits.
Malformed files are refused with an error naming the invalid input.

## Recovering

Catch the limit exception and rerun with a changed option.

```scala
import com.ewoodbury.scarlet.core.{QueryOptions, RowLimitExceededException}
import scala.concurrent.duration.*

val totals = Dataset.fromColumns(Vector(Column.int64("amount", Array(40L, 15L, 20L))))
val first = QueryOptions(maxResultRows = Some(100L))
val rows =
  try totals.collect(first)
  catch
    case _: RowLimitExceededException =>
      totals.collect(QueryOptions(maxResultRows = Some(1_000L)))
```

```java
import com.ewoodbury.scarlet.core.RowLimitExceededException;
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;

public class RecoverFromLimit {
  public static void main(String[] args) throws Exception {
    ScarletEngine engine = ScarletEngine.create();
    Table table = Table.builder()
        .int64("amount", new long[] {40L, 15L, 20L})
        .build();
    try {
      QueryOptions first = QueryOptions.builder().maxResultRows(100L).build();
      try {
        engine.collect(table, first);
      } catch (RowLimitExceededException e) {
        engine.collect(table, QueryOptions.builder().maxResultRows(1_000L).build());
      }
    } finally {
      engine.close();
    }
  }
}
```
