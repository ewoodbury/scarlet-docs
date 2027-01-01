import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class Migration1512Parquet {
  public static void main(String[] args) throws Exception {
    Path path = Files.createTempFile("orders", ".parquet");
    try {
      Table orders =
          Table.builder()
              .int32("customer", new int[] {1, 1, 2, 2, 3})
              .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
              .build();
      Parquet.write(orders, path);

      Table read = Parquet.read(path, Parquet.columns(path));
      try (Engine engine = Engine.create()) {
        // Parse once, then bind the threshold as data.
        PreparedQuery query =
            engine.prepare(
                "select customer, amount from orders where amount > ? order by amount");
        for (long threshold : new long[] {19L, 50L}) {
          QueryResult result =
              query.run(
                  Map.of("orders", read),
                  List.of(threshold),
                  QueryOptions.builder().build());
          for (var row : result.rows()) {
            System.out.println(Arrays.toString(row.values()));
          }
        }
      }
    } finally {
      Files.deleteIfExists(path);
    }
  }
}
