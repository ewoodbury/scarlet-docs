# Sessions, engine and configuration: the API guide

An engine is a closeable handle over a configuration: it owns its runtime
pools, and actions run under it on the calling thread. A `Dataset` built with
the companion also runs through the static facade, and a `Table` in Java runs
through an engine. See [Configuration](configuration.html),
[Query limits](limits.html), [Operations](operations.html),
[`api-dataset`](api-dataset.html), and [`javaapi`](api-java.html) for the
concepts and signatures, and the generated
[Scaladoc](api/scarlet-api/com/ewoodbury/scarlet/api/ScarletEngine.html) and
[Javadoc](api/scarlet-api/com/ewoodbury/scarlet/javaapi/ScarletEngine.html)
for complete listings.

## Creating and closing an engine

`ScarletEngine.create()` makes an engine over the default configuration:
four worker threads and 8192-row columnar batches. `isClosed` reports
whether `close()` has run. Actions after `close()` fail with
`IllegalStateException`; `close()` itself is idempotent and does not wait
for an action already running.

```scala source=examples/ApiGuide1501DefaultEngine.scala
import com.ewoodbury.scarlet.api.{Dataset, ScarletEngine}

object ApiGuide1501DefaultEngine:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5)).sortBy(identity)

    // create() makes an engine over the default configuration.
    val engine = ScarletEngine.create()
    println(s"count: ${engine.count(amounts)}")
    println(s"values: ${engine.collect(amounts).toList.mkString(", ")}")

    engine.close()
    println(s"closed: ${engine.isClosed}")
```

Output:

```text
count: 5
values: 5, 15, 20, 40, 80
closed: true
```

The Java form uses try-with-resources:

```java source=examples/ApiGuide1501JavaEngine.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class ApiGuide1501JavaEngine {
  public static void main(String[] args) throws Exception {
    Table amounts =
        Table.builder().int32("amount", new int[] {40, 15, 20}).build();

    // create() makes an engine over the default configuration.
    ScarletEngine engine = ScarletEngine.create();
    System.out.println("count: " + engine.count(amounts));
    for (Row row : engine.collect(amounts)) {
      System.out.println(Arrays.toString(row.values()));
    }
    engine.close();
    System.out.println("closed: " + engine.isClosed());
  }
}
```

Output:

```text
count: 3
[40]
[15]
[20]
closed: true
```

## Thread count

The only engine setting is the worker thread count. In Scala it is
`EngineOptions(threads = n)`; in Java it is
`EngineOptions.builder().threads(n).build()`. The default is four, and a
value below one is refused.

```scala source=examples/ApiGuide1501ThreadOptions.scala
import com.ewoodbury.scarlet.api.{Dataset, ScarletEngine}
import com.ewoodbury.scarlet.core.EngineOptions

object ApiGuide1501ThreadOptions:
  def main(args: Array[String]): Unit =
    val options = EngineOptions(threads = 2)
    println(s"options: $options")

    // create(options) makes an engine that owns two worker threads.
    val engine = ScarletEngine.create(options)
    println(s"count: ${engine.count(Dataset.ofInts(Array(40, 15, 20)))}")
    engine.close()
```

Output:

```text
options: EngineOptions(2)
count: 3
```

A host that already has a pool can borrow it instead: `create(executor)`
uses the host's `ExecutorService` for row tasks. Closing the engine does
not stop the borrowed pool.

```java source=examples/ApiGuide1501BorrowedExecutor.java
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ApiGuide1501BorrowedExecutor {
  public static void main(String[] args) throws Exception {
    Table amounts =
        Table.builder().int32("amount", new int[] {40, 15, 20}).build();

    ExecutorService pool = Executors.newFixedThreadPool(2);
    ScarletEngine engine = ScarletEngine.create(pool);
    System.out.println("count: " + engine.count(amounts));
    engine.close();
    // Closing the engine does not stop the borrowed pool.
    System.out.println("pool running: " + !pool.isShutdown());
    pool.shutdown();
  }
}
```

Output:

```text
count: 3
pool running: true
```

## Per-query options

`QueryOptions` bounds one action without changing the engine for other
queries: a memory limit, a timeout, a cancellation token, and input and
result row bounds. Every field defaults to `None` (no bound). In Scala the
companion `apply` takes named `Option` fields; in Java the builder leaves
each setting unset by default. See
[Configuration](configuration.html#per-query-options) and
[Query limits](limits.html).

```scala source=examples/ApiGuide1501QueryOptions.scala
import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{QueryOptions, RowLimitExceededException}
import scala.concurrent.duration.*

object ApiGuide1501QueryOptions:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5)).sortBy(identity)

    // QueryOptions bounds one action: a memory limit, a timeout, and a
    // result-row bound. The defaults are all None (no bound).
    val options = QueryOptions(
      memoryLimitBytes = Some(64L * 1024L * 1024L),
      timeout = Some(30.seconds),
      maxResultRows = Some(3L),
    )
    try
      amounts.collect(options)
    catch
      // A result-row bound fails the action instead of truncating it.
      case _: RowLimitExceededException => println("exceeded: RowLimitExceededException")
    println(s"unbounded: ${amounts.collect().toList.mkString(", ")}")
```

Output:

```text
exceeded: RowLimitExceededException
unbounded: 5, 15, 20, 40, 80
```

```java source=examples/ApiGuide1501JavaQueryOptions.java
import com.ewoodbury.scarlet.core.RowLimitExceededException;
import com.ewoodbury.scarlet.javaapi.Cancellation;
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.time.Duration;
import java.util.concurrent.CancellationException;

public class ApiGuide1501JavaQueryOptions {
  public static void main(String[] args) throws Exception {
    Table amounts =
        Table.builder().int32("amount", new int[] {40, 15, 20, 80, 5}).build();
    ScarletEngine engine = ScarletEngine.create();

    // QueryOptions bounds one action: a memory limit, a timeout, and a
    // result-row bound. The defaults are all unset (no bound).
    QueryOptions options =
        QueryOptions.builder()
            .memoryLimitBytes(64L * 1024L * 1024L)
            .timeout(Duration.ofSeconds(30))
            .maxResultRows(2L)
            .build();
    try {
      engine.collect(amounts, options);
    } catch (RowLimitExceededException e) {
      // A result-row bound fails the action instead of truncating it.
      System.out.println("exceeded: RowLimitExceededException");
    }
    // A count is a scalar, so maxResultRows does not bound it.
    System.out.println("count: " + engine.count(amounts));

    Cancellation token = Cancellation.create();
    token.cancel();
    try {
      engine.count(amounts, QueryOptions.builder().cancellation(token).build());
    } catch (CancellationException e) {
      System.out.println("cancelled: " + e.getClass().getSimpleName());
    }
    engine.close();
  }
}
```

Output:

```text
exceeded: RowLimitExceededException
count: 5
cancelled: ScarletCancellationException
```

## Timeouts and cancellation

A `timeout` fires the query's cancellation token when it elapses; the
action fails at its next checkpoint with `TimeoutException`. Cancellation
is cooperative: a single long user function is not preempted. A
`cancellation` token another thread can cancel fails the action the same
way, with `CancellationException`.

```scala source=examples/ApiGuide1501Cancellation.scala
import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{CancellationToken, QueryOptions}
import java.util.concurrent.CancellationException

object ApiGuide1501Cancellation:
  def main(args: Array[String]): Unit =
    val token = new CancellationToken
    token.cancel()

    // A cancelled token fails the action at its next checkpoint.
    try
      Dataset.ofInts(Array(40, 15, 20)).collect(QueryOptions(cancellation = Some(token)))
    catch
      case e: CancellationException => println(s"cancelled: ${e.getClass.getSimpleName}")
```

Output:

```text
cancelled: ScarletCancellationException
```

`QueryOptions.using(options)(body)` binds options for one body in Scala
and restores the previous binding when it returns; `QueryOptions.current`
reads the binding in effect on the thread. See
[Configuration](configuration.html#precedence).

## Process-wide settings

Two inputs change defaults for the whole JVM, read once when the first
query starts: the system property `scarlet.memory.limit` (a share such as
`60%` or a size such as `4g`; half the heap by default) sets the process
memory pool, and `scarlet.preload=false` turns off background class
loading. There is no configuration file or service loader that overrides
engine configuration, and no thread-count setting other than the one above
per engine. See [Configuration](configuration.html#environment-and-system-properties)
and [Operations](operations.html#sizing-the-jvm).

## What is not supported

- No configuration file, service loader, or per-query spill caps: spill
  settings are process-wide engine defaults, and the public
  `QueryOptions` APIs do not set them. See
  [Configuration](configuration.html#spill).
- No engine settings beyond thread count: batch size and pool sizing are
  fixed defaults.
- No cluster or distributed execution: one engine runs inside one JVM.
  See [Query limits](limits.html#what-0-1-does-not-do).
