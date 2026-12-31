import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.core.Cell

object Table:
  def main(args: Array[String]): Unit =
    val orders = Dataset.fromColumns(
      Vector(
        Column.int32("customer", Array(1, 1, 2, 2, 3)),
        Column.int64("amount", Array(40L, 15L, 20L, 80L, 5L)),
        Column.utf8("note", Array("first", "second", "first", "second", "first")),
      ),
    )

    println(s"rows: ${orders.count()}")
    orders.collect().foreach { row =>
      row.cells match
        case Vector(Cell.Int32(customer), Cell.Int64(amount), Cell.Utf8(note)) =>
          println(s"$customer $amount $note")
        case _ => ()
    }
