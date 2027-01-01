import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object ApiGuide1504Run:
  case class Spend(customer: Int, total: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    val tables = Map("orders" -> orders)

    val grouped = Sql.run(
      "select customer, sum(amount) as total from orders group by customer order by customer",
      tables,
    )
    grouped match
      case QueryResult.Rows(_) => grouped.as[Spend].foreach(spend => println(s"${spend.customer} ${spend.total}"))
      case QueryResult.Value(total, _) => println(total)

    Sql.run("select count(*) from orders", tables) match
      case QueryResult.Value(total, _) => println(s"count: $total")
      case QueryResult.Rows(_) => println("unexpected rows")
