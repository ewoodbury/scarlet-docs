# Datasets and tables

A `Dataset[A]` is a lazy, immutable collection of elements of type `A`. Transformations build a plan; nothing runs until an action is called.

## Building a dataset {#build}

The `Dataset` companion builds datasets from in-memory data:

- `Dataset.from(data)` — one partition, in input order.
- `Dataset.ofInts`, `ofLongs`, `ofBools`, `ofStrings`, `ofDoubles`, `ofFloats`, `ofIntPairs`, `ofLongPairs` — one partition copied from arrays. The caller's arrays are not retained.
- `Dataset.fromRecords(values)` — a table of case-class values. Columns are the fields, in declaration order; `Option` fields are nullable.
- `Dataset.fromColumns(columns)` — a table built from `Column` factories, in one partition.
- `Dataset.fromSource(source)` — a lazy scan of a `TableSource`; rows are read when an action runs.

A `Table` is a `Dataset[Row]`: a dataset whose elements are rows of typed cells. SQL and the file readers speak `Table`.

## Columns {#columns}

`Column` factories build one named, typed column each. Every factory copies the caller's arrays. The `nullable*` factories take a `present` mask of the same length; a `false` entry is a null cell.

```scala
Column.int32("customer", Array(1, 1, 2, 2, 3))
Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L))
Column.utf8("note", Array("first", "second", "first", "second", "first"))
```

## Actions {#actions}

Actions run the plan and return a result:

- `collect()` returns an `Iterable[A]`.
- `count()` returns the number of elements as a `Long`.
- `take(n)` returns the first `n` elements as a `List`.
- `first()` returns the first element, or throws `NoSuchElementException` on an empty dataset.
- `reduce(op)` folds all elements with `op`, or throws `NoSuchElementException` on an empty dataset.
- `sum` sums an `Int`, `Long`, `Double`, or `Float` dataset.
- `explain()` returns a plan description without running user functions.
- `collectColumns()` returns columnar batches for a `Table`; `openColumns()` returns a `ColumnarCursor` over them.

## Example {#example}

```scala source=examples/Table.scala
import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.Sql

object Table:
  case class Order(customer: Int, amount: Long, note: String)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
        Column.utf8("note", Array("first", "second", "first", "second", "first")),
      ),
    )

    println(s"rows: ${orders.count()}")
    Sql
      .run("select customer, amount, note from orders", Map("orders" -> orders))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount} ${order.note}") }
```

Output:

```text
rows: 5
1 40 first
1 15 second
2 20 first
2 80 second
3 5 first
```
