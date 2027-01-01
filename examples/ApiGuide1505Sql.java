import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import com.ewoodbury.scarlet.javaapi.sql.TableFunctions;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import java.util.Map;

public class ApiGuide1505Sql {
  public static double risk(double amount, String country) {
    double base = amount / 100.0;
    if ("US".equals(country)) {
      return base + 0.05;
    }
    if ("GB".equals(country)) {
      return base + 0.02;
    }
    return base;
  }

  public static boolean positive(double value) {
    return value > 0.0;
  }

  public static void main(String[] args) throws Exception {
    SqlFunction risk = SqlFunction.of(MethodHandles.lookup(), ApiGuide1505Sql.class, "risk");
    SqlFunction positive =
        SqlFunction.of(MethodHandles.lookup(), ApiGuide1505Sql.class, "positive");
    SqlFunctions functions = SqlFunctions.builder().add("risk", risk).build();
    Table payments =
        Table.builder()
            .utf8("country", new String[] {"US", "GB"})
            .float64("amount", new double[] {100.0, 200.0})
            .build();

    try (Engine engine = Engine.create(functions)) {
      var result =
          engine.sql(
              "select country, risk(amount, country) as score"
                  + " from payments order by country",
              Map.of("payments", payments));
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }

    Table scored = TableFunctions.withColumn(payments, "score", risk, "amount", "country");
    Table kept = TableFunctions.filter(scored, positive, "score");
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(kept)) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
