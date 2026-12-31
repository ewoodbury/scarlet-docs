# Scarlet

Fast SQL inside your JVM. Query Parquet, CSV, JSON lines and your own objects from Java or Scala. Scarlet runs in your process: no server, no cluster and no native library.

## A query {#example}

A folder of Parquet files goes in, and a list of your own objects comes out. In Java:

```java source=examples/Home.java#home
```

In Scala:

```scala source=examples/Home.scala#home
```

The columns come from the files, and only the ones that the query needs are read. The [Guide](docs/guide.html) starts here and takes about 15 minutes.

## What you get {#features}

- **SQL that covers real reports.** Joins, grouping, window functions, `with`, subqueries, set operations and parameters.
- **Your own methods in SQL.** Register a Java or Scala method and call it by name. It is a normal method call, with no copy to another process or language.
- **Limits for a shared service.** Memory, rows and time can be limited for each query, and all queries of a JVM share one memory pool.
- **Two small dependencies.** About 13 MB of jars, all of it JVM code, on JDK 17 or newer.
- **Clear refusals.** What Scarlet does not support fails with a message that names it.

## When to use it {#when}

| Your situation | Use |
| --- | --- |
| A JVM application needs reports, dashboards or batch jobs, and the data fits one machine | Scarlet |
| Spark runs on one machine and takes more setup than work | Scarlet |
| The data needs a cluster | Spark or Trino |
| You need transactions, or many small updates | A database such as Postgres |
| A native library is fine, and you do not call your own code for each row | DuckDB |

## Speed {#benchmarks}

Scarlet takes about as long as DuckDB on two common benchmarks, once the JVM is warm. The table shows Scarlet's time divided by DuckDB's, so less than 1 means that Scarlet is faster.

| Benchmark | Two passes |
| --- | ---: |
| TPC-H, 1 GB | 1.05 and 1.06 |
| ClickBench, 1 million rows | 0.94 and 0.99 |

These are averages over all queries, measured on December 30, 2026. Some queries take up to 2.3 times as long as in DuckDB, and [Benchmarks](docs/benchmarks.html) names them.

The first queries in a new process are slower, because the JVM has not compiled the code yet. The first large query took 1.5 to 2.5 seconds on a laptop. That matters for a command-line tool, and hardly for a service.

## Status {#status}

Scarlet is about to make its first release, 0.1. Until then you build it from source, which takes one command. The [Guide](docs/guide.html#install) has the steps. The code is on [GitHub](https://github.com/ewoodbury/scarlet) under the MIT license.
