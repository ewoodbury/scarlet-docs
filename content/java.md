# Java

Scarlet targets the JVM and exposes Java-visible entry points for tables and SQL. Java 17 or newer is required, the same as for Scala callers.

## Setup {#setup}

The umbrella artifact is `com.ewoodbury:scarlet_3:0.1.0-SNAPSHOT`. It brings the API, SQL, execution, and the Scala 3 runtime transitively. There is no Maven Central release yet: run `sbt publishLocal` in the Scarlet checkout to publish the artifacts to the local Ivy repository (`~/.ivy2/local`), and point Maven, Gradle, or sbt at that repository or your own until a remote release exists.

Maven:

```xml
<dependency>
  <groupId>com.ewoodbury</groupId>
  <artifactId>scarlet_3</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Gradle:

```groovy
implementation("com.ewoodbury:scarlet_3:0.1.0-SNAPSHOT")
```

sbt:

```scala
libraryDependencies += "com.ewoodbury" % "scarlet_3" % "0.1.0-SNAPSHOT"
```

## Java program {#program}

Save this as `Totals.java`. It builds a table from typed columns, runs one SQL statement, and prints the resulting rows:

```java source=examples/Totals.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import java.util.Arrays;
import java.util.Map;

public class Totals {
  public static void main(String[] args) {
    Table orders = Table.builder()
        .int32("customer", new int[] {1, 1, 2, 2, 3})
        .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
        .build();

    QueryResult result = Sql.run(
        "select customer, sum(amount) as total from orders group by customer order by customer",
        Map.of("orders", orders)
    );

    if (result.isScalar()) {
      System.out.println(result.scalarValue());
    } else {
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
```

## Output {#output}

```text
[1, 55]
[2, 100]
[3, 5]
```

The Java entry points are in `com.ewoodbury.scarlet.javaapi`. `Table.builder` builds a table, `Sql.run` runs a statement, and `QueryResult` holds the rows. The [API Reference](api-java.html) documents the full Java surface; the [SQL guide](sql.html) covers the statements.

## Custom Java functions {#custom-functions}

Register a static Java method as a SQL function, then run it in SQL with an engine
created from the function set:

```java source=examples/CustomFunctions.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import com.ewoodbury.scarlet.javaapi.sql.TableFunctions;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import java.util.Map;

public class CustomFunctions {

  public static double fee(double amount) {
    return amount * 1.02;
  }

  public static boolean over(double amount) {
    return amount > 100.0;
  }

  public static void main(String[] args) {
    Table orders = Table.builder()
        .utf8("customer", new String[] {"ada", "grace", "linus"})
        .float64("amount", new double[] {120.0, 80.0, 250.0})
        .build();

    SqlFunction fee = SqlFunction.of(MethodHandles.lookup(), CustomFunctions.class, "fee");
    SqlFunction over = SqlFunction.of(MethodHandles.lookup(), CustomFunctions.class, "over");
    SqlFunctions functions = SqlFunctions.builder()
        .add("fee", fee)
        .add("over", over)
        .build();

    try (Engine engine = Engine.create(functions)) {
      QueryResult result = engine.sql(
          "select customer, fee(amount) as charged from orders order by customer",
          Map.of("orders", orders));
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }

    Table charged = TableFunctions.withColumn(orders, "charged", fee, "amount");
    Table big = TableFunctions.filter(charged, over, "amount");
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(big)) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
```

Output:

```text
[ada, 122.4]
[grace, 81.6]
[linus, 255.0]
[ada, 120.0, 122.4]
[linus, 250.0, 255.0]
```

The same `SqlFunction` also works without SQL through `TableFunctions.withColumn`
and `TableFunctions.filter`, as in the second half of the example. A function is
called from several query threads at once, so it must be thread-safe; by default
a `null` argument gives a `null` result without calling the method, and
`SqlFunction.acceptNulls()` passes Java `null` to object-typed parameters
instead. See [user functions](user-functions.html) for supported types and the
full rules.

## Engines {#engines}

`ScarletEngine.create()` makes an isolated engine that owns its runtime. Use it with `try`-with-resources; `close` is idempotent and an action after `close` fails. `Sql.run` without an engine uses the process-wide execution service. See [javaapi](api-java.html#engine).

Reading Parquet files and folders without a schema, and serving queries from one reused engine, is covered in [Query Parquet from a Java service](java-service-parquet.html).
