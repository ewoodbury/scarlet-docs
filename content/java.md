# Java

Scarlet targets the JVM and exposes Java-visible static entry points for wide collections and SQL. Java 17 or newer is required, the same as for Scala callers.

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

Save this as `Totals.java`. It builds a wide table from typed columns, runs one SQL statement, and prints the resulting rows:

```java source=examples/Totals.java
import com.ewoodbury.scarlet.api.DistCollection;
import com.ewoodbury.scarlet.core.WideInput;
import com.ewoodbury.scarlet.core.WideRow;
import com.ewoodbury.scarlet.sql.Sql;
import com.ewoodbury.scarlet.sql.SqlResult;
import java.util.List;
import java.util.Map;
import scala.collection.immutable.Vector;
import scala.jdk.javaapi.CollectionConverters;

public class Totals {
  public static void main(String[] args) {
    Vector<WideInput> columns = Vector.from(CollectionConverters.asScala(List.of(
      WideInput.ints("customer", new int[] {1, 1, 2, 2, 3}),
      WideInput.longs("amount", new long[] {40L, 15L, 20L, 80L, 5L})
    )));

    DistCollection<WideRow> orders = DistCollection.ofColumns(columns, 2);

    scala.collection.immutable.Map<String, DistCollection<WideRow>> tables =
      scala.collection.immutable.Map.from(
        CollectionConverters.asScala(Map.of("orders", orders))
      );

    SqlResult result = Sql.run(
      "select customer, sum(amount) as total from orders group by customer",
      tables
    );

    if (result instanceof SqlResult.Rows rows) {
      for (WideRow row : CollectionConverters.asJava(rows.rows().collect())) {
        System.out.println(row.cells());
      }
    } else if (result instanceof SqlResult.Value value) {
      System.out.println(value.result());
    }
  }
}
```

## Output {#output}

```scala
Vector(Int32(1), Int64(55))
Vector(Int32(2), Int64(100))
Vector(Int32(3), Int64(5))
```

The Java example goes through the same planner and columnar execution path as the Scala and SQL examples. `DistCollection.ofColumns`, `WideInput.ints` / `longs`, and `Sql.run` are static methods on the public JVM classes, so the call site uses no Scala syntax.
