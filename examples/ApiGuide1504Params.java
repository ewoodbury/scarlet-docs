import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class ApiGuide1504Params {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2, 2, 3})
            .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
            .build();

    try (Engine engine = Engine.create()) {
      // Parse once, then bind different values for the placeholder.
      PreparedQuery query =
          engine.prepare(
              "select customer, amount from orders where amount > ? order by amount");
      for (long threshold : new long[] {19L, 50L}) {
        QueryResult result =
            query.run(
                Map.of("orders", orders),
                List.of(threshold),
                QueryOptions.builder().build());
        for (var row : result.rows()) {
          System.out.println(Arrays.toString(row.values()));
        }
      }
    }
  }
}
