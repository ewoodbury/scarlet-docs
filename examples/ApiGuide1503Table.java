import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class ApiGuide1503Table {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build();

    try (ScarletEngine engine = ScarletEngine.create()) {
      System.out.println("count: " + engine.count(orders));
      for (Row row : engine.collect(orders)) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
