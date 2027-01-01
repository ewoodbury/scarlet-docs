# Scarlet

A single-node, accelerated, columnar query engine for the JVM, written in Scala 3. Designed for:

- **Correctness:** strong testing and type safety
- **Simplicity:** 100% pure JVM, no native interface
- **Performance:** on par with DuckDB, ~4x faster than local Spark
- **Usefulness:** made for real-world systems

## Key features {#features}

- **Full SQL:** joins, subqueries, windows, CTEs and set operations.
- **Broad Data Support:** Parquet, CSV, JSON lines, JDBC and JVM objects.
- **Strongly-typed Datasets**: Trace dataset types throughout pipelines.
- **Accelerated UDFs:** call Java/Scala methods directly from SQL and DataFrames.
- **Ready for live services:** memory, row and time limits per query.
- **Nested data:** read, query and write Parquet structs, lists, maps.
- **Easy to add:** 13 MB, no server, no JNI or binaries.

## Query Example {#example}

Run a query over a folder of Parquet files to return JVM objects. In Scala:

```scala source=examples/Home.scala#home
```

 In Java:

```java source=examples/Home.java#home
```

## Performance {#performance}

Scarlet takes about as long as DuckDB on two common benchmarks, once the JVM is warm. The table shows Scarlet's time divided by DuckDB's, so less than 1 means that Scarlet is faster.

| Benchmark | Two passes |
| --- | ---: |
| TPC-H, 1 GB | 1.05 and 1.06 |
| ClickBench, 1 million rows | 0.94 and 0.99 |

These are averages over all queries, measured on December 30, 2026. Some queries take up to 2.3 times as long as in DuckDB, and [Benchmarks](docs/benchmarks.html) names them.

The first queries in a new process are slower, because the JVM has not compiled the code yet. The first large query took 1.5 to 2.5 seconds on a laptop. That matters for a command-line tool, and hardly for a service.

## When to use it {#when}

| Your situation | Use |
| --- | --- |
| A JVM application needs reports, dashboards or batch jobs, and the data fits one machine | Scarlet |
| Spark runs on one machine and takes more setup than work | Scarlet |
| The data is too large for one machine and needs a cluster | Spark or Trino |
| You need transactions, or many small updates | A database such as Postgres |
| A native library is fine, and you do not call your own code for each row | DuckDB |

## Status {#status}

Scarlet is about to make its first release, 0.1. Until then you build it from source, which takes one command. The [Guide](docs/guide.html#install) has the steps. The code is on [GitHub](https://github.com/ewoodbury/scarlet) under the MIT license.
