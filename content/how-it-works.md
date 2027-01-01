# How Scarlet works

Four ideas explain most of what Scarlet does. Read this page once, and the rest of the guide will make sense.

## It is a library {#library}

Scarlet runs inside your process, like a JSON parser does. There is no server, no cluster and no session to start. You call a method, the work happens on threads in your own process, and plain objects come back.

This has one consequence to remember: a query shares the heap with your application. [Running in a service](services.html) shows how to keep each in its place.

## A table is a plan {#lazy}

A `Table` (in Scala, a `Dataset[Row]`) does not hold rows. It holds a description of where the rows come from. A query adds steps to that description, and it runs only when you ask for its rows:

```java source=examples/Chapters.java#lazy
```

```scala source=examples/Chapters.scala#lazy
```

Waiting has a purpose. Scarlet sees the whole question before it starts, so it can read only the columns that the query names and skip the parts of a file that cannot match.

Two things follow:

- **A result runs again each time you ask.** Calling `rows()` twice runs the query twice. Keep the rows if you need them again.
- **Most errors in the SQL appear at once, and errors in the data appear later.** An unknown column fails in `run`. A division by zero fails in `rows()`.

One case does not wait. A query that gives a single number, such as `select count(*) from orders`, runs at once and holds the number.

## Work happens by column {#columns}

A list of Java objects stores each order together: its id, its customer, its amount. Scarlet stores each column together instead: all ids in one `long[]`, all amounts in another.

A sum then walks over one array of numbers. It does not follow a pointer for each row, and it does not touch the columns it does not need. Most of Scarlet's speed comes from this. It works on a few thousand rows at a time, on several threads.

You see columns in two places. You can [build a table from arrays](data.html#arrays), and you can [read a large result as arrays](queries.html#large).

## Scarlet refuses what it cannot do {#refuse}

Scarlet supports a large part of SQL, and not all of it. When it meets something else, it throws an exception that names the part. It does not guess, and it does not return an answer that is nearly right.

The rules for the parts that it supports are those of DuckDB. Scarlet's tests run the same statements in both and compare the answers.

Next: [Bring in your data](data.html).
