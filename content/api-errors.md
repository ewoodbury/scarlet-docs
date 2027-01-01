# Errors

Every failure that Scarlet raises, what causes it, and what to do.

## Import {#import}

- Java and Scala: `com.ewoodbury.scarlet.core.*`

## Types {#types}

Four traits group the failures. In Scala, catch the trait. In Java, a trait is an interface and cannot be caught, so catch the class.

| Group (trait) | Classes | Java superclass | Meaning | What to do |
| --- | --- | --- | --- | --- |
| `ScarletUserException` | `ScarletUserFailure` | `IllegalArgumentException` | The statement, a name, a value or a file is wrong | Fix it. The message names the part. |
| `ScarletUnsupportedException` | `ScarletUnsupportedFailure` | `IllegalArgumentException` | Scarlet does not support this | Write it in another way |
| `ScarletResourceException` | `MemoryLimitExceededException`, `RowLimitExceededException` | `IllegalArgumentException` | The query is over a limit | Raise the limit, or ask for less |
| `ScarletCancelledException` | `ScarletCancellationException` | `java.util.concurrent.CancellationException` | The query was cancelled | Nothing |
| `ScarletCancelledException` | a private class | `java.util.concurrent.TimeoutException` | The query took too long | Raise the limit, or ask for less |

`ScarletException` is the parent of all four.

Some failures in the data are plain JDK exceptions:

| Exception | Cause |
| --- | --- |
| `IllegalArgumentException` | Division by zero with `//` or `%`, integer overflow, a cast that does not fit, a wrong option |
| `IllegalStateException` | A closed engine, or the wrong method for a [scalar result](api-sql.html#rules) |
| `java.io.IOException` | The disk failed |

## Signatures {#signatures}

```scala
trait ScarletException
trait ScarletUserException extends ScarletException
trait ScarletUnsupportedException extends ScarletException
trait ScarletResourceException extends ScarletException
trait ScarletCancelledException extends ScarletException
```

`MemoryLimitExceededException` has the fields `limitBytes` and `observedBytes`. `RowLimitExceededException` has `limitRows` and `observedRows`.

## Rules {#rules}

- Do not retry a `ScarletException`. The same call fails again. One exception: when many queries share the pool, a `MemoryLimitExceededException` can go away when others finish.
- Scarlet retries a task by itself when the disk fails for a moment, up to three times.
- To handle "the request was bad" in one place, catch `IllegalArgumentException`. Put the classes for limits before it.
- `TimeoutException` is a checked exception in Java. Scarlet throws it without declaring it, so the compiler does not let you write `catch (TimeoutException e)` around a Scarlet call alone. Catch `Exception` and test its type.
- Names in SQL and types are checked in `run`. Values are checked while the rows are read, so put both inside the `try`.

## Example {#example}

```java source=examples/Chapters.java#errors
```

```scala source=examples/Chapters.scala#errors
```
