# Joins

Joins work on key-value datasets: a `Dataset[(K, V)]` joined with a `Dataset[(K, W)]`. The result keeps the key and pairs the values.

| Operation | Result |
| --- | --- |
| `join(other)` | Inner join: `(K, (V, W))` for matching keys |
| `leftOuterJoin(other)` | `(K, (V, Option[W]))`; unmatched left rows keep `None` |
| `rightOuterJoin(other)` | `(K, (Option[V], W))`; unmatched right rows keep `None` |
| `fullOuterJoin(other)` | `(K, (Option[V], Option[W]))` |

Matching keys emit the cartesian product of the two sides. The order of the result is unspecified; sort before collecting when order matters.

## Null keys {#null-keys}

A null key never matches. In an inner join, null keys are dropped on both sides. In an outer join, a null key on the kept side is emitted once with `None`, and a null key on the other side matches nothing.

## Current limits {#limits}

The `Dataset` joins above are the Scala API. SQL inner and left joins on int, long,
decimal, date, timestamp, time, binary, and uuid keys work, and multi-table chains
mixing inner and left joins agree. These SQL shapes are refused by name today:

- A join key that is text: `ON t.name = u.name` is refused, and so are correlated
  `EXISTS` and scalar subqueries that match on a text column.
- An `ON` bound with arithmetic or an offset, such as `c2.year = c1.year - 1` for a
  year-over-year self join.
- An `ON` clause with two key equalities joined by `AND`.
- `select *` over a self join: the right side's key column is dropped from the output.
- A full join, and a right join.

Use `reduceByKey` or SQL with qualified column names for the shapes that work, and
check the refusal message when a shape is not listed here.

## Example {#example}

```scala source=examples/Joins.scala
import com.ewoodbury.scarlet.api.Dataset

object Joins:
  def main(args: Array[String]): Unit =
    val orders = Dataset.ofIntPairs(Array(1, 1, 2, 3), Array(40, 15, 20, 5))
    val names = Dataset.from(Seq(1 -> "ada", 2 -> "grace"))

    val joined = orders.leftOuterJoin(names).sortBy(_._1)
    joined.collect().foreach { case (customer, (amount, name)) =>
      println(s"$customer: $amount ${name.getOrElse("<none>")}")
    }
```

Output:

```scala
1: 40 ada
1: 15 ada
2: 20 grace
3: 5 <none>
```

Customer `3` has no name, so the left outer join keeps the order with `None`.
