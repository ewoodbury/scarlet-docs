# Run in a service

A script runs one query and ends. A service runs many at once, next to your other code, for months. This chapter covers what changes.

## One engine for the process {#engine}

Create one engine when the service starts, share it between all threads, and close it when the service stops. Creating one for each request wastes threads.

```java source=examples/Chapters.java#service
```

```scala source=examples/Chapters.scala#service
```

Use about as many threads as you want Scarlet to take from the machine. The default is 4.

## Prepare statements {#prepare}

A prepared statement is parsed once. Each run fills in its values and can use other tables. It is safe to share between threads.

## Limit every query {#limits}

One bad request should not take the whole heap. Give each query a budget:

```java source=examples/Chapters.java#limits
```

```scala source=examples/Chapters.scala#limits
```

A query that goes over its budget fails with an exception that names the limit. Other queries go on.

## Understand memory {#memory}

There are two limits, and you need both.

- **The pool is for all queries together.** It is half of the heap. Change it with `-Dscarlet.memory.limit=60%` or `-Dscarlet.memory.limit=4g`. When it is full, a new query waits up to 10 seconds for room and then fails.
- **The query limit is for one query.** It is `memoryLimitBytes` above.

The limits cover what Scarlet keeps while it works: groups, sorted rows, join tables and results. They do not cover your own objects, such as the list that `as` returns. Leave room for them in the heap.

## Use the disk for large work {#spill}

Spilling means writing data that does not fit to temporary files. It is off until you name a folder and the most disk space it can use, as `spillTo` does above.

With it on, groups, joins, sorts and window functions over large files can use more data than the pool holds. The result still has to fit in memory. So do the rows of a join or a group that is sorted or ranked afterwards.

Scarlet deletes the files when the query ends. Files left by a process that was killed are deleted by the next one that uses the folder.

## Stop a query {#cancel}

```java source=examples/Chapters.java#cancel
```

```scala source=examples/Chapters.scala#cancel
```

A query looks for this between small pieces of work, so it stops soon and not at once. It cannot interrupt your own method while that runs.

## Handle failures {#errors}

```java source=examples/Chapters.java#errors
```

```scala source=examples/Chapters.scala#errors
```

Do not retry these. The same query on the same data fails again. The one exception is a memory failure while many queries were running: it can succeed later, when the service is less busy.

## Watch it {#watch}

- **Metrics:** register a listener to hear when queries start, spill or leave the fast path.
- **Java Flight Recorder:** Scarlet writes events for queries, stages and spilled files in the category `Scarlet`.
- **Logs:** Scarlet uses `System.Logger`, so its lines go where your other JDK logs go.

[Metrics and monitoring](api-metrics.html) has the events and fields, and [Engine and options](api-engine.html) has every setting.

Next: [Make it fast](speed.html).
