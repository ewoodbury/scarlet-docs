import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.util.Arrays;
import java.util.Map;

public class ApiGuide1504Run {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2, 2, 3})
            .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
            .build();

    try (Engine engine = Engine.create()) {
      QueryResult grouped =
          engine.sql(
              "select customer, sum(amount) as total from orders group by customer"
                  + " order by customer",
              Map.of("orders", orders));
      for (var row : grouped.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
      QueryResult count = engine.sql("select count(*) from orders", Map.of("orders", orders));
      System.out.println("count: " + count.scalarValue());
    }
  }
}
