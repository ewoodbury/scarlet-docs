import java.nio.file.Files

import com.ewoodbury.scarlet.api.Dataset
import com.ewoodbury.scarlet.core.{Cell, ColumnField, ColumnKind, Row}
import com.ewoodbury.scarlet.parquet.{ParquetReader, ParquetWriter}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlNested:
  case class Point(id: Long, x: Option[Int], y: Option[String])
  case class Indexed(id: Long, first: Option[Long], second: Option[Long], last: Option[Long], zero: Option[Long], past: Option[Long])
  case class Keyed(id: Long, k: Option[Long], missing: Option[Long])
  case class Sized(id: Long, n: Option[Long], c: Option[Long])
  case class MapSized(id: Long, n: Option[Long])
  case class Has(id: Long, has: Option[Boolean])
  case class Unnested(id: Long, v: Option[Long])
  case class Shadowed(id: Long, x: Option[Int])

  def plain[T](value: Option[T]): String = value match
    case Some(v) => String.valueOf(v)
    case None => "Null"

  def main(args: Array[String]): Unit =
    val point = ColumnKind.Struct(
      Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
    )
    val fields = Vector(
      ColumnField("id", ColumnKind.Int64),
      ColumnField("p", point),
      ColumnField("l", ColumnKind.List(ColumnKind.Int64)),
      ColumnField("m", ColumnKind.Map(ColumnKind.Utf8, ColumnKind.Int64)),
    )
    def row(id: Long, p: Cell, l: Cell, m: Cell): Row = Row(fields, Vector(Cell.Int64(id), p, l, m))
    def pt(x: Int, y: String): Cell =
      Cell.Struct(
        Row(
          Vector(ColumnField("x", ColumnKind.Int32), ColumnField("y", ColumnKind.Utf8)),
          Vector(Cell.Int32(x), Cell.Utf8(y)),
        ),
      )
    val path = Files.createTempFile("nested", ".parquet")
    try
      ParquetWriter.write(
        Dataset.from(
          Vector(
            row(
              1L,
              pt(10, "a"),
              Cell.List(Vector(Cell.Int64(5L), Cell.Int64(7L), Cell.Null)),
              Cell.Map(Vector(Cell.Utf8("k") -> Cell.Int64(42L))),
            ),
            row(2L, pt(20, "b"), Cell.List(Vector.empty), Cell.Map(Vector.empty)),
            row(3L, Cell.Null, Cell.Null, Cell.Null),
            row(
              4L,
              pt(40, "d"),
              Cell.List(Vector(Cell.Int64(9L))),
              Cell.Map(Vector(Cell.Utf8("k") -> Cell.Null)),
            ),
          ),
        ),
        path,
      )
      val tables = Map("t" -> Dataset.fromSource(ParquetReader.source(path)))

      def points(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Point].foreach(p => println(s"${p.id} ${plain(p.x)} ${plain(p.y)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def indexed(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) =>
            result.as[Indexed].foreach(r =>
              println(s"${r.id} ${plain(r.first)} ${plain(r.second)} ${plain(r.last)} ${plain(r.zero)} ${plain(r.past)}"),
            )
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def keyed(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Keyed].foreach(k => println(s"${k.id} ${plain(k.k)} ${plain(k.missing)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def sized(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Sized].foreach(s => println(s"${s.id} ${plain(s.n)} ${plain(s.c)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def mapSized(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[MapSized].foreach(s => println(s"${s.id} ${plain(s.n)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def has(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Has].foreach(h => println(s"${h.id} ${plain(h.has)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def unnested(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Unnested].foreach(u => println(s"${u.id} ${plain(u.v)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      def shadowed(sql: String): Unit =
        val result = Sql.run(sql, tables)
        result match
          case QueryResult.Rows(_) => result.as[Shadowed].foreach(s => println(s"${s.id} ${plain(s.x)}"))
          case QueryResult.Value(_, _) => println("unexpected scalar")

      points("select id, p.x, p.y from t order by id")
      indexed("select id, l[1] as first, l[2] as second, l[-1] as last, l[0] as zero, l[99] as past from t order by id")
      keyed("select id, m['k'] as k, m['missing'] as missing from t order by id")
      sized("select id, len(l) as n, cardinality(l) as c from t order by id")
      mapSized("select id, cardinality(m) as n from t order by id")
      has("select id, list_contains(l, 7) as has from t order by id")
      unnested("select id, unnest(l) as v from t order by id")
      shadowed("select id, a.p.x from t a order by id")
    finally Files.deleteIfExists(path)
