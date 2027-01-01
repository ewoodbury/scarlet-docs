import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object ApiGuide1504Errors:
  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2)),
        Column.int64("amount", Array(40L, 15L, 20L)),
      ),
    )
    // A statement outside the supported set throws and names the construct.
    try
      Sql.run("select frobnicate(amount) from orders", Map("orders" -> orders))
    catch
      case e: IllegalArgumentException => println(s"refused: ${e.getMessage}")
