import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import java.util.Arrays;
import java.util.Map;

public class Totals {
  public static void main(String[] args) {
    Table orders = Table.builder()
        .int32("customer", new int[] {1, 1, 2, 2, 3})
        .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
        .build();

    QueryResult result = Sql.run(
        "select customer, sum(amount) as total from orders group by customer order by customer",
        Map.of("orders", orders)
    );

    if (result.isScalar()) {
      System.out.println(result.scalarValue());
    } else {
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
