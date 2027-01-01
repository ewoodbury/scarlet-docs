import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object Migration1512Plain:
  case class Order(customer: Int, amount: Long)
  case class Spend(customer: Int, total: Long)

  def main(args: Array[String]): Unit =
    // Records map case-class fields to column kinds directly.
    val orders = Dataset.fromRecords(
      List(
        Order(1, 40L),
        Order(1, 15L),
        Order(2, 20L),
        Order(2, 80L),
        Order(3, 5L),
      ),
    )
    val grouped = Sql.run(
      "select customer, sum(amount) as total from orders group by customer order by customer",
      Map("orders" -> orders),
    )
    grouped match
      case QueryResult.Rows(_) =>
        grouped.as[Spend].foreach(s => println(s"customer ${s.customer}: total ${s.total}"))
      case QueryResult.Value(_, _) => println("unexpected scalar")
