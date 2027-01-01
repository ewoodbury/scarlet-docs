# Work in code

Some rules are easier to write in your own language than in SQL, and some exist there already. There are two ways to use them: call a method from a query, or work with typed data in Scala.

## Call your own method {#functions}

Any method that takes and returns simple values can be used on columns. Take this one:

```java source=examples/Chapters.java#fee
```

You can call it from SQL, by giving it a name when you create an engine. The [Guide](guide.html#function) does that. You can also add its result to a table as a column:

```java source=examples/Chapters.java#function
```

`TableFunctions.filter` keeps the rows for which a method returns `true`. In Scala, tables have `withFunctionColumn` and `filterFunction`.

Three rules keep this safe:

- **The method must be thread-safe.** Several threads call it at the same time.
- **Say so when the result can change.** Scarlet may call a method fewer times than there are rows. Mark it with `notDeterministic()` if it uses a clock, a counter or a random number.
- **A null argument skips the call.** The result is null. Use `acceptNulls()` if the method wants to see nulls.

## Work with typed data in Scala {#datasets}

A `Dataset[A]` is like a Scala collection that does its work later and on several threads. Use it for data that does not look like a table:

```scala source=examples/Chapters.scala#dataset
```

It prints:

```text
(to,3)
(be,2)
(do,1)
```

The steps describe the work, and `take` starts it. `collect`, `count`, `first` and `reduce` start it too.

The function in `reduceByKey` must give the same result in any order and any grouping, as `+` does. Scarlet adds up parts on different threads and then adds up the parts.

## Join two datasets {#joins}

Datasets of pairs can be joined by their first value:

```scala source=examples/Chapters.scala#join
```

```text
(1,(ada,Some(London)))
(2,(grace,None))
```

## Which one to use {#which}

Use SQL when the data has columns. It is faster, because Scarlet can look inside the statement: it knows which columns you need and which rows you drop. It cannot look inside a Scala function, so `table.filter(row => …)` reads every column and makes an object for each row.

Use a dataset when the logic does not fit SQL, or when the data is a list of your own values. There is no Java version: in Java, use SQL with your own methods.

All operations are in [Datasets](api-dataset.html), and [User functions](api-functions.html) lists the types a method can use.

Next: [Run in a service](services.html).
