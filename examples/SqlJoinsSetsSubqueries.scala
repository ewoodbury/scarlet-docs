import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlJoinsSetsSubqueries:
  case class Joined(id: Int, amount: Option[Long])
  case class Customer(customer: Int)
  case class Amount(amount: Long)
  case class CustomerAmount(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val customers = Dataset.fromColumns(
      Vector(
        Column.int32("id", Array(1, 2, 3, 4)),
        Column.utf8("name", Array("ada", "grace", "linus", "nobody")),
      ),
    )
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
      ),
    )
    val tables = Map("customers" -> customers, "orders" -> orders)

    def joined(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[Joined].foreach(j => println(s"${j.id} ${j.amount.getOrElse("Null")}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def customersOnly(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[Customer].foreach(c => println(c.customer))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def amounts(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[Amount].foreach(a => println(a.amount))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def customerAmounts(sql: String): Unit =
      val result = Sql.run(sql, tables)
      result match
        case QueryResult.Rows(_) => result.as[CustomerAmount].foreach(c => println(s"${c.customer} ${c.amount}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    joined("select c.id, o.amount from customers c join orders o on o.customer = c.id order by c.id, o.amount")
    joined("select c.id, o.amount from customers c left join orders o on o.customer = c.id order by c.id, o.amount")
    customersOnly("select distinct customer from orders order by customer")
    amounts("select amount from orders union select amount from orders order by amount")
    customersOnly("select customer from orders where amount in (select amount from orders where amount > 30) order by customer, amount")
    customersOnly("select customer from orders o where exists (select * from customers c where c.id = o.customer) order by customer, amount")
    customerAmounts("with big as (select customer, amount from orders where amount > 30) select customer, amount from big order by amount")
