import java.nio.file.{Files, Path}

import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.{Cell, ColumnField, ColumnKind}
import com.ewoodbury.scarlet.io.{CsvReader, CsvWriter}

object CsvRoundTrip:
  def main(args: Array[String]): Unit =
    val path = Files.createTempFile("orders", ".csv")
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2)),
        Column.int64("amount", Array(40L, 15L, 20L)),
      ),
    )
    CsvWriter.write(orders, path)
    println(Files.readString(path).trim.replace("\n", "\\n"))

    val schema = Vector(
      ColumnField("customer", ColumnKind.Int32),
      ColumnField("amount", ColumnKind.Int64),
    )
    CsvReader.read(path, schema).collect().foreach { row =>
      row.cells match
        case Vector(Cell.Int32(customer), Cell.Int64(amount)) => println(s"$customer $amount")
        case _ => ()
    }
    Files.deleteIfExists(path)
