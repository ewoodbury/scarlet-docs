# Query Parquet from a Java service

A Java 17 service that embeds Scarlet and reads Parquet files without declaring a schema. The columns come from the files, so the same code works when a file gains a column or a new file appears in a folder.

## Setup

The umbrella artifact is `com.ewoodbury:scarlet_3:0.1.0-SNAPSHOT`. It brings the API, SQL, execution, and the Scala 3 runtime transitively. There is no Maven Central release yet: run `sbt publishLocal` in the Scarlet checkout to publish the artifacts to the local Ivy repository, and point Maven at that repository or your own until a remote release exists. See [Java](java.html#setup) for Gradle and sbt coordinates.

Maven:

```xml
<dependency>
  <groupId>com.ewoodbury</groupId>
  <artifactId>scarlet_3</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## Reading Parquet without a schema

`Parquet.scan` returns a lazy table over one file, over every `.parquet` file below a folder, or over an explicit list of paths in order. All files must have the same columns. Rows are read when a query runs, not when the table is created:

```java
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import java.nio.file.Path;
import java.util.List;

public class ScanPaths {
  public static void main(String[] args) {
    Table oneFile = Parquet.scan(Path.of("data/orders-1.parquet"));
    Table folder = Parquet.scan(Path.of("data/orders"));
    Table named = Parquet.scan(
        List.of(Path.of("data/orders-1.parquet"), Path.of("data/orders-2.parquet")));
  }
}
```

`Parquet.columns(path)` reads the column names and types of a file or folder without reading rows. `Parquet.read(path, columns)` is the older form that requires the columns in order; prefer `scan` when the schema should come from the files.

## Running SQL with a parameter

Prepare once, then run the same query with different tables and parameters. Parameters bind as data, never as SQL text:

```java
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class ParameterizedQuery {
  public static void main(String[] args) {
    Table folder = Parquet.scan(Path.of("data/orders"));
    try (Engine engine = Engine.create()) {
      PreparedQuery byCustomer =
          engine.prepare("select customer, amount from orders where customer = ? order by amount");
      QueryResult rows = byCustomer.run(
          Map.of("orders", folder),
          List.of(2),
          QueryOptions.builder().build());
      for (Row row : rows.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
```

## One engine for the service

Create one `Engine` at startup, reuse it for every query, and close it when the service shuts down. `Engine` is independent of the process-wide service used by the static `Sql.run`: closing the engine does not affect other engines, and `close` is idempotent. Use it with try-with-resources, as above.

A fresh process is slower than a warm one because it pays for JVM and library startup and for the first query's parse and planning before it can read a file. A warm process reuses the engine and its runtime, so the same query goes straight to reading and computing. Start the engine early, before the first request, and keep it alive for the lifetime of the service.

## Complete program

This program writes two Parquet files, reads the folder and one file back with `Parquet.scan`, runs a parameterized query and a grouped query on one engine, and prints the rows:

```java source=examples/ParquetService.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class ParquetService {
  public static void main(String[] args) throws Exception {
    Path dir = Files.createTempDirectory("scarlet-orders");
    Parquet.write(
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build(),
        dir.resolve("orders-1.parquet"));
    Parquet.write(
        Table.builder()
            .int32("customer", new int[] {2, 3})
            .int64("amount", new long[] {80L, 5L})
            .build(),
        dir.resolve("orders-2.parquet"));

    // One file, or every .parquet file below a folder, with no schema declared:
    // the columns come from the files.
    Table oneFile = Parquet.scan(dir.resolve("orders-1.parquet"));
    Table allFiles = Parquet.scan(dir);

    try (Engine engine = Engine.create()) {
      PreparedQuery byCustomer =
          engine.prepare("select customer, amount from orders where customer = ? order by amount");
      QueryResult rows = byCustomer.run(
          Map.of("orders", allFiles),
          List.of(2),
          com.ewoodbury.scarlet.javaapi.QueryOptions.builder().build());
      for (Row row : rows.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }

      // The same engine serves the next query, over the single-file table.
      QueryResult totals = engine.sql(
          "select customer, sum(amount) as total from orders group by customer order by customer",
          Map.of("orders", oneFile));
      for (Row row : totals.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }

    Files.delete(dir.resolve("orders-1.parquet"));
    Files.delete(dir.resolve("orders-2.parquet"));
    Files.delete(dir);
  }
}
```

Output:

```text
[2, 20]
[2, 80]
[1, 55]
[2, 20]
```

The first two rows come from the parameterized query over the folder; the last two are the grouped totals over the single file. See the [API reference](api-java-io.html) for the full Java Parquet and SQL surface.
