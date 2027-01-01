import java.lang.invoke.{MethodHandles, MethodType}

import com.ewoodbury.scarlet.api.{Column, Dataset, ScarletEngine}
import com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}
import com.ewoodbury.scarlet.sql.*

object ApiGuide1505Nulls:
  case class Tagged(country: Option[String], tag: String)

  class Describer:
    def describe(country: String): String =
      if country == null then "missing" else country.toLowerCase

  def main(args: Array[String]): Unit =
    val lookup = MethodHandles.lookup()
    // acceptNulls passes a Java null to the method instead of skipping it.
    val tag = SqlFunction
      .of(
        lookup
          .findVirtual(
            classOf[Describer],
            "describe",
            MethodType.methodType(classOf[String], classOf[String]),
          )
          .bindTo(new Describer),
      )
      .acceptNulls()
    val functions = SqlFunctions.builder().add("describe", tag).build()

    val payments = Dataset.fromColumns(
      Vector(
        Column.nullableUtf8("country", Array("US", "GB", "DE"), Array(true, false, true)),
        Column.float64("amount", Array(100.0, 200.0, 300.0)),
      ),
    )

    val engine = ScarletEngine.create().withFunctions(functions)
    try
      engine
        .sql(
          "select country, describe(country) as tag from t order by amount",
          Map("t" -> payments),
        )
        .as[Tagged]
        .foreach { row => println(s"${row.country.getOrElse("Null")} ${row.tag}") }
    finally engine.close()
