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

## Engines {#engines}

`ScarletEngine.create()` makes an isolated engine that owns its runtime. Use it with `try`-with-resources; `close` is idempotent and an action after `close` fails. `Sql.run` without an engine uses the process-wide execution service. See [javaapi](api-java.html#engine).

Reading Parquet files and folders without a schema, and serving queries from one reused engine, is covered in [Query Parquet from a Java service](java-service-parquet.html).
