import java.nio.file.Files

import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{Cell, ColumnField, ColumnKind, Row}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object ApiGuide1506Nested:
  case class Point(id: Long, x: Option[Int], y: Option[String], first: Option[Long])

  def main(args: Array[String]): Unit =
    val point = ColumnKind.Struct(
      Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
    )
    val fields = Vector(
      ColumnField("id", ColumnKind.Int64),
      ColumnField("p", point),
      ColumnField("l", ColumnKind.List(ColumnKind.Int64)),
    )
    def pt(x: Int, y: String): Cell =
      Cell.Struct(
        Row(
          Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
          Vector(Cell.Int32(x), Cell.Utf8(y)),
        ),
      )
    val rows = Vector(
      Row(fields, Vector(Cell.Int64(1L), pt(10, "a"), Cell.List(Vector(Cell.Int64(5L), Cell.Int64(7L))))),
      Row(fields, Vector(Cell.Int64(2L), pt(20, "b"), Cell.List(Vector.empty))),
      Row(fields, Vector(Cell.Int64(3L), Cell.Null, Cell.List(Vector(Cell.Int64(9L))))),
    )
    val path = Files.createTempFile("nested", ".parquet")
    try
      ParquetWriter.write(Dataset.from(rows), path)
      val tables = Map("t" -> Dataset.fromSource(ParquetReader.source(path)))
      val result = Sql.run("select id, p.x, p.y, l[1] as first from t order by id", tables)
      result match
        case QueryResult.Rows(_) => result.as[Point].foreach(p => println(s"${p.id} ${p.x.getOrElse("Null")} ${p.y.getOrElse("Null")} ${p.first.getOrElse("Null")}"))
        case QueryResult.Value(_, _) => println("unexpected scalar")
    finally Files.deleteIfExists(path)
