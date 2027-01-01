import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class Migration1512Plain {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2, 2, 3})
            .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
            .build();

    // One engine, reused for every action; close it when done.
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(orders)) {
        System.out.println(Arrays.toString(row.values()));
      }
      System.out.println("rows: " + engine.count(orders));
    }
  }
}
