import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503Sets:
  def main(args: Array[String]): Unit =
    val first = Dataset.ofInts(Array(1, 2, 2, 3))
    val second = Dataset.ofInts(Array(2, 4))

    println(s"distinct: ${first.distinct().collect().toSeq.sorted.mkString(", ")}")
    println(s"union: ${first.union(second).collect().toSeq.sorted.mkString(", ")}")
    println(s"intersect: ${first.intersect(second).collect().toSeq.sorted.mkString(", ")}")
    println(s"except: ${first.except(second).collect().toSeq.sorted.mkString(", ")}")
