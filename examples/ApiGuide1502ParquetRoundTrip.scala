import java.nio.file.Files

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{ColumnField, ColumnKind}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.Sql

object ApiGuide1502ParquetRoundTrip:
  case class Order(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val path = Files.createTempFile("orders", ".parquet")
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2)),
        Column.int64("amount", Array(40L, 15L, 20L)),
      ),
    )
    ParquetWriter.write(orders, path)

    val schema = Vector(
      ColumnField("customer", ColumnKind.Int32),
      ColumnField("amount", ColumnKind.Int64),
    )
    Sql
      .run("select customer, amount from read", Map("read" -> ParquetReader.read(path, schema)))
      .as[Order]
      .foreach { order => println(s"${order.customer} ${order.amount}") }
    Files.deleteIfExists(path)
