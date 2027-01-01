import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.sql.Sql

object ApiGuide1502FromRecords:
  case class Order(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    // fromRecords takes a sequence of case-class values; the columns are
    // the fields, in declaration order. The result is a table of Rows.
    val orders = Dataset.fromRecords(
      Seq(Order(1, 40L), Order(1, 15L), Order(2, 20L)),
    )
    Sql
      .run("select customer, amount from orders", Map("orders" -> orders))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount}") }
