import com.ewoodbury.scarlet.api.Dataset

object Aggregate:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5))
    val kept = amounts.filter(_ >= 10)

    println(s"count: ${kept.count()}")
    println(s"sum: ${kept.sum}")
    println(s"first three: ${kept.take(3).mkString(", ")}")
