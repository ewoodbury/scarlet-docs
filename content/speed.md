# Make it fast

Scarlet is fast without tuning. When one query is not, work through this page from top to bottom. The first steps help the most.

## 1. Measure it warm {#warm}

The JVM compiles code while it runs, so the first queries of a process are several times slower than later ones. Before you compare anything, run the query about twenty times and use the last runs.

In a service, run your most important statements once at startup, before you accept traffic.

## 2. Read less {#read-less}

Reading is often most of the work.

- **Name the columns you need.** `select *` reads all of them.
- **Use Parquet.** A query reads only some columns and some parts of the file. It has to read a CSV file from start to end.
- **Sort files by the column you filter on.** A Parquet file keeps the smallest and largest value of each part. If the file is sorted by day, a filter on the day skips most parts.

## 3. Return less {#return-less}

Let the query do the counting. Returning a million rows to add them up in a loop costs more than the sum. Use `limit` with `order by` when you show a page, and [read batches](queries.html#large) when you do need everything.

## 4. Look at the plan {#explain}

`explain` says what Scarlet will do, and runs nothing:

```scala source=examples/Chapters.scala#explain
```

The end of its output matters most:

```text
path: columnar
physical:
WideProject(WideFilter3(Scan))
```

`path: columnar` is the fast path. If it says row fallback, it also gives the reason. Your own Scala functions in `map`, `filter` and `sortBy` are a common one: write that step in SQL.

## 5. Measure what it used {#measure}

```scala source=examples/Chapters.scala#measure
```

If a query spills, it needs more memory than it has. Give it more, or join and group fewer rows.

## 6. Choose cheaper types {#types}

Whole numbers and dates are the fastest keys. Text costs more, most of all when there are many different values. Decimals of up to 18 digits are fast, and longer ones are slower.

## What to expect {#expect}

On standard tests with one gigabyte of data, a warm Scarlet takes about as long as DuckDB. [Benchmarks](benchmarks.html) has the numbers, and names the queries that are slower.

If you write Java, one more chapter is for you: [Use Scarlet from Java](java.html).
