import com.ewoodbury.scarlet.api.{Column, Dataset}
import com.ewoodbury.scarlet.sql.{QueryResult, Sql}

object SqlNumericDatesNulls:
  case class LongValue(v: Long)
  case class DecimalValue(v: scala.math.BigDecimal)
  case class InstantValue(v: java.time.Instant)
  case class IntValue(v: Int)
  case class TextValue(v: String)

  def main(args: Array[String]): Unit =
    val t = Dataset.fromColumns(
      Vector(
        Column.int64("x", Array(-7L)),
        Column.int64("y", Array(2L)),
        Column.date("d", Array(20818)),
        Column.timestamp("ts", Array(1798727415000000L)),
      ),
    )

    def longs(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[LongValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def decimals(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[DecimalValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def instants(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[InstantValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def ints(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[IntValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    def texts(sql: String): Unit =
      val result = Sql.run(sql, Map("t" -> t))
      result match
        case QueryResult.Rows(_) => result.as[TextValue].foreach(v => println(v.v))
        case QueryResult.Value(_, _) => println("unexpected scalar")

    longs("select abs(x) as v from t")
    longs("select greatest(x, y, 0) as v from t")
    decimals("select round(2.567, 2) as v from t")
    instants("select date_trunc('minute', ts) as v from t")
    ints("select extract(year from ts) as v from t")
    longs("select coalesce(null, y, 99) as v from t")
    texts("select iif(x < 0, 'neg', 'non-neg') as v from t")
