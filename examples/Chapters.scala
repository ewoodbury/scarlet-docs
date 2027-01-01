import com.ewoodbury.scarlet.api.{Column, Dataset, ScarletEngine}
import com.ewoodbury.scarlet.core.*
import com.ewoodbury.scarlet.io.{CsvReader, Jdbc}
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.*
import java.lang.invoke.{MethodHandles, MethodType}
import java.nio.file.{Files, Path}
import java.sql.Connection
import java.time.LocalDate
import scala.concurrent.duration.*

object Chapters:
  // [records]
  case class Order(
      id: Long,
      customer: String,
      day: LocalDate,
      amount: BigDecimal,
      note: Option[String],
  )
  // [/records]

  case class Total(customer: String, total: BigDecimal)

  // [fee]
  object Fees:
    def fee(amount: Double): Double = math.max(0.5, amount * 0.02)
  // [/fee]

  // [names]
  def byCountry(orders: Dataset[Row], customers: Dataset[Row]): QueryResult =
    Sql.run(
      """select c.country, count(*) as orders, sum(o.amount) as total
         from orders o
         join customers c on o.customer = c.name
         group by c.country
         order by total desc""",
      Map("orders" -> orders, "customers" -> customers),
    )
  // [/names]

  // [write]
  def writeLarge(orders: Dataset[Row], path: Path): Unit =
    Sql.run("select * from orders where amount > 20", Map("orders" -> orders)) match
      case QueryResult.Rows(rows) => ParquetWriter.write(rows, path)
      case QueryResult.Value(_, _) => ()
  // [/write]

  // [jdbc]
  def openInvoices(db: Connection, customers: Dataset[Row]): List[Total] =
    val found = db.createStatement().executeQuery("SELECT customer, amount FROM invoices")
    val invoices = Dataset.fromSource(Jdbc.source(found))
    Sql
      .run(
        """select i.customer, sum(i.amount) as total
          |from invoices i
          |join customers c on i.customer = c.name
          |group by i.customer""".stripMargin,
        Map("invoices" -> invoices, "customers" -> customers),
      )
      .as[Total]
  // [/jdbc]

  def main(args: Array[String]): Unit =
    val dir = Files.createTempDirectory("scarlet-chapters")

    // [table]
    val orders = Dataset.fromRecords(
      Seq(
        Order(1, "ada", LocalDate.of(2026, 11, 3), BigDecimal("40.00"), Some("gift")),
        Order(2, "ada", LocalDate.of(2026, 12, 1), BigDecimal("15.00"), None),
        Order(3, "grace", LocalDate.of(2026, 12, 5), BigDecimal("80.00"), Some("rush")),
      ),
    )
    // [/table]
    val tables = Map("orders" -> orders)

    // [lazy]
    case class Big(id: Long, customer: String)
    val big = Sql.run(
      "select id, customer from orders where amount > 20 order by id",
      tables,
    )
    // Nothing has run yet.
    big.as[Big].foreach(println)
    // [/lazy]

    // [columns]
    val readings = Dataset.fromColumns(
      Vector(
        Column.int32("sensor", Array(1, 1, 2)),
        Column.nullableFloat64("value", Array(20.5, 0, 19.0), Array(true, false, true)),
      ),
    )
    // [/columns]
    println(readings.count())

    val csv = dir.resolve("prices.csv")
    val _ = Files.writeString(csv, "product,price\npen,1.20\nbook,\n")
    // [csv]
    val prices = CsvReader.read(
      csv,
      Vector(
        ColumnField("product", ColumnKind.Utf8),
        ColumnField("price", ColumnKind.Decimal(9, 2)),
      ),
    )
    // [/csv]
    ParquetWriter.write(prices, dir.resolve("prices.parquet"))

    // [stream]
    Sql.run("select id, customer from orders", tables) match
      case QueryResult.Rows(rows) =>
        val cursor = rows.openColumns()
        try
          for batch <- cursor do
            val ids = batch.longs(0)
            val customers = batch.strings(1)
            for i <- 0 until batch.rowCount do println(s"${ids(i)} ${customers(i)}")
        finally cursor.close()
      case QueryResult.Value(value, _) => println(value)
    // [/stream]

    // [service]
    val spill = SpillOptions(maxBytes = 50L << 30, directory = dir.resolve("spill"))
    val engine = ScarletEngine.create(EngineOptions(threads = 8, spill = Some(spill)))

    val totals = engine.prepare(
      """select customer, sum(amount) as total
        |from orders
        |where day >= ?
        |group by customer
        |order by customer""".stripMargin,
    )
    // [/service]

    // [limits]
    val limits = QueryOptions(
      memoryLimitBytes = Some(512L << 20),
      maxResultRows = Some(10_000L),
      timeout = Some(10.seconds),
    )

    val from = SqlParam.Date(LocalDate.of(2026, 12, 1).toEpochDay.toInt)
    val december = totals.run(tables, Seq(from), limits).as[Total]
    // [/limits]
    december.foreach(println)

    // [cancel]
    val stop = new CancellationToken
    val stoppable = QueryOptions(cancellation = Some(stop))
    // Later, from another thread, for example when the client goes away:
    stop.cancel()
    // [/cancel]
    try println(totals.run(tables, Seq(from), stoppable).as[Total])
    catch case _: java.util.concurrent.CancellationException => println("cancelled")

    // [errors]
    try println(totals.run(tables, Seq(from), limits).as[Total].size)
    catch
      case e: ScarletResourceException => println(s"too big, do not retry: ${e.getMessage}")
      case e: ScarletUserException => println(s"fix the statement or the input: ${e.getMessage}")
      case e: ScarletUnsupportedException => println(s"write it another way: ${e.getMessage}")
    // [/errors]

    // [function]
    val signature = MethodType.methodType(classOf[Double], classOf[Double])
    val fee = SqlFunction.of(
      MethodHandles.lookup().findVirtual(Fees.getClass, "fee", signature).bindTo(Fees),
    )
    val payments = Dataset.fromColumns(Vector(Column.float64("amount", Array(10, 100))))
    val charged = payments.withFunctionColumn("fee", fee, "amount")
    // [/function]
    println(charged.collect().map(_.cells))
    writeLarge(orders, dir.resolve("large.parquet"))
    println(ParquetReader.schema(dir.resolve("large.parquet")).map(_.name))

    // [dataset]
    val words = Dataset.from(Seq("to be or not to be", "to do"))
    val counts = words
      .flatMap(_.split(" "))
      .map(word => word -> 1L)
      .reduceByKey(_ + _)
      .sortBy((word, count) => (-count, word))
    counts.take(3).foreach(println)
    // [/dataset]

    // [join]
    val names = Dataset.from(Seq(1 -> "ada", 2 -> "grace"))
    val cities = Dataset.from(Seq(1 -> "London"))
    names.leftOuterJoin(cities).sortBy(_._1).collect().foreach(println)
    // [/join]

    // [measure]
    val run = engine.countMeasured(counts)
    println(s"${run.result} words, spilled bytes: ${run.metrics.spillByteCount}")
    // [/measure]

    // [explain]
    println(engine.explain("select id from orders where amount > 20", tables))
    // [/explain]
    engine.close()
