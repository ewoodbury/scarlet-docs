# API reference

This section describes all of Scarlet's public API. It is written so that a person or an AI agent can write correct code from it without reading Scarlet's source.

Every page has the same parts in the same order: **Import**, **Signatures**, **Rules**, **Errors**, **Not supported**, **Example**. The signatures are checked against the source, and the examples are compiled.

All pages in one text file: [llms-full.txt](llms-full.txt).

AGENT-COPY-BUTTON

## Find a page {#pages}

| Task | Page |
| --- | --- |
| Run a statement, prepare it, pass values, read its result | [Running SQL](api-sql.html) |
| Check what a statement can contain | [SQL language](sql.html) |
| Build a table, choose a column type, read a cell | [Tables and types](api-tables.html) |
| Read or write Parquet, CSV, NDJSON or JDBC | [Reading and writing](api-io.html) |
| Set threads, disk space, memory, limits, timeouts | [Engine and options](api-engine.html) |
| Call your own method on columns | [User functions](api-functions.html) |
| Transform typed data in Scala | [Datasets](api-dataset.html) |
| Catch a failure | [Errors](api-errors.html) |
| Measure and observe queries | [Metrics and monitoring](api-metrics.html) |

## Requirements {#requirements}

- JDK 17 or newer. Scala 3.9 or newer for the Scala API. Java needs no Scala compiler.
- Version `0.1.0-SNAPSHOT`. It is not on Maven Central: run `sbt publishLocal` in a checkout of `https://github.com/ewoodbury/scarlet`. The artifacts go to `~/.ivy2/local`.

Add the artifacts that you use. They have the group `com.ewoodbury` and the same version:

| Artifact | Contains |
| --- | --- |
| `scarlet_3` | Tables, SQL, engines, user functions. Always needed. |
| `scarlet-parquet_3` | Parquet |
| `scarlet-io_3` | CSV, NDJSON and JDBC |

```scala
libraryDependencies += "com.ewoodbury" %% "scarlet" % "0.1.0-SNAPSHOT"
```

```xml
<dependency>
  <groupId>com.ewoodbury</groupId>
  <artifactId>scarlet_3</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Maven and Gradle do not read `~/.ivy2/local` by default. [Use Scarlet from Java](java.html#install) has the Gradle settings.

## Packages {#packages}

| Package | For | Contains |
| --- | --- | --- |
| `com.ewoodbury.scarlet.javaapi` | Java | `Table`, `Columns`, `Row`, `ScarletEngine`, `Cursor`, `Batch`, `ColumnView`, `EngineOptions`, `QueryOptions`, `Cancellation`, `TableSource`, metrics |
| `com.ewoodbury.scarlet.javaapi.sql` | Java, and functions in Scala | `Sql`, `Engine`, `PreparedQuery`, `QueryResult`, `SqlFunction`, `SqlFunctions`, `TableFunctions` |
| `com.ewoodbury.scarlet.javaapi.io` | Java | `Io`, `Jdbc` |
| `com.ewoodbury.scarlet.javaapi.parquet` | Java | `Parquet`, `Compression` |
| `com.ewoodbury.scarlet.api` | Scala | `Dataset`, `Table`, `Column`, `ScarletEngine` |
| `com.ewoodbury.scarlet.sql` | Scala | `Sql`, `PreparedQuery`, `QueryResult`, `SqlParam`, and methods added to `ScarletEngine` and tables |
| `com.ewoodbury.scarlet.io` | Scala | `CsvReader`, `CsvWriter`, `NdjsonReader`, `NdjsonWriter`, `Jdbc` |
| `com.ewoodbury.scarlet.parquet` | Scala | `ParquetReader`, `ParquetWriter`, `ParquetCompression`, `RowGroupFilter` |
| `com.ewoodbury.scarlet.core` | Both | Exceptions. Scala also: `Row`, `Cell`, `ColumnKind`, `ColumnField`, `EngineOptions`, `SpillOptions`, `QueryOptions`, `CancellationToken`, metrics |

Packages with `internal` in the name are not public. Do not use them.

## Rules for correct code {#rules}

1. **In Java, import from `javaapi` only**, and exceptions from `core`. Some names, such as `ScarletEngine` and `QueryOptions`, exist in both APIs, and the two do not mix.
2. **In Java, there are two engines.** `javaapi.sql.Engine` runs SQL. `javaapi.ScarletEngine` collects, counts and measures a `Table`.
3. **Tables are lazy.** An action runs the plan, and a second action runs it again.
4. **SQL gets its tables from the map you pass.** There is no catalog and no `CREATE TABLE`.
5. **Write names in SQL without double quotes.** A quoted column or table name is not found.
6. **Pass values as parameters**, not inside the statement.
7. **Order is not guaranteed** without `ORDER BY` or `sortBy`.
8. **Check [SQL language](sql.html#not-supported) before you use less common SQL.** Scarlet refuses what it does not support.
9. **Use decimals for money.** A `double` cannot be a key of a group or a join.
10. **Close engines and cursors.** Both are `AutoCloseable`.
11. **Do not retry a `ScarletException`.**

## A complete program {#example}

```java source=examples/SqlEngine.java
```

```scala source=examples/SqlParams.scala
```
