import com.ewoodbury.scarlet.javaapi.Columns;
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

public class ApiGuide1502ParquetRoundTrip {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build();

    Path path = Files.createTempFile("orders", ".parquet");
    Parquet.write(orders, path);

    // Parquet.columns reads the schema from the file itself.
    Columns schema = Parquet.columns(path);
    try (ScarletEngine engine = ScarletEngine.create()) {
      for (Row row : engine.collect(Parquet.read(path, schema))) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
    Files.deleteIfExists(path);
  }
}
