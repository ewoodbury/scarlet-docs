import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlWindows:
  case class Ranked(customer: Int, amount: Long, n: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )

    val result = Sql.run(
      "select customer, amount, row_number() over (partition by customer order by amount) as n from orders",
      Map("orders" -> orders),
    )
    result match
      case QueryResult.Rows(_) => result.as[Ranked].foreach(rank => println(s"${rank.customer} ${rank.amount} ${rank.n}"))
      case QueryResult.Value(_, _) => println("unexpected scalar")
