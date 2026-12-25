# Quickstart

Scarlet 0.1.0-SNAPSHOT is built from source. You need JDK 17 or newer, Scala 3.10.1, and sbt 1.10.11.

## Build from source {#build}

Run these from the repository root. `publishLocal` installs the publishable modules in your local Ivy repository; there is no Maven Central release yet.

```sh
sbt compile
sbt test
sbt publishLocal
```

Then add the umbrella dependency to your build:

```scala
libraryDependencies += "com.ewoodbury" %% "scarlet" % "0.1.0-SNAPSHOT"
```

## First Scala program {#scala}

```scala
import com.ewoodbury.scarlet.api.DistCollection

val orders = DistCollection(
  Seq("ada" -> 40, "ada" -> 15, "grace" -> 20, "grace" -> 80, "linus" -> 5),
  numPartitions = 2
)

val totals = orders
  .filter { case (_, amount) => amount >= 10 }
  .map { case (customer, amount) => customer -> amount.toLong }
  .reduceByKey(_ + _)

totals.collect() // Seq("ada" -> 55L, "grace" -> 100L)
```

## First SQL query {#sql}

`Sql.run` takes one SELECT statement and a map of table names to wide collections. Here `orders` is built from two typed columns, `customer` and `amount`:

```scala
import com.ewoodbury.scarlet.api.DistCollection
import com.ewoodbury.scarlet.core.WideInput
import com.ewoodbury.scarlet.sql.{Sql, SqlResult}

val orders = DistCollection.ofColumns(
  Vector(
    WideInput.ints("customer", Array(1, 1, 2, 2, 3)),
    WideInput.longs("amount", Array(40L, 15L, 20L, 80L, 5L))
  ),
  numPartitions = 2
)

Sql.run(
  "select customer, sum(amount) as total from orders group by customer",
  Map("orders" -> orders)
) match
  case SqlResult.Rows(rows) => rows.collect().foreach(row => println(row.cells))
  case SqlResult.Value(total, _) => println(total)
```

Using Java 17+? The [Java page](java.html) has build coordinates and a complete program.
