# User functions: the API guide

Scarlet calls your JVM methods directly, on several query threads at
once, from SQL and from `Dataset` and `Table` plans. Functions are
registered on one engine, never globally: build an immutable
`SqlFunctions` set once, pass it when the engine is created, and call
the functions by name. See [User functions](user-functions.html) for
the details, and the generated
[Scaladoc](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/SqlFunction.html)
and [Javadoc](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/SqlFunctions.html)
for complete listings.

## Defining a function

A function is a Java or Scala method whose JVM signature uses only the
supported types: `int`, `long`, `float`, `double`, `boolean`,
`String`, `LocalDate`, `Instant`, `LocalTime`, `BigDecimal` (with
`decimalResult(precision, scale)`), `UUID`, and `byte[]`. Register a
static method by owner class and name with `SqlFunction.of(lookup,
owner, "method")`, or any bound `MethodHandle` with
`SqlFunction.of(handle)`. Names are case-insensitive and cannot collide
with a built-in SQL name.

```scala source=examples/ApiGuide1505Sql.scala
import java.lang.invoke.{MethodHandles, MethodType}

import com.ewoodbury.scarlet.api.{Column, Dataset, ScarletEngine}
import com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}
import com.ewoodbury.scarlet.sql.*

object ApiGuide1505Sql:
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

Output:

```text
GB 2.02
US 1.05
US 100.0 1.05
GB 200.0 2.02
```

The first block calls `risk` from SQL on an engine created with
`withFunctions`. The second block uses the column extensions:
`withFunctionColumn` appends one computed column, and `filterFunction`
keeps rows where the function returns `true`.

```java source=examples/ApiGuide1505Sql.java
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

public class ApiGuide1505Sql {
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

  public static void main(String[] args) throws Exception {
    SqlFunction risk = SqlFunction.of(MethodHandles.lookup(), ApiGuide1505Sql.class, "risk");
    SqlFunction positive =
        SqlFunction.of(MethodHandles.lookup(), ApiGuide1505Sql.class, "positive");
    SqlFunctions functions = SqlFunctions.builder().add("risk", risk).build();
    Table payments =
        Table.builder()
            .utf8("country", new String[] {"US", "GB"})
            .float64("amount", new double[] {100.0, 200.0})
            .build();

    try (Engine engine = Engine.create(functions)) {
      var result =
          engine.sql(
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

Output:

```text
[GB, 2.02]
[US, 1.05]
[US, 100.0, 1.05]
[GB, 200.0, 2.02]
```

## Nulls

A primitive null argument always yields SQL null without calling the
method. An object null argument does the same, unless `acceptNulls()` is
set, which passes the null to the method (refused when every parameter
is primitive).

```scala source=examples/ApiGuide1505Nulls.scala
import java.lang.invoke.{MethodHandles, MethodType}

import com.ewoodbury.scarlet.api.{Column, Dataset, ScarletEngine}
import com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}
import com.ewoodbury.scarlet.sql.*

object ApiGuide1505Nulls:
  case class Tagged(country: Option[String], tag: String)

  class Describer:
    def describe(country: String): String =
      if country == null then "missing" else country.toLowerCase

  def main(args: Array[String]): Unit =
    val lookup = MethodHandles.lookup()
    // acceptNulls passes a Java null to the method instead of skipping it.
    val tag = SqlFunction
      .of(
        lookup
          .findVirtual(
            classOf[Describer],
            "describe",
            MethodType.methodType(classOf[String], classOf[String]),
          )
          .bindTo(new Describer),
      )
      .acceptNulls()
    val functions = SqlFunctions.builder().add("describe", tag).build()

    val payments = Dataset.fromColumns(
      Vector(
        Column.nullableUtf8("country", Array("US", "GB", "DE"), Array(true, false, true)),
        Column.float64("amount", Array(100.0, 200.0, 300.0)),
      ),
    )

    val engine = ScarletEngine.create().withFunctions(functions)
    try
      engine
        .sql(
          "select country, describe(country) as tag from t order by amount",
          Map("t" -> payments),
        )
        .as[Tagged]
        .foreach { row => println(s"${row.country.getOrElse("Null")} ${row.tag}") }
    finally engine.close()
```

Output:

```text
US us
Null missing
DE de
```

## Errors

A thrown exception other than an `Error` is wrapped in a
`ScarletUserFailure` whose cause is the original exception; an `Error`
propagates unchanged. The result is lazy, so the call runs when the rows
are read.

```java source=examples/ApiGuide1505Error.java
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import java.lang.invoke.MethodHandles;
import java.util.Map;

public class ApiGuide1505Error {
  public static double risk(double amount) {
    throw new IllegalStateException("boom");
  }

  public static void main(String[] args) throws Exception {
    SqlFunction risk = SqlFunction.of(MethodHandles.lookup(), ApiGuide1505Error.class, "risk");
    SqlFunctions functions = SqlFunctions.builder().add("risk", risk).build();
    Table payments =
        Table.builder().float64("amount", new double[] {100.0}).build();

    try (Engine engine = Engine.create(functions)) {
      // Iterate the result: SQL runs when the rows are read.
      engine.sql("select risk(amount) from payments", Map.of("payments", payments)).rows();
    } catch (IllegalArgumentException e) {
      System.out.println("wrapped: " + e.getClass().getSimpleName());
      System.out.println("cause: " + e.getCause().getClass().getSimpleName());
    }
  }
}
```

Output:

```text
wrapped: ScarletUserFailure
cause: IllegalStateException
```

## What is not supported

- No aggregate user functions: every function is a scalar that maps one
  row's columns to one value.
- No global registration: functions live on one engine, and an engine
  created without them cannot call them.
- No user functions inside `COALESCE` or `NULLIF`.
- Methods run from several query threads at once, so they must be
  thread-safe. Mark a function `notDeterministic()` when its result can
  change between calls; the planner then never moves, merges, folds, or
  repeats it.
