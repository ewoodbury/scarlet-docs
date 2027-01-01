import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.QueryOptions
import com.ewoodbury.scarlet.sql.{PreparedQuery, QueryResult, SqlParam}

object ApiGuide1504Params:
  case class Ordered(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    // Parse once, then bind different values for the placeholder.
    val prepared = PreparedQuery.prepare(
      "select customer, amount from orders where amount > ? order by amount",
    )
    for threshold <- Seq(19L, 50L) do
      val result = prepared.run(
        Map("orders" -> orders),
        Seq(SqlParam.Int(threshold)),
        QueryOptions.default,
      )
      result match
        case QueryResult.Rows(_) =>
          result.as[Ordered].foreach(o => println(s"${o.customer} ${o.amount}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")
