import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.Sql

object Table:
  case class Order(customer: Int, amount: Long, note: String)

  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
        Column.utf8("note", Array("first", "second", "first", "second", "first")),
      ),
    )

    println(s"rows: ${orders.count()}")
    Sql
      .run("select customer, amount, note from orders", Map("orders" -> orders))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount} ${order.note}") }
