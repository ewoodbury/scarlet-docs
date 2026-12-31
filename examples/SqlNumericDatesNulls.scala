import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlNumericDatesNulls:
  def main(args: Array[String]): Unit =
    val t = Dataset.fromColumns(
      Vector(
        Column.int64("x", Array(-7L)),
        Column.int64("y", Array(2L)),
        Column.date("d", Array(20818)),
        Column.timestamp("ts", Array(1798727415000000L)),
      ),
    )
    val queries = List(
      "select abs(x) from t",
      "select greatest(x, y, 0) from t",
      "select round(2.567, 2) from t",
      "select date_trunc('minute', ts) from t",
      "select extract(year from ts) from t",
      "select coalesce(null, y, 99) from t",
      "select iif(x < 0, 'neg', 'non-neg') from t",
    )
    for query <- queries do
      Sql.run(query, Map("t" -> t)) match
        case QueryResult.Rows(rows) => rows.collect().foreach(row => println(row.cells.mkString(" ")))
        case QueryResult.Value(_, _) => println("unexpected scalar")
