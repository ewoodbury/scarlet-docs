import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503Actions:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5))

    // Actions run the plan. sum on an Int dataset returns a Long.
    println(s"count: ${amounts.count()}")
    println(s"sum: ${amounts.sum}")
    println(s"first: ${amounts.first()}")
    println(s"first two: ${amounts.take(2).mkString(", ")}")
