import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.Sql

object ApiGuide1506Scalars:
  case class Sample(id: Int, total: Long, score: Double, ok: Boolean, name: String, price: BigDecimal, day: java.time.LocalDate, note: Option[Long])

  def main(args: Array[String]): Unit =
    // Decimal is stored as a scaled Long (price 1.5 is 15 at scale 1);
    // Date is days since 1970-01-01. The nullable* factories take a
    // present mask: false means the cell is Null.
    val sample = Dataset.fromColumns(
      Vector(
        Column.int32("id", Array(1, 2)),
        Column.int64("total", Array(40L, 15L)),
        Column.float64("score", Array(1.5, 2.5)),
        Column.bool("ok", Array(true, false)),
        Column.utf8("name", Array("ada", "grace")),
        Column.decimal("price", 4, 1, Array(15L, 20L)),
        Column.date("day", Array(19737, 19738)),
        Column.nullableInt64("note", Array(7L, 0L), Array(true, false)),
      ),
    )
    Sql
      .run("select * from t order by id", Map("t" -> sample))
      .as[Sample]
      .foreach { s => println(s"${s.id} ${s.total} ${s.score} ${s.ok} ${s.name} ${s.price} ${s.day} ${s.note.getOrElse("Null")}") }
