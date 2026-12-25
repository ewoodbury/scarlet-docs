import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class SqlEngine {
  public static void main(String[] args) {
    Table orders = Table.builder()
        .int32("customer", new int[] {1, 1, 2, 2, 3})
        .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
        .build();

    try (Engine engine = Engine.create()) {
      PreparedQuery query = engine.prepare(
          "select customer, amount from orders where amount > ? order by amount");
      QueryResult result = query.run(
          Map.of("orders", orders), List.of(19L), com.ewoodbury.scarlet.javaapi.QueryOptions.builder().build());
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
