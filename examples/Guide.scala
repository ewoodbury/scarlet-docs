// [imports]
import java.lang.invoke.{MethodHandles, MethodType}
import java.nio.file.Files
import java.time.LocalDate

import scala.concurrent.duration.*

import com.ewoodbury.scarlet.api.{Dataset, ScarletEngine}
import com.ewoodbury.scarlet.core.QueryOptions
import com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.*
// [/imports]

object Guide:
  // [records]
  case class Order(id: Long, customer: String, day: LocalDate, amount: Double)

  case class Customer(name: String, country: String)
  // [/records]

  // [spend]
  case class Spend(customer: String, orders: Long, total: Double)
  // [/spend]

  case class CountryTotal(country: String, total: Double)

  case class Charge(id: Long, fee: Double)

  // [fee]
  object Fees:
    def fee(amount: Double, country: String): Double =
      val rate = if country == "GB" then 0.03 else 0.01
      math.max(0.5, amount * rate)
  // [/fee]

  def main(args: Array[String]): Unit =
    val dir = Files.createTempDirectory("scarlet-guide")

    // [write]
    val someOrders = Dataset.fromRecords(
      Seq(
        Order(1, "ada", LocalDate.of(2026, 11, 3), 40.0),
        Order(2, "ada", LocalDate.of(2026, 12, 1), 15.0),
        Order(3, "grace", LocalDate.of(2026, 12, 5), 80.0),
        Order(4, "linus", LocalDate.of(2026, 12, 9), 5.0),
      ),
    )
    val someCustomers = Dataset.fromRecords(
      Seq(Customer("ada", "GB"), Customer("grace", "US"), Customer("linus", "FI")),
    )

    ParquetWriter.write(someOrders, dir.resolve("orders.parquet"))
    ParquetWriter.write(someCustomers, dir.resolve("customers.parquet"))
    // [/write]

    // [query]
    val orders = Dataset.fromSource(ParquetReader.source(dir.resolve("orders.parquet")))

    val top = Sql.run(
      """select customer, count(*) as orders, sum(amount) as total
         from orders
         group by customer
         order by total desc
         limit 2""",
      Map("orders" -> orders),
    ).as[Spend]

    top.foreach(println)
    // [/query]

    // [join]
    val customers =
      Dataset.fromSource(ParquetReader.source(dir.resolve("customers.parquet")))
    val tables = Map("orders" -> orders, "customers" -> customers)

    val byCountry = Sql.run(
      """select c.country, sum(o.amount) as total
         from orders o
         join customers c on o.customer = c.name
         where o.day >= date '2026-12-01'
         group by c.country
         order by c.country""",
      tables,
    ).as[CountryTotal]

    byCountry.foreach(println)
    // [/join]

    // [function]
    val signature =
      MethodType.methodType(classOf[Double], classOf[Double], classOf[String])
    val fee = MethodHandles.lookup()
      .findVirtual(Fees.getClass, "fee", signature)
      .bindTo(Fees)
    val functions = SqlFunctions.builder().add("fee", SqlFunction.of(fee)).build()
    // [/function]

    // [engine]
    val engine = ScarletEngine.create().withFunctions(functions)
    try
      val charges = engine.prepare(
        """select o.id, fee(o.amount, c.country) as fee
           from orders o
           join customers c on o.customer = c.name
           where o.customer = ?
           order by o.id""",
      )
      val limits = QueryOptions(
        memoryLimitBytes = Some(256L * 1024 * 1024),
        maxResultRows = Some(10_000L),
        timeout = Some(5.seconds),
      )

      val ada = charges.run(tables, Seq(SqlParam.Text("ada")), limits).as[Charge]

      ada.foreach(println)
    finally engine.close()
    // [/engine]

    Files.delete(dir.resolve("orders.parquet"))
    Files.delete(dir.resolve("customers.parquet"))
    Files.delete(dir)
