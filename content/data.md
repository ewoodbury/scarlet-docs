# Bring in your data

A query reads tables. This chapter shows how to make one from files, from a database and from objects you already have, and which types its columns can have.

## From files {#files}

Parquet is the best format to keep data in. The file knows its own columns, and a query reads only the parts it needs:

```java source=examples/Guide.java#query
```

Give `Parquet.scan` a file, a list of files or a folder. In Scala, use `Dataset.fromSource(ParquetReader.source(path))`.

CSV and JSON files do not say what their columns are, so you do:

```java source=examples/Chapters.java#csv
```

```scala source=examples/Chapters.scala#csv
```

`Io.readNdjson` and `NdjsonReader.read` do the same for files with one JSON object on each line. `Parquet.scan` reads rows when a query runs. The CSV and JSON readers read the whole file into memory at once, so turn a large CSV file into Parquet first.

## From a database {#jdbc}

Any JDBC result can be a table. Here it is joined with another one:

```java source=examples/Chapters.java#jdbc
```

```scala source=examples/Chapters.scala#jdbc
```

Scarlet reads the result set once and closes it. A second query on the same table fails, so run the JDBC query again when you need the rows again.

## From your own objects {#objects}

A Java record or a Scala case class becomes a table, with one column for each field:

```java source=examples/Chapters.java#records
```

```java source=examples/Chapters.java#table
```

```scala source=examples/Chapters.scala#records
```

```scala source=examples/Chapters.scala#table
```

The same record type reads the result of a query with `as`. Scarlet matches names, not positions.

## From arrays {#arrays}

If your numbers are already in arrays, hand them over as columns:

```java source=examples/Chapters.java#columns
```

```scala source=examples/Chapters.scala#columns
```

The boolean array says which values are present. Here the second reading is null.

## Choosing types {#types}

| For | Use | Not |
| --- | --- | --- |
| Money | `BigDecimal`, a decimal column | `double`, which rounds |
| Identifiers and counts | `long` or `int` | `double`, which cannot be grouped or joined |
| A day | `LocalDate` | text |
| A moment | `LocalDateTime` or `Instant`, a timestamp in UTC | text |
| A yes or no | `boolean` | `int` |

Structs, lists and maps in Parquet files work too. You reach into them with `address.city`, `items[1]` and `tags['region']`.

## Null means unknown {#nulls}

A null is a value that is missing. SQL treats it as unknown, and this surprises people in three places:

- **Comparisons.** `note <> 'rush'` does not keep rows whose note is null. Add `or note is null` when you want them.
- **Counting.** `count(*)` counts rows, and `count(note)` counts the rows that have a note.
- **Joins.** A null key matches nothing, not even another null. `group by` is different: it puts all nulls into one group.

In Java, use `Long` and not `long` for a field that can be null. In Scala, use `Option`.

## Writing {#writing}

`Parquet.write(table, path)` writes a table, and so do `Io.writeCsv` and `Io.writeNdjson`. In Scala, use `ParquetWriter`, `CsvWriter` and `NdjsonWriter`. The table can be the result of a query in Scala, so you can read, change and write in a few lines.

Every type, its methods and its limits are in [Tables and types](api-tables.html) and [Reading and writing](api-io.html).

Next: [Ask questions with SQL](queries.html).
