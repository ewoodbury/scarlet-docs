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
