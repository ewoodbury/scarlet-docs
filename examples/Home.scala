import java.nio.file.Path

import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.parquet.ParquetReader
import com.ewoodbury.scarlet.sql.Sql

object Home:
  // [home]
  case class Spend(customer: String, total: Double)

  def topCustomers(folder: Path): List[Spend] =
    val orders = Dataset.fromSource(ParquetReader.source(folder))
    Sql.run(
      """select customer, sum(amount) as total
         from orders
         group by customer
         order by total desc
         limit 10""",
      Map("orders" -> orders),
    ).as[Spend]
  // [/home]

  def main(args: Array[String]): Unit =
    topCustomers(Path.of(args(0))).foreach(println)
