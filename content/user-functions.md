# User functions

Scarlet calls your own JVM methods from SQL and from `Dataset`/`Table` plans. A function is
compiled into the engine's per-function hidden-class column loop, so the JIT inlines your method
into the scan: there is no JNI call and no serialization between Scarlet and your code. The
method runs inside the engine's column loop, on several query threads at once.

Functions are registered on one engine, never globally. Build an immutable `SqlFunctions` set
once, pass it when the engine is created, and call the functions by name in SQL or through the
column extensions. Two engines with functions of the same name are independent.

## Defining a function

A function is a Java or Scala method whose JVM signature uses only the supported types (below).
There are three ways to register it:

- A static method, by owner class and name: `SqlFunction.of(lookup, owner, "method")`. An
  overloaded static method needs its signature: `SqlFunction.of(lookup, owner, "method",
  MethodType)`.
- Any bound `MethodHandle`, with `SqlFunction.of(handle)`: an instance method bound to one
  object, found with `findVirtual(...).bindTo(instance)`.
- Options return new immutable values: `acceptNulls()` passes a Java null to object-typed
  parameters instead of skipping the call (refused when every parameter is primitive),
  `notDeterministic()` stops the planner moving, merging, folding, or repeating the call, and
  `decimalResult(precision, scale)` declares a `BigDecimal` result (required for one).

Names are case-insensitive and cannot collide with a built-in SQL name. Arity is zero through
eight. Argument conversions are checked when the statement is bound: the exact kind, `int` to
`long`, and `int` to `double` are accepted; other mismatches name both types.

## Scala example

```scala
import java.lang.invoke.{MethodHandle, MethodHandles, MethodType}

import com.ewoodbury.scarlet.api.{Column, Dataset, ScarletEngine}
import com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}
import com.ewoodbury.scarlet.sql.*

class RiskCalculator:
  def risk(amount: Double, country: String): Double =
    amount / 100.0 + (if country == "US" then 0.05 else 0.02)

val calculator = new RiskCalculator
val handle: MethodHandle =
  MethodHandles
    .lookup()
    .findVirtual(
      classOf[RiskCalculator],
      "risk",
      MethodType.methodType(classOf[Double], classOf[Double], classOf[String]),
    )
    .bindTo(calculator)
val risk = SqlFunction.of(handle)
val functions = SqlFunctions.builder().add("risk", risk).build()

val payments = Dataset.fromColumns(
  Vector(
    Column.utf8("country", Array("US", "GB")),
    Column.float64("amount", Array(100.0, 200.0)),
  ),
)

val engine = ScarletEngine.create().withFunctions(functions)
try
  engine.sql(
    "select country, risk(amount, country) as score from t order by country",
    Map("t" -> payments),
  ) match
    case QueryResult.Rows(rows) => rows.collect().foreach(println)
    case _ => ()
finally engine.close()
```

The same `SqlFunction` values compute columns without SQL, through the `com.ewoodbury.scarlet.sql.*`
extensions on a `Dataset[Row]`:

```scala
val scored = payments.withFunctionColumn("score", risk, "amount", "country")
val kept = scored.filterFunction(positive, "score")
```

`withFunctionColumn` appends one column over the named input columns; `filterFunction` keeps rows
where a `boolean`-returning function is true and drops false or null results. Both plans use the
same column loop, null rules, and exception wrapping as SQL calls, and `explain()` lists the
function under the output column name.

## Java example

```java
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import com.ewoodbury.scarlet.javaapi.sql.TableFunctions;
import java.lang.invoke.MethodHandles;
import java.util.HashMap;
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
    SqlFunctions functions = SqlFunctions.builder()
        .add("risk", SqlFunction.of(MethodHandles.lookup(), ScorePayments.class, "risk"))
        .build();
    Table payments = Table.builder()
        .utf8("country", new String[] {"US", "GB"})
        .float64("amount", new double[] {100.0, 200.0})
        .build();
    Map<String, Table> tables = new HashMap<>();
    tables.put("payments", payments);
    try (Engine engine = Engine.create(functions)) {
      var result = engine.sql(
          "select country, risk(amount, country) as score from payments order by country",
          tables);
      for (com.ewoodbury.scarlet.javaapi.Row row : result.rows()) {
        System.out.println(java.util.Arrays.toString(row.values()));
      }
    }
  }
}
```

For Java tables without SQL, `com.ewoodbury.scarlet.javaapi.sql.TableFunctions` provides the same
two operations:

```java
SqlFunction risk = SqlFunction.of(MethodHandles.lookup(), ScorePayments.class, "risk");
SqlFunction positive = SqlFunction.of(MethodHandles.lookup(), ScorePayments.class, "positive");
Table scored = TableFunctions.withColumn(payments, "score", risk, "amount", "country");
Table kept = TableFunctions.filter(scored, positive, "score");
```

The returned table is lazy, keeps the input columns, and runs the function in the same column
loop as SQL.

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

## Errors and `explain`

A thrown exception is wrapped in a `ScarletException` naming the function, with the original
exception as its cause; an `Error` is not swallowed. `explain()` lists every user function name
in the plan, including the output column name for `withFunctionColumn` and `withColumn`.

`CASE` evaluates a user function only on rows that choose its `THEN` or `ELSE` arm, and in
`WHERE` with `AND`, cheap built-in conjuncts run before a conjunct containing a user function.
`COALESCE` and `NULLIF` refuse user functions. Text and binary results are ordinary columns and
count against the query memory limit.
