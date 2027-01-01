import java.lang.invoke.{MethodHandles, MethodType}

import com.ewoodbury.scarlet.api.{Column, Dataset, ScarletEngine}
import com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}
import com.ewoodbury.scarlet.sql.*

object ApiGuide1505Sql:
  case class Scored(country: String, score: Double)
  case class Kept(country: String, amount: Double, score: Double)

  class RiskCalculator:
    def risk(amount: Double, country: String): Double =
      amount / 100.0 + (if country == "US" then 0.05 else 0.02)
    def positive(score: Double): Boolean = score > 0.0

  def main(args: Array[String]): Unit =
    val calculator = new RiskCalculator
    val lookup = MethodHandles.lookup()
    val risk = SqlFunction.of(
      lookup
        .findVirtual(
          classOf[RiskCalculator],
          "risk",
          MethodType.methodType(classOf[Double], classOf[Double], classOf[String]),
        )
        .bindTo(calculator),
    )
    val positive = SqlFunction.of(
      lookup
        .findVirtual(
          classOf[RiskCalculator],
          "positive",
          MethodType.methodType(classOf[Boolean], classOf[Double]),
        )
        .bindTo(calculator),
    )
    val functions = SqlFunctions.builder().add("risk", risk).build()

    val payments = Dataset.fromColumns(
      Vector(
        Column.utf8("country", Array("US", "GB")),
        Column.float64("amount", Array(100.0, 200.0)),
      ),
    )

    val engine = ScarletEngine.create().withFunctions(functions)
    try
      engine
        .sql(
          "select country, risk(amount, country) as score from t order by country",
          Map("t" -> payments),
        )
        .as[Scored]
        .foreach { scored => println(s"${scored.country} ${scored.score}") }
    finally engine.close()

    val scored = payments.withFunctionColumn("score", risk, "amount", "country")
    val kept = scored.filterFunction(positive, "score")
    Sql
      .run("select country, amount, score from kept", Map("kept" -> kept))
      .as[Kept]
      .foreach { row => println(s"${row.country} ${row.amount} ${row.score}") }
