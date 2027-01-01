import java.nio.file.Files

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{ColumnField, ColumnKind, QueryOptions}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.{PreparedQuery, QueryResult, SqlParam}

object Migration1512Parquet:
  case class Ordered(customer: Int, amount: Long)

  def main(args: Array[String]): Unit =
    val path = Files.createTempFile("orders", ".parquet")
    try
      val orders = Dataset.fromColumns(
        Vector(
          Column.int32("customer", Array(1, 1, 2, 2, 3)),
          Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
        ),
      )
      ParquetWriter.write(orders, path)

      val schema = Vector(
        ColumnField("customer", ColumnKind.Int32),
        ColumnField("amount", ColumnKind.Int64),
      )
      val read = ParquetReader.read(path, schema)
      // Parse once, then bind the threshold as data.
      val prepared = PreparedQuery.prepare(
        "select customer, amount from orders where amount > ? order by amount",
      )
      for threshold <- Seq(19L, 50L) do
        val result = prepared.run(
          Map("orders" -> read),
          Seq(SqlParam.Int(threshold)),
          QueryOptions.default,
        )
        result match
          case QueryResult.Rows(_) =>
            result.as[Ordered].foreach(o => println(s"${o.customer} ${o.amount}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")
    finally Files.deleteIfExists(path)
