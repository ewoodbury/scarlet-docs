import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import java.lang.invoke.MethodHandles;
import java.util.Map;

public class ApiGuide1505Error {
  public static double risk(double amount) {
    throw new IllegalStateException("boom");
  }

  public static void main(String[] args) throws Exception {
    SqlFunction risk = SqlFunction.of(MethodHandles.lookup(), ApiGuide1505Error.class, "risk");
    SqlFunctions functions = SqlFunctions.builder().add("risk", risk).build();
    Table payments =
        Table.builder().float64("amount", new double[] {100.0}).build();

    try (Engine engine = Engine.create(functions)) {
      // Iterate the result: SQL runs when the rows are read.
      engine.sql("select risk(amount) from payments", Map.of("payments", payments)).rows();
    } catch (IllegalArgumentException e) {
      System.out.println("wrapped: " + e.getClass().getSimpleName());
      System.out.println("cause: " + e.getCause().getClass().getSimpleName());
    }
  }
}
