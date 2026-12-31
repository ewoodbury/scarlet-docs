import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlJoinsSetsSubqueries:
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
    val queries = List(
      "select c.id, o.amount from customers c join orders o on o.customer = c.id order by c.id, o.amount",
      "select c.id, o.amount from customers c left join orders o on o.customer = c.id order by c.id, o.amount",
      "select distinct customer from orders order by customer",
      "select amount from orders union select amount from orders order by amount",
      "select customer from orders where amount in (select amount from orders where amount > 30) order by customer, amount",
      "select customer from orders o where exists (select * from customers c where c.id = o.customer) order by customer, amount",
      "with big as (select customer, amount from orders where amount > 30) select customer, amount from big order by amount",
    )
    for query <- queries do
      Sql.run(query, tables) match
        case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
        case QueryResult.Value(_, _) => println("unexpected scalar")
