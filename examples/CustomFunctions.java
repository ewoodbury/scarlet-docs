import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import com.ewoodbury.scarlet.javaapi.sql.TableFunctions;
import java.lang.invoke.MethodHandles;
import java.util.Arrays;
import java.util.Map;

public class CustomFunctions {

  public static double fee(double amount) {
    return amount * 1.02;
  }

  public static boolean over(double amount) {
    return amount > 100.0;
  }

  public static void main(String[] args) {
    Table orders = Table.builder()
        .utf8("customer", new String[] {"ada", "grace", "linus"})
        .float64("amount", new double[] {120.0, 80.0, 250.0})
        .build();

    SqlFunction fee = SqlFunction.of(MethodHandles.lookup(), CustomFunctions.class, "fee");
    SqlFunction over = SqlFunction.of(MethodHandles.lookup(), CustomFunctions.class, "over");
    SqlFunctions functions = SqlFunctions.builder()
        .add("fee", fee)
        .add("over", over)
        .build();

    try (Engine engine = Engine.create(functions)) {
      QueryResult result = engine.sql(
          "select customer, fee(amount) as charged from orders order by customer",
          Map.of("orders", orders));
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }

    Table charged = TableFunctions.withColumn(orders, "charged", fee, "amount");
    Table big = TableFunctions.filter(charged, over, "amount");
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(big)) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
