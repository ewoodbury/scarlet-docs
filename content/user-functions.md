# User functions

Because Scarlet runs entirely on the JVM, you can reuse existing Scala and Java methods in SQL and in `Dataset` and `Table` queries. Scarlet calls your code directly while processing columns, on several query threads at once, with no JNI boundary and no serialization. Common method signatures run in a generated column loop; other supported signatures use a generic typed column loop.

Functions are registered on one engine, never globally. Build an immutable `SqlFunctions` set
once, pass it when the engine is created, and call the functions by name in SQL or through the
column extensions. Two engines with different functions under the same name are independent. The
registration types (`SqlFunction`, `SqlFunctions`, and the Java `Engine` and `TableFunctions`
entry points) are in `com.ewoodbury.scarlet.javaapi.sql` and are used from both Scala and Java.
See [SQL](sql.html) for statements and [Explain](explain.html) for plan output.

## Defining a function

A function is a Java or Scala method whose JVM signature uses only the supported types (below).
There are two ways to register it:

- A static method, by owner class and name: `SqlFunction.of(lookup, owner, "method")`. An
  overloaded static method needs its signature: `SqlFunction.of(lookup, owner, "method",
  MethodType)`.
- Any bound `MethodHandle`, with `SqlFunction.of(handle)`: an instance method bound to one
  object, found with `findVirtual(...).bindTo(instance)`.

Options return new immutable values: `acceptNulls()` passes a Java null to object-typed
parameters instead of skipping the call (refused when every parameter is primitive),
`notDeterministic()` stops the planner moving, merging, folding, or repeating the call, and
`decimalResult(precision, scale)` declares a `BigDecimal` result (required for one).

Names are case-insensitive and cannot collide with a built-in SQL name. Arity is zero through
eight. Argument conversions are checked when the statement is bound or the column plan is built:
the exact kind, `int` to `long`, and `int` to `double` are accepted; other mismatches name both
types.

## Scala example

```scala
import java.lang.invoke.{MethodHandles, MethodType}

import com.ewoodbury.scarlet.api.{Column, Dataset, ScarletEngine}
import com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}
import com.ewoodbury.scarlet.sql.*

object UserFunctions:
  case class Scored(country: String, score: Double)
  case class Kept(country: String, amount: Double, score: Double)

  class RiskCalculator:
    def risk(amount: Double, country: String): Double =
      amount / 100.0 + (if country == "US" then 0.05 else 0.02)
    def positive(score: Double): Boolean = score > 0.0

  def main(args: Array[String]): Unit =
    val calculator = new RiskCalculator
    val lookup = MethodHandles.lookup()
    val risk = SqlFunction.of(
      lookup
        .findVirtual(
          classOf[RiskCalculator],
          "risk",
          MethodType.methodType(classOf[Double], classOf[Double], classOf[String]),
        )
        .bindTo(calculator),
    )
    val positive = SqlFunction.of(
      lookup
        .findVirtual(
          classOf[RiskCalculator],
          "positive",
          MethodType.methodType(classOf[Boolean], classOf[Double]),
        )
        .bindTo(calculator),
    )
    val functions = SqlFunctions.builder().add("risk", risk).build()

    val payments = Dataset.fromColumns(
      Vector(
        Column.utf8("country", Array("US", "GB")),
        Column.float64("amount", Array(100.0, 200.0)),
      ),
    )

    val engine = ScarletEngine.create().withFunctions(functions)
    try
      engine
        .sql(
          "select country, risk(amount, country) as score from t order by country",
          Map("t" -> payments),
        )
        .as[Scored]
        .foreach { scored => println(s"${scored.country} ${scored.score}") }
    finally engine.close()

    val scored = payments.withFunctionColumn("score", risk, "amount", "country")
    val kept = scored.filterFunction(positive, "score")
    Sql
      .run("select country, amount, score from kept", Map("kept" -> kept))
      .as[Kept]
      .foreach { row => println(s"${row.country} ${row.amount} ${row.score}") }
```

The `com.ewoodbury.scarlet.sql.*` extensions work on a `Dataset[Row]` (a `Table`) with a known
input schema, such as `Dataset.fromColumns`, `Dataset.fromRecords`, a Parquet source, or a prior
function column. `withFunctionColumn` appends one column over the named input columns;
`filterFunction` keeps rows where a `boolean`-returning function is true and drops false or null
results. Both plans use the same column loop, argument conversions, null rules, and exception
wrapping as SQL calls. A missing column, wrong arity, unconvertible argument, duplicate output
name, or non-boolean filter function is refused when the plan is built, before an action runs.

## Java example

```java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import com.ewoodbury.scarlet.javaapi.sql.TableFunctions;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import java.util.Map;

public class ScorePayments {
  public static double risk(double amount, String country) {
    double base = amount / 100.0;
    if ("US".equals(country)) {
      return base + 0.05;
    }
    if ("GB".equals(country)) {
      return base + 0.02;
    }
    return base;
  }

  public static boolean positive(double value) {
    return value > 0.0;
  }

  public static void main(String[] args) {
    SqlFunction risk = SqlFunction.of(MethodHandles.lookup(), ScorePayments.class, "risk");
    SqlFunction positive =
        SqlFunction.of(MethodHandles.lookup(), ScorePayments.class, "positive");
    SqlFunctions functions = SqlFunctions.builder().add("risk", risk).build();
    Table payments = Table.builder()
        .utf8("country", new String[] {"US", "GB"})
        .float64("amount", new double[] {100.0, 200.0})
        .build();

    try (Engine engine = Engine.create(functions)) {
      var result = engine.sql(
          "select country, risk(amount, country) as score"
              + " from payments order by country",
          Map.of("payments", payments));
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }

    Table scored = TableFunctions.withColumn(payments, "score", risk, "amount", "country");
    Table kept = TableFunctions.filter(scored, positive, "score");
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(kept)) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
```

`Engine` (`com.ewoodbury.scarlet.javaapi.sql`) runs SQL and holds the function registry;
`ScarletEngine` (`com.ewoodbury.scarlet.javaapi`) runs the lazy `Table` returned by
`TableFunctions`. `TableFunctions.withColumn` appends a column over the named input columns, and
`TableFunctions.filter` keeps rows where the function returns `true` and drops false or null
results. The returned table is lazy, keeps the input columns, and runs the function in the same
column loop as SQL.

## Supported types

| Type | Scarlet kind |
| --- | --- |
| `int` | Int32 |
| `long` | Int64 |
| `float` | Float32 |
| `double` | Float64 |
| `boolean` | Bool |
| `String` | Utf8 |
| `LocalDate` | Date |
| `Instant` | Timestamp |
| `LocalTime` | Time |
| `BigDecimal` | Decimal, with `decimalResult(precision, scale)` |
| `UUID` | Uuid |
| `byte[]` | Binary |

`int` to `long` and `int` to `double` conversions are lossless and accepted. An object result
may be null.

## Nulls, determinism, and concurrency

- A primitive null argument always yields SQL null without calling the method.
- An object null argument does the same unless `acceptNulls()` is set, which passes the null to
  the method. `acceptNulls()` is refused when every parameter is primitive.
- A function is assumed deterministic. Mark a function `notDeterministic()` if its result can
  change between calls; the planner then never moves, merges, folds, or repeats it.
- Methods are called from several query threads at once. Make them thread-safe.

## Errors and explain

A thrown exception other than an `Error` is wrapped in a `ScarletUserFailure` (a
`ScarletUserException` and an `IllegalArgumentException`) whose message names the function and
whose cause is the original exception; an `Error` propagates unchanged.

`explain()` adds a `functions:` section listing each distinct function name in the plan. SQL
calls use the registered name; function columns use their output column name (`score` above);
filters use the name `filter`. See [Explain](explain.html) for plan output.

`CASE` uses selection-aware masks: a function in a `THEN` or `ELSE` arm runs only on rows that
choose that arm, and conditions are evaluated only after earlier arms fail. In `WHERE` with
`AND`, cheap built-in conjuncts run before a conjunct containing a user function, in either
written order. `COALESCE` and `NULLIF` refuse user functions. Text and binary results are ordinary
columns and count against the query memory limit.
