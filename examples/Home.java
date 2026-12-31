import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public class Home {
  // [home]
  public record Spend(String customer, double total) {}

  static List<Spend> topCustomers(Path folder) {
    Table orders = Parquet.scan(folder);
    return Sql.run("""
        select customer, sum(amount) as total
        from orders
        group by customer
        order by total desc
        limit 10""", Map.of("orders", orders)).as(Spend.class);
  }
  // [/home]

  public static void main(String[] args) {
    topCustomers(Path.of(args[0])).forEach(System.out::println);
  }
}
