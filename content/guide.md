# User Guide

The User Guide explains how to use Scarlet from Scala. It is written for the public API in `com.ewoodbury.scarlet.api`: `Dataset`, `Table`, `Column`, and the `ScarletEngine` type.

Read it in order:

1. [Datasets and tables](datasets.html) — building data, laziness, and actions.
2. [Transformations](transformations.html) — `map`, `filter`, set operations, sorting, and aggregation.
3. [Joins](joins.html) — inner and outer joins over key-value datasets.
4. [Types and nulls](types.html) — column kinds, cells, and null semantics.

The [Quickstart](quickstart.html) is a shorter first build. The [SQL](sql.html) and [Java](java.html) pages cover those front ends. The [API Reference](api-dataset.html) documents every public type and method, for Scala and Java.

## Engines {#engines}

A `Dataset` is lazy. Building one runs nothing. An action — `collect`, `count`, `take`, `first`, `sum`, `reduce`, or `explain` — runs the plan and returns a result.

Actions run through the process-wide execution service by default. `ScarletEngine` is the isolated form: one engine owns its runtime, runs actions under its own configuration with `collect`, `count`, `explain`, and `scoped`, and stops admitting actions on `close`. `close` is idempotent; `isClosed` reports whether it has run; an action after `close` fails with `IllegalStateException`.

Scala programs normally do not create an engine directly: the `ScarletEngine` constructor is private, and no public Scala factory exists on `main`. The Java entry point `com.ewoodbury.scarlet.javaapi.ScarletEngine.create()` creates one; the Java guide covers it. Per-query bounds are set with `QueryOptions` on individual actions, not on the engine.

## What is not here {#scope}

The Scala API has no expression DSL and no window functions. Expressions are ordinary Scala functions passed to `map` and `filter`. Grouping by key is `reduceByKey`; richer aggregation and windows are available in SQL. The [SQL page](sql.html) covers both.
