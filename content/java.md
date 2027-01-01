# Use Scarlet from Java

Scarlet has its own API for Java, made of records, builders and `java.util` types. The ideas are those of the earlier chapters. This page shows the parts you need to know.

## Install {#install}

You need JDK 17 or newer, and no Scala compiler. Build Scarlet once, as [Getting started](guide.html#install) shows. With Gradle:

```groovy
repositories {
    ivy {
        url = uri("${System.getProperty("user.home")}/.ivy2/local")
        patternLayout {
            artifact("[organisation]/[module]/[revision]/[type]s/[artifact].[ext]")
            ivy("[organisation]/[module]/[revision]/ivys/ivy.xml")
        }
    }
    mavenCentral()
}

dependencies {
    implementation("com.ewoodbury:scarlet_3:0.1.0-SNAPSHOT")
    implementation("com.ewoodbury:scarlet-parquet_3:0.1.0-SNAPSHOT")
}
```

With Maven, use the same coordinates: group `com.ewoodbury`, artifacts `scarlet_3` and `scarlet-parquet_3`. For CSV, JSON or JDBC, add `scarlet-io_3`.

Import Scarlet's classes from packages that start with `com.ewoodbury.scarlet.javaapi`. Only the exceptions come from `com.ewoodbury.scarlet.core`. If your editor offers two classes called `QueryOptions` or `ScarletEngine`, take the one in `javaapi`.

## Make tables from records {#records}

A table is a `Table`. A `public` record describes its rows:

```java source=examples/Guide.java#records
```

```java source=examples/Guide.java#write
```

Use `Long` and not `long` for a field that can be null. If your values are in arrays, use `Table.builder()`.

## Query a file {#query}

`Parquet.scan` takes a file, a list of files or a folder. `as` turns each row into a record, and matches names:

```java source=examples/Guide.java#spend
```

```java source=examples/Guide.java#query
```

The types must match too. A count is a `long`, and a sum of `BigDecimal` is a `BigDecimal`.

There are other ways to read a result:

| You want | Use |
| --- | --- |
| One number, from a query such as `select count(*) from orders` | `result.scalarValue()` |
| Rows without a record | `result.rows()` |
| A `java.util.stream.Stream` | `result.stream()`, and close it |
| A large result as arrays | `result.openCursor()`, and close it |

## Call your own method {#function}

A `public static` method needs only its class and its name:

```java source=examples/Guide.java#fee
```

```java source=examples/Guide.java#function
```

Several threads call it at once, so it must be thread-safe. SQL can use it on an engine that was created with these functions, as the next step does.

## Use one engine in a service {#engine}

`Engine` runs SQL. Create one when the service starts, share it, and close it at the end:

```java source=examples/Guide.java#engine
```

Parameters are plain Java values in a `List`. To set the number of threads, or to let large queries use the disk, create the engine with options:

```java source=examples/Chapters.java#service
```

There is a second class, `ScarletEngine`. It has no SQL. It collects, counts and measures a `Table` directly.

## Handle failures {#errors}

`ScarletUserException` and `ScarletUnsupportedException` are interfaces, and Java cannot catch an interface. Catch a class, and check the type:

```java source=examples/Chapters.java#errors
```

A query that takes too long throws `TimeoutException`. Scarlet does not declare it, so the compiler refuses a `catch` for it alone. Catch `Exception` and check the type.

## From Scala to Java {#differences}

The other chapters use Scala. This table translates what you see there:

| In Scala | In Java |
| --- | --- |
| `Dataset[Row]` | `Table` |
| `Dataset.fromSource(ParquetReader.source(path))` | `Parquet.scan(path)` |
| `CsvReader`, `NdjsonReader` and their writers | `Io` |
| `result.as[Total]` | `result.as(Total.class)` |
| `SqlParam.Text("ada")` | `"ada"` |
| `SpillOptions` | `EngineOptions.builder().spillTo(…)` |
| `CancellationToken` | `Cancellation` |
| Typed datasets with `map` and `reduceByKey` | Not available. Use SQL with your own methods. |
| The rows of a result are a table | They are not. Read them with `as`, and make a table with `Table.fromRecords`. |

The pages of the [API reference](api.html) list the Java signatures before the Scala ones.
