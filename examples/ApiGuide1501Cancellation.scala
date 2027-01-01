import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{CancellationToken, QueryOptions}
import java.util.concurrent.CancellationException

object ApiGuide1501Cancellation:
  def main(args: Array[String]): Unit =
    val token = new CancellationToken
    token.cancel()

    // A cancelled token fails the action at its next checkpoint.
    try
      Dataset.ofInts(Array(40, 15, 20)).collect(QueryOptions(cancellation = Some(token)))
    catch
      case e: CancellationException => println(s"cancelled: ${e.getClass.getSimpleName}")
