# Coming from Spark or DuckDB

If you know Spark or DuckDB, you know most of Scarlet. You make tables, run SQL over them, and read the rows. This page shows what is different.

## The shape of a program {#shape}

There is no session and no connection. You pass your tables to the query, and get your own type back:

```scala source=examples/Migration1512Plain.scala
```

It prints:

```text
customer 1: total 55
customer 2: total 100
customer 3: total 5
```

## What you know, and what to use {#translate}

| In Spark | In DuckDB | In Scarlet |
| --- | --- | --- |
| `SparkSession` | A connection | Nothing for a script, one `ScarletEngine` for a service |
| `createOrReplaceTempView` | `CREATE VIEW` | The names in the map that you pass |
| `spark.read.parquet(path)` | `read_parquet(path)` | `Dataset.fromSource(ParquetReader.source(path))` |
| `DataFrame` operations | The relational API | SQL, or a typed `Dataset` |
| A UDF | A Python or C++ UDF | [Any method of yours](datasets.html#functions) |
| `cache()` | A temporary table | Nothing. A table is read again for each query. |

## Differences in SQL {#sql}

| | Spark | DuckDB | Scarlet |
| --- | --- | --- | --- |
| Runs on | A cluster | One machine | One machine, in your JVM |
| `7 / 2` | `3.5` | `3.5` | `3.5` |
| Whole division | `7 div 2` | `7 // 2` | `7 // 2` |
| `1 / 0` | An error | Infinity | Infinity |
| Nulls in `ORDER BY x` | First | Last | Last |
| Nulls in `ORDER BY x DESC` | Last | Last | Last |
| `"name"` | Text | A column | Refused. Write names without quotes. |

Scarlet supports less SQL than either. [SQL language](sql.html#not-supported) lists what it refuses, and what to write instead.
