# Metrics and monitoring

Measure one query, listen to all queries, and record events.

## Import {#import}

- Java: `com.ewoodbury.scarlet.javaapi.{Measured, ExecutionMetrics, MetricsListener, MetricsListeners}`
- Scala: `com.ewoodbury.scarlet.core.{Measured, ExecutionMetrics, QueryMetricsListener, QueryMetricsListeners}`

## Signatures: Java {#java}

`ScarletEngine.collectMeasured` and `countMeasured` return a `Measured<T>` with `result()` and `metrics()`. `ExecutionMetrics`:

```java
public long wallNanos();
public Long outputRows();
public long peakAccountedBytes();
public long spillFileCount();
public long spillByteCount();
public long publishedBatches();
public boolean columnarPath();
public String queryId();
public long inputRows();
public int fallbackCount();
```

Extend `MetricsListener` and override what you need. Register it with `MetricsListeners`:

```java
public void onQueryStart(String queryId);
public void onQueryEnd(String queryId, ExecutionMetrics metrics);
public void onSpill(String queryId, long bytes);
public void onFallback(String queryId, String reason);
public static void register(MetricsListener listener);
public static void unregister(MetricsListener listener);
```

## Signatures: Scala {#scala}

```scala
final case class Measured[+A](result: A, metrics: ExecutionMetrics)
final case class ExecutionMetrics(wallTime: FiniteDuration, outputRows: Option[Long], peakAccountedBytes: Long, spillFileCount: Long, spillByteCount: Long, publishedBatches: Long, columnarPath: Boolean, queryId: String = "", inputRows: Long = -1L, fallbackCount: Int = 0)
```

`QueryMetricsListener` is a trait, and `QueryMetricsListeners` registers it:

```scala
def onQueryStart(queryId: String): Unit
def onQueryEnd(queryId: String, metrics: ExecutionMetrics): Unit
def onSpill(queryId: String, bytes: Long): Unit
def onFallback(queryId: String, reason: String): Unit
def register(listener: QueryMetricsListener): Unit
def unregister(listener: QueryMetricsListener): Unit
```

## Fields {#fields}

| Field | Meaning |
| --- | --- |
| `wallNanos`, `wallTime` | Time of the query |
| `outputRows` | Rows returned. Null or `None` for a count. |
| `inputRows` | Rows read from the sources. `-1` when it is not known. |
| `peakAccountedBytes` | The most memory that the limits counted. It is not the size of the heap. |
| `spillFileCount`, `spillByteCount` | Files and bytes written to disk |
| `publishedBatches` | Batches of columns produced |
| `columnarPath` | Whether the query used the fast path |
| `fallbackCount` | How many steps left the fast path |

## Flight Recorder events {#jfr}

The events are in the category `Scarlet`:

| Event | Fields |
| --- | --- |
| `scarlet.QueryStart` | `queryId`, `jobId` |
| `scarlet.QueryEnd` | `queryId`, `jobId`, `outcome`, `durationNanos`, `fallbackCount` |
| `scarlet.StageStart` | `queryId`, `stageId`, `shuffle`, `operation`, `inputPartitions` |
| `scarlet.StageEnd` | the same, and `outputPartitions`, `outcome`, `durationNanos` |
| `scarlet.Fallback` | `queryId`, `reason` |
| `scarlet.SpillWrite` | `queryId`, `kind`, `bytes` |

```sh
jcmd <pid> JFR.start name=scarlet duration=5m filename=scarlet.jfr
jfr print --categories Scarlet scarlet.jfr
```

## Rules {#rules}

- Listeners hear the queries of every engine in the JVM.
- `onQueryEnd` is called only for measured queries: `collectMeasured` and `countMeasured`. The other events are called for all.
- A listener is called on the threads of the query. It must be thread-safe and quick.
- An exception in a listener is logged, and the query goes on.
- Logs go to `System.Logger`, with names that start with `com.ewoodbury.scarlet`. Level `INFO` has cancelled queries, spilling and steps that left the fast path.

## Errors {#errors}

Measured calls fail like the calls without measuring. A failed query has no metrics.

## Not supported {#not-supported}

- Metrics of a statement run with `sql(...)`. In Scala, measure the table in `QueryResult.Rows` with `engine.collectMeasured(rows)`.
- Metrics for single steps of a query. Use the Flight Recorder events.

## Example {#example}

```java source=examples/Chapters.java#measure
```

```scala source=examples/Chapters.scala#measure
```
