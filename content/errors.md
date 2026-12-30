# Errors

Scarlet reports bad input, unsupported statements, resource limits, cancellation, and timeouts
as separate categories. Retrying a `ScarletException` does not succeed: the same call fails the same way. Catch the specific
type when you want to react to one kind; catch `IllegalArgumentException` when any bad-input or
unsupported failure should be handled the same.

## The public types

| Catch this | Raised when | Also catchable as |
| --- | --- | --- |
| `ScarletUserException` | Bad input, a SQL syntax error, or a schema mismatch (for example a missing column or table) | `IllegalArgumentException` |
| `ScarletUnsupportedException` | A statement, function, or plan shape Scarlet does not support | `IllegalArgumentException` |
| `ScarletResourceException` | A resource limit: `MemoryLimitExceededException` when a memory limit is exceeded, `RowLimitExceededException` when a row cap is exceeded | `IllegalArgumentException` |
| `ScarletCancelledException` | A query is cancelled or times out | the JDK types below |
| `java.util.concurrent.CancellationException` | A query is cancelled with a cancellation token | — |
| `java.util.concurrent.TimeoutException` | A query runs past the timeout set in `QueryOptions` | — |

`ScarletException` is the common supertype of the four Scarlet categories. The two concrete
failure classes a host sees most often are `ScarletUserFailure` (a `ScarletUserException`) and
`ScarletUnsupportedFailure` (a `ScarletUnsupportedException`); their messages are unchanged, so
you can still match on the message text if you need to.

`MemoryLimitExceededException` carries the limit and the observed bytes as fields
(`limitBytes`, `observedBytes`); `RowLimitExceededException` carries the row limit and the
observed count. Both extend `IllegalArgumentException`, so a host that only distinguishes
"too much input" from everything else can catch the category, `ScarletResourceException`, instead.

## Catching in Scala {#scala}

```scala
import com.ewoodbury.scarlet.core.{QueryOptions, ScarletUserException}
import com.ewoodbury.scarlet.sql.Sql

val t = Dataset.fromColumns(Vector(Column.int64("n", Array(1L, 20L))))
val tables = Map("t" -> t)
try Sql.run("select n from t where n > 10", tables)
catch
  case _: ScarletUserException => println("bad input, syntax, or schema")
  case _: IllegalArgumentException => println("any other rejected call")
```

`QueryOptions` sets a timeout and a cancellation token. Cancellation is cooperative: the query
stops at its next checkpoint — query start, a task attempt, or a morsel dispatch — so a single
long user function is not preempted:

```scala
import scala.concurrent.duration.*

val token = new com.ewoodbury.scarlet.core.CancellationToken
val options = QueryOptions(timeout = Some(30.seconds), cancellation = Some(token))
token.cancel() // from another thread: the query fails with CancellationException
```

## Catching in Java {#java}

In Java, catch the concrete class, such as `ScarletUserFailure`, or the corresponding JDK exception.

```java
import com.ewoodbury.scarlet.core.ScarletUserFailure;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Map;

public class CatchErrors {
  public static void main(String[] args) throws Exception {
    Table table = Table.builder()
        .int64("n", new long[] {1L, 20L})
        .build();
    Map<String, Table> tables = Map.of("t", table);
    try {
      Sql.run("select n from t where n > 10", tables);
    } catch (ScarletUserFailure e) {
      System.out.println("bad input, syntax, or schema");
    }
  }
}
```

A timeout or a `Cancellation.cancel()` call stops the query at its next checkpoint with
`java.util.concurrent.TimeoutException` or `java.util.concurrent.CancellationException`:

```java
import com.ewoodbury.scarlet.javaapi.Cancellation;
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import java.time.Duration;

public class CancelQuery {
  public static void main(String[] args) throws Exception {
    Cancellation cancellation = Cancellation.create();
    QueryOptions options = QueryOptions.builder()
        .timeout(Duration.ofSeconds(30))
        .cancellation(cancellation)
        .build();
    cancellation.cancel(); // from another thread
  }
}
```

## Retries

Scarlet's retry policy never retries a `ScarletException`: user, unsupported, resource, and
cancellation failures are permanent. With the default policy, only `IOException`,
`UncheckedIOException`, and `TimeoutException` are retried. A host retry loop around a Scarlet
call should treat every `ScarletException` as permanent and retry only the transient kinds.
