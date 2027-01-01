import com.ewoodbury.scarlet.api.{Dataset, ScarletEngine}
import com.ewoodbury.scarlet.core.EngineOptions

object ApiGuide1501ThreadOptions:
  def main(args: Array[String]): Unit =
    val options = EngineOptions(threads = 2)
    println(s"options: $options")

    // create(options) makes an engine that owns two worker threads.
    val engine = ScarletEngine.create(options)
    println(s"count: ${engine.count(Dataset.ofInts(Array(40, 15, 20)))}")
    engine.close()
