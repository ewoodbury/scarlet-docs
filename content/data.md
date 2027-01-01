# Bring in your data

A query reads tables. This chapter shows how to make one from files, from a database and from objects you already have, and which types its columns can have.

## From files {#files}

Parquet is the best format to keep data in. The file knows its own columns, and a query reads only the parts it needs:

```scala source=examples/Guide.scala#query
```

`ParquetReader.source` takes a file, a list of files or a folder.

CSV, JSON and JDBC are in one more artifact, `scarlet-io`, which you add like `scarlet-parquet`. CSV and JSON files do not say what their columns are, so you do:

```scala source=examples/Chapters.scala#csv
```

`NdjsonReader.read` does the same for files with one JSON object on each line.

These two read the whole file into memory at once. For a large file, use `Dataset.fromSource(CsvReader.source(csv, schema))`, which reads in parts when a query runs.

## From a database {#jdbc}

Any JDBC result can be a table. Here it is joined with another one:

```scala source=examples/Chapters.scala#jdbc
```

Scarlet reads the result set once and closes it. A second query on the same table fails, so run the JDBC query again when you need the rows again.

## From your own objects {#objects}

A case class becomes a table, with one column for each field:

```scala source=examples/Chapters.scala#records
```

```scala source=examples/Chapters.scala#table
```

The same kind of class reads the result of a query with `as`. Scarlet matches names, not positions.

## From arrays {#arrays}

If your numbers are already in arrays, hand them over as columns:

```scala source=examples/Chapters.scala#columns
```

The boolean array says which values are present. Here the second reading is null.

## Choosing types {#types}

| For | Use | Not |
| --- | --- | --- |
| Money | `BigDecimal`, a decimal column | `Double`, which rounds |
| Identifiers and counts | `Long` or `Int` | `Double`, which cannot be grouped or joined |
| A day | `LocalDate` | text |
| A moment | `LocalDateTime` or `Instant`, a timestamp in UTC | text |
| A yes or no | `Boolean` | `Int` |

Structs, lists and maps in Parquet files work too. You reach into them with `address.city`, `items[1]` and `tags['region']`.

## Null means unknown {#nulls}

A null is a value that is missing. SQL treats it as unknown, and this surprises people in three places:

- **Comparisons.** `note <> 'rush'` does not keep rows whose note is null. Add `or note is null` when you want them.
- **Counting.** `count(*)` counts rows, and `count(note)` counts the rows that have a note.
- **Joins.** A null key matches nothing, not even another null. `group by` is different: it puts all nulls into one group.

Use `Option` for a field that can be null.

## Writing {#writing}

`ParquetWriter.write(table, path)` writes a table. `CsvWriter` and `NdjsonWriter` work the same way. The rows of a query are a table too, so you can write a result:

```scala source=examples/Chapters.scala#write
```

Every type, its methods and its limits are in [Tables and types](api-tables.html) and [Reading and writing](api-io.html).

Next: [Ask questions with SQL](queries.html).
