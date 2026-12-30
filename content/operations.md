# Operations

Scarlet runs inside your JVM, so monitoring and sizing happen with the
tools you already use for the JVM: Java Flight Recorder, `System.Logger`
backends, and the heap flags on the launch line. This page covers what
Scarlet emits, what a query publishes, and how spill files are handled.

## Java Flight Recorder

Scarlet emits six JFR events in the `Scarlet` category. The event classes
are internal; recordings expose the event names and fields below. Scarlet
checks that an event type is enabled before emitting an event.

| Event | Fields |
| --- | --- |
| `scarlet.QueryStart` | `queryId` (String), `jobId` (Long) |
| `scarlet.QueryEnd` | `queryId`, `jobId`, `outcome` (String), `durationNanos` (Long), `fallbackCount` (Int) |
| `scarlet.StageStart` | `queryId`, `stageId` (Int), `shuffle` (Boolean), `operation` (String), `inputPartitions` (Int) |
| `scarlet.StageEnd` | `queryId`, `stageId`, `shuffle`, `operation`, `inputPartitions`, `outputPartitions` (Int), `outcome`, `durationNanos` |
| `scarlet.Fallback` | `queryId`, `reason` (String) — a columnar kernel refused a plan at run time |
| `scarlet.SpillWrite` | `queryId`, `kind` (String), `bytes` (Long) |

Start a recording with `jcmd` (general JDK tooling, not Scarlet-specific):

```sh
jcmd <pid> JFR.start name=scarlet duration=5m settings=profile
jcmd <pid> JFR.dump name=scarlet filename=scarlet.jfr
```

Play it back with `jfr view` or the Mission Control UI; the `scarlet.*`
events appear under the `Scarlet` category. Start the recording before the first query to capture all events.

## Query metrics

The measured actions return a full `ExecutionMetrics` for one run:
`collectMeasured()` and `countMeasured()` on a `Dataset`, or the same
names on `ScarletEngine`. The fields include `wallNanos`,
`peakAccountedBytes` (accounted working set, not a heap measurement),
`spillFileCount`, `spillByteCount`, `publishedBatches`, `columnarPath`,
`queryId`, `inputRows`, and `fallbackCount`.

For continuous observation, register a listener. A listener sees every
public action's start, and the spill and fallback events; `onQueryEnd`
fires only for measured actions. Registration is process-wide and
thread-safe; a listener must be thread-safe and must not block, and an
exception it throws is logged and the query continues.

In Scala:

```scala
import com.ewoodbury.scarlet.core.{QueryMetricsListener, QueryMetricsListeners}

object LoggingListener:
  def main(args: Array[String]): Unit =
    val listener = new QueryMetricsListener:
      override def onQueryStart(queryId: String): Unit =
        println(s"query $queryId started")
      override def onSpill(queryId: String, bytes: Long): Unit =
        println(s"query $queryId spilled $bytes bytes")

    QueryMetricsListeners.register(listener)
    println(Dataset.from(Seq(1, 2, 3)).count())
    QueryMetricsListeners.unregister(listener)
```

In Java, extend `MetricsListener` and register with `MetricsListeners`:

```java
import com.ewoodbury.scarlet.javaapi.MetricsListeners;
import com.ewoodbury.scarlet.javaapi.MetricsListener;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;

public class LoggingListener extends MetricsListener {
  @Override public void onQueryStart(String queryId) {
    System.out.println("query " + queryId + " started");
  }
  @Override public void onSpill(String queryId, long bytes) {
    System.out.println("query " + queryId + " spilled " + bytes + " bytes");
  }

  public static void main(String[] args) {
    LoggingListener listener = new LoggingListener();
    MetricsListeners.register(listener);
    try {
      Table table = Table.builder()
          .int64("amount", new long[] {40L, 15L, 20L})
          .build();
      try (ScarletEngine engine = ScarletEngine.create()) {
        System.out.println(engine.count(table));
      }
    } finally {
      MetricsListeners.unregister(listener);
    }
  }
}
```

## Logging

Scarlet logs through the JDK's `System.Logger`, so there is no logging
dependency to configure. The default JUL console handler prints INFO and
above. Route and filter lines with your `System.Logger` backend, setting
levels per logger name — the names in use are under
`com.ewoodbury.scarlet.execution.*` and `com.ewoodbury.scarlet.runtime.*`.
The INFO lines all carry the job id: cancellation and timeout failures,
spill publication counts, and row-fallback notices naming the declined
plan node. DEBUG adds scheduling and task traces. Successful query
starts and completions are not logged; use JFR or a metrics listener for
those.

## Spill files

Spill is off by default, and there is no public setter for the spill
directory or caps today: files go to `java.io.tmpdir/scarlet-spill`, one
file per morsel named `<id>.<pid>.spill`. A store deletes its files when
its operator ends. Opening a store also deletes files belonging to
processes that are gone, so files left by a crash are removed by the
next query that spills in the same directory.

Do not share a spill directory between two containers or two machines:
process ids mean nothing outside a container, so one container takes the
other's files for left-overs and deletes them. Run one Scarlet process
per spill directory, or point `java.io.tmpdir` at a directory unique to
the process. The caps (`spillMaxFiles` 1024, `spillMaxBytes` 8 GiB) hold
per spill store, not per query, so a shared disk still needs a volume
quota from the host.

## Sizing the JVM

The defaults are:

- The shared memory pool is half the heap by default; set
  `-Dscarlet.memory.limit=60%` or a size such as `4g` to change it. It is
  read once, when the first query starts.
- Engines use four worker threads and 8192-row columnar batches by
  default. There is no thread-count setting.
- Spill is off, so an over-budget bucket, build table, or sorted side
  stays in memory; a `MemoryLimitExceededException` names the limit and
  what was observed.

General JVM advice (not Scarlet-specific): size the heap for the memory
pool plus the host's own data and the JVM's metaspace and stacks, and
use the garbage collector your workload already runs on. Measure your own
workload with a measured action or JFR before changing these settings.
