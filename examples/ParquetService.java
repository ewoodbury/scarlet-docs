import com.ewoodbury.scarlet.javaapi.Row;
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

public class ParquetService {
  public static void main(String[] args) throws Exception {
    Path dir = Files.createTempDirectory("scarlet-orders");
    Parquet.write(
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build(),
        dir.resolve("orders-1.parquet"));
    Parquet.write(
        Table.builder()
            .int32("customer", new int[] {2, 3})
            .int64("amount", new long[] {80L, 5L})
            .build(),
        dir.resolve("orders-2.parquet"));

    // One file, or every .parquet file below a folder, with no schema declared:
    // the columns come from the files.
    Table oneFile = Parquet.scan(dir.resolve("orders-1.parquet"));
    Table allFiles = Parquet.scan(dir);

    try (Engine engine = Engine.create()) {
      PreparedQuery byCustomer =
          engine.prepare("select customer, amount from orders where customer = ? order by amount");
      QueryResult rows = byCustomer.run(
          Map.of("orders", allFiles),
          List.of(2),
          com.ewoodbury.scarlet.javaapi.QueryOptions.builder().build());
      for (Row row : rows.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }

      // The same engine serves the next query, over the single-file table.
      QueryResult totals = engine.sql(
          "select customer, sum(amount) as total from orders group by customer order by customer",
          Map.of("orders", oneFile));
      for (Row row : totals.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }

    Files.delete(dir.resolve("orders-1.parquet"));
    Files.delete(dir.resolve("orders-2.parquet"));
    Files.delete(dir);
  }
}
