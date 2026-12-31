# `com.ewoodbury.scarlet.sql`

SQL entry points. See the [SQL guide](sql.html) for supported statements and examples.

Method signatures are generated from Scaladoc; use the links below instead of
hand-copied listings. The prose on this page is the hand-written part.

## `Sql`

An empty statement is refused. A statement outside the supported set throws and names the SQL construct. `explain` executes nothing. The four-argument `run` binds `?` placeholders in index order; bound values are compared as data, never parsed as SQL.

[Generated Scaladoc: `Sql`](api/scarlet-sql/com/ewoodbury/scarlet/sql/Sql$.html)

## `PreparedQuery`

One statement, parsed once. The constructor is private; use `Sql.prepare`.

[Generated Scaladoc: `PreparedQuery`](api/scarlet-sql/com/ewoodbury/scarlet/sql/PreparedQuery.html)

`prepare` fails on an empty statement, a syntax error, or mixed `?` / `?n` placeholders. Calls are safe to make concurrently.

## `QueryResult`

`Value` is a scalar aggregate result; `Rows` holds a lazy `Dataset[Row]`. `Value`'s `result` is an `Option[Long]`: `None` is SQL NULL, returned by `sum`, `min`, and `max` over an empty input. `Value`'s `rows` and `result` accessor are not public; match on the case instead.

[Generated Scaladoc: `QueryResult`](api/scarlet-sql/com/ewoodbury/scarlet/sql/QueryResult.html)

Reads each row of a row result as case class `A`, matching columns to field names in any order. A scalar result is refused.

## `SqlParam`

One bound value for a `?` placeholder.

[Generated Scaladoc: `SqlParam`](api/scarlet-sql/com/ewoodbury/scarlet/sql/SqlParam.html)

A value converts to the kind of the column it sits beside. The count and indexes must match the placeholders.

## Engine extension

Importing `com.ewoodbury.scarlet.sql.*` adds these methods to `ScarletEngine`. See the generated [`Sql`](api/scarlet-sql/com/ewoodbury/scarlet/sql/Sql$.html) and [`ScarletEngine`](api/scarlet-api/com/ewoodbury/scarlet/api/ScarletEngine.html) pages for their signatures.

Each runs under the engine's configuration and runtime.
