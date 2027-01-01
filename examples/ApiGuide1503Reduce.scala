import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503Reduce:
  def main(args: Array[String]): Unit =
    val orders = Dataset.from(
      Seq("ada" -> 40, "ada" -> 15, "grace" -> 20, "grace" -> 80),
    )

    // reduceByKey folds the values of each key with an associative, commutative op.
    val totals = orders.reduceByKey(_ + _).sortBy(_._1)
    totals.collect().foreach { case (customer, total) => println(s"$customer: $total") }
