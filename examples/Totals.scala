import com.ewoodbury.scarlet.api.Dataset

object Totals:
  def main(args: Array[String]): Unit =
    val orders = Dataset.from(
      Seq("ada" -> 40, "ada" -> 15, "grace" -> 20, "grace" -> 80, "linus" -> 5),
    )

    val totals = orders
      .filter { case (_, amount) => amount >= 10 }
      .map { case (customer, amount) => customer -> amount.toLong }
      .reduceByKey(_ + _)
      .sortBy(_._1)

    totals.collect().foreach { case (customer, total) => println(s"$customer: $total") }
