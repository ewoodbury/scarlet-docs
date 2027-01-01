# About Scarlet

Scarlet is a query engine that you add to a JVM application as a library. It runs SQL over files, database results and your own objects, in the same process as the rest of your code.

## Why it exists {#why}

Many JVM applications need to answer questions about data: a report, a dashboard, a nightly job. The usual choices each have a cost. Loops over objects are slow and long. Spark is built for a cluster. DuckDB is fast, and it is native code outside the JVM.

Scarlet fills that gap. It is for data that fits one machine, in an application that already runs on the JVM.

## What makes it different {#different}

- **It is only JVM code.** There is no native library to ship and no server to run. Your profiler, debugger and heap settings work on it as they do on your own code.
- **It calls your methods directly.** A query can use a Scala or Java method on each row, without copying data to another process or language.
- **It is fast.** Scarlet keeps data in columns and works on thousands of rows at a time. Once the JVM is warm, it takes [about as long as DuckDB](benchmarks.html) on two common benchmarks.

## Correct first {#correct}

A wrong answer is worse than no answer. Three habits follow from that:

- **Compare.** The tests run the same queries in Scarlet and in DuckDB, and compare the results. All 99 queries of the TPC-DS benchmark agree on a small data set.
- **Refuse.** When Scarlet does not support something, it says so and names it. It does not guess.
- **Stop.** In SQL, a number that does not fit is an error, and a query over its memory limit fails with a clear message.

## What it is not {#not}

Scarlet is not a database: it has no transactions, and it does not store your tables. It does not run on a cluster. It does not read Iceberg or Delta tables yet.

## The project {#project}

Scarlet is written in Scala 3 by Ethan Woodbury, and has an API for Scala and one for Java. It is open source under the MIT license. Version 0.1 will be its first release.

Questions, bugs and ideas are welcome on [GitHub](https://github.com/ewoodbury/scarlet/issues).

To try it, start with the [Guide](guide.html).
