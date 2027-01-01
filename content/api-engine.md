# Engine and options

Create an engine, set its threads and disk space, and limit single queries.

## Import {#import}

- Java: `com.ewoodbury.scarlet.javaapi.{ScarletEngine, EngineOptions, QueryOptions, Cancellation}` and `com.ewoodbury.scarlet.javaapi.sql.Engine`
- Scala: `com.ewoodbury.scarlet.api.ScarletEngine` and `com.ewoodbury.scarlet.core.{EngineOptions, SpillOptions, QueryOptions, CancellationToken}`

## Settings {#settings}

| Setting | Set with | Applies to | Default |
| --- | --- | --- | --- |
| Worker threads | `EngineOptions.threads` | One engine | 4 |
| Disk space and folder for spilling | `EngineOptions.spill`, in Java `spillTo` | One engine | Off |
| Memory for all queries | `-Dscarlet.memory.limit=60%` or `=4g` | The JVM | Half of the heap |
| Memory for one query | `QueryOptions.memoryLimitBytes` | One query | No limit |
| Time | `QueryOptions.timeout` | One query | No limit |
| Rows read | `QueryOptions.maxInputRows` | One query | No limit |
| Rows returned | `QueryOptions.maxResultRows` | One query | No limit |
| Stopping a query | `QueryOptions.cancellation` | Queries that share the token | None |
| Loading classes in the background at the start | `-Dscarlet.preload=false` turns it off | The JVM | On |

There is no configuration file.

## Signatures: Java {#java}

`javaapi.ScarletEngine` runs tables. `javaapi.sql.Engine` runs SQL, and its methods are in [Running SQL](api-sql.html#java). Both are `AutoCloseable`.

```java
public static ScarletEngine create();
public static ScarletEngine create(EngineOptions options);
public static ScarletEngine create(ExecutorService executor);
public Row[] collect(Table table);
public Row[] collect(Table table, QueryOptions options);
public long count(Table table);
public long count(Table table, QueryOptions options);
public Cursor openCursor(Table table);
public Cursor openCursor(Table table, QueryOptions options);
public Measured<Row[]> collectMeasured(Table table);
public Measured<Long> countMeasured(Table table);
public String explain(Table table);
public boolean isClosed();
public void close();
```

`EngineOptions.builder()`:

```java
public Builder threads(int threads);
public Builder spillTo(Path directory, long maxBytes);
public EngineOptions build();
```

`QueryOptions.builder()`:

```java
public Builder memoryLimitBytes(long bytes);
public Builder maxInputRows(long rows);
public Builder maxResultRows(long rows);
public Builder timeout(java.time.Duration timeout);
public Builder cancellation(Cancellation cancellation);
public QueryOptions build();
```

`Cancellation`:

```java
public static Cancellation create();
public void cancel();
public boolean isCancelled();
```

## Signatures: Scala {#scala}

`ScarletEngine`. The star import of `com.ewoodbury.scarlet.sql` adds [SQL methods](api-sql.html#scala).

```scala
def create(): ScarletEngine
def create(options: EngineOptions): ScarletEngine
def create(executor: ExecutorService): ScarletEngine
def collect[A](collection: Dataset[A]): Iterable[A]
def collect[A](collection: Dataset[A], options: QueryOptions): Iterable[A]
def count[A](collection: Dataset[A]): Long
def count[A](collection: Dataset[A], options: QueryOptions): Long
def collectColumns[A](collection: Dataset[A])(using ev: A =:= Row): Vector[ColumnarBatch]
def openColumns[A](collection: Dataset[A])(using ev: A =:= Row): ColumnarCursor
def collectMeasured[A](collection: Dataset[A]): Measured[Iterable[A]]
def countMeasured[A](collection: Dataset[A]): Measured[Long]
def explain[A](collection: Dataset[A]): String
def scoped[A](body: => A): A
def isClosed: Boolean
def close(): Unit
```

```scala
final case class EngineOptions(threads: Int = 4, spill: Option[SpillOptions] = None)
final case class SpillOptions(maxBytes: Long, directory: Path = SpillOptions.defaultDirectory)
```

`QueryOptions` and `CancellationToken`:

```scala
def apply(memoryLimitBytes: Option[Long] = None, timeout: Option[FiniteDuration] = None, cancellation: Option[CancellationToken] = None, maxInputRows: Option[Long] = None, maxResultRows: Option[Long] = None): QueryOptions
def using[A](options: QueryOptions)(body: => A): A
def cancel(): Unit
def isCancelled: Boolean
```

## Rules {#rules}

**Engines**

- Share one engine between threads. Create it once for each process.
- `close` stops new queries and lets the running ones finish. Calling it twice is fine.
- `create(executor)` runs row tasks on your executor and does not close it. The engine still has its own threads for work on columns.
- A Scala action on a dataset, such as `data.collect()`, runs on a shared default engine. Use `engine.collect(data)` or `engine.scoped { … }` to run it on yours.

**Memory**

- The JVM reads `scarlet.memory.limit` once, when the first query starts.
- When the pool is full, a new query waits up to 10 seconds and then fails. A running query that needs more than is left fails at once.
- The limits count groups, sorted rows, join tables, batches and collected results. They do not count your own objects or the objects that `as` makes.

**Spilling**

- `maxBytes` is the limit for all queries of the engine together.
- The folder is created when it is missing. The default in Scala is `scarlet-spill` in `java.io.tmpdir`.
- A query starts to spill when its data takes half of the pool, or when less than a quarter of the pool is free.
- Files are deleted when the query ends. Files of a process that was killed are deleted later by the next process that uses the folder.
- Processes can share a folder if its file system supports file locks.
- These must fit in memory even with spilling on: the result, and the rows of a join or a group that is sorted or ranked afterwards.

**Limits and cancellation**

- All values must be larger than 0.
- `maxResultRows` does not apply to a scalar result. `maxInputRows` does.
- A query checks for a timeout or a cancel between pieces of work. It does not interrupt your own method.
- A cancelled token stays cancelled. Use a new one for the next query.

## Errors {#errors}

| Cause | Exception |
| --- | --- |
| A query needs more than its memory limit or the pool | `MemoryLimitExceededException` |
| A query needs more disk space than `maxBytes` | `ScarletResourceException`. In Java, catch `IllegalArgumentException`. |
| Too many rows | `RowLimitExceededException` |
| Too much time | `java.util.concurrent.TimeoutException` |
| Cancelled | `java.util.concurrent.CancellationException` |
| A closed engine | `IllegalStateException` |
| An option outside its range | `IllegalArgumentException` |

## Not supported {#not-supported}

- More than one machine.
- Memory outside the heap.
- Different memory pools for different engines in one JVM.

## Example {#example}

```java source=examples/Chapters.java#service
```

```java source=examples/Chapters.java#limits
```

```scala source=examples/Chapters.scala#service
```

```scala source=examples/Chapters.scala#limits
```
