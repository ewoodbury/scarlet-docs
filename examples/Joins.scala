import com.ewoodbury.scarlet.api.Dataset

object Joins:
  def main(args: Array[String]): Unit =
    val orders = Dataset.ofIntPairs(Array(1, 1, 2, 3), Array(40, 15, 20, 5))
    val names = Dataset.from(Seq(1 -> "ada", 2 -> "grace"))

    val joined = orders.leftOuterJoin(names).sortBy(_._1)
    joined.collect().foreach { case (customer, (amount, name)) =>
      println(s"$customer: $amount ${name.getOrElse("<none>")}")
    }
