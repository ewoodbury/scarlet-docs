import com.ewoodbury.scarlet.api.Dataset

object ApiGuide1503FilterMap:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5))

    // filter keeps the elements that pass, map transforms each one.
    val doubled = amounts.filter(_ >= 10).map(_ * 2).sortBy(identity)
    doubled.collect().foreach(amount => println(amount))
