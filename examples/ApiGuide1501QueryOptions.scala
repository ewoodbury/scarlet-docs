import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{QueryOptions, RowLimitExceededException}
import scala.concurrent.duration.*

object ApiGuide1501QueryOptions:
  def main(args: Array[String]): Unit =
    val amounts = Dataset.ofInts(Array(40, 15, 20, 80, 5)).sortBy(identity)

    // QueryOptions bounds one action: a memory limit, a timeout, and a
    // result-row bound. The defaults are all None (no bound).
    val options = QueryOptions(
      memoryLimitBytes = Some(64L * 1024L * 1024L),
      timeout = Some(30.seconds),
      maxResultRows = Some(3L),
    )
    try
      amounts.collect(options)
    catch
      // A result-row bound fails the action instead of truncating it.
      case _: RowLimitExceededException => println("exceeded: RowLimitExceededException")
    println(s"unbounded: ${amounts.collect().toList.mkString(", ")}")
