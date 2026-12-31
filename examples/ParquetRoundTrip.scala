import java.nio.file.Files

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{Cell, ColumnField, ColumnKind}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}

object ParquetRoundTrip:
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
    ParquetReader.read(path, schema).collect().foreach { row =>
      row.cells match
        case Vector(Cell.Int32(customer), Cell.Int64(amount)) => println(s"$customer $amount")
        case _ => ()
    }
    Files.deleteIfExists(path)
