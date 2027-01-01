import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class ApiGuide1506Scalars {
  public static void main(String[] args) throws Exception {
    Table sample =
        Table.builder()
            .int32("id", new int[] {1, 2})
            .int64("total", new long[] {40L, 15L})
            .decimal("price", 4, 1, new long[] {15L, 20L})
            .date("day", new int[] {19737, 19738})
            .nullableInt64("note", new long[] {7L, 0L}, new boolean[] {true, false})
            .build();

    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(sample)) {
        System.out.println(
            Arrays.toString(row.values())
                + " price=" + row.decimal(2)
                + " day=" + row.localDate(3)
                + " noteNull=" + row.isNull(4));
      }
    }
  }
}
