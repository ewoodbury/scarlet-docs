import com.ewoodbury.scarlet.api.{Dataset, ScarletEngine}

object ApiGuide1501DefaultEngine:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5)).sortBy(identity)

    // create() makes an engine over the default configuration.
    val engine = ScarletEngine.create()
    println(s"count: ${engine.count(amounts)}")
    println(s"values: ${engine.collect(amounts).toList.mkString(", ")}")

    engine.close()
    println(s"closed: ${engine.isClosed}")
