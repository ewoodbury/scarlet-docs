// [imports]
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import java.lang.invoke.MethodHandles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
// [/imports]

public class Guide {
  // [records]
  public record Order(long id, String customer, LocalDate day, double amount) {}

  public record Customer(String name, String country) {}
  // [/records]

  // [spend]
  public record Spend(String customer, long orders, double total) {}
  // [/spend]

  public record CountryTotal(String country, double total) {}

  public record Charge(long id, double fee) {}

  // [fee]
  public static double fee(double amount, String country) {
    double rate = country.equals("GB") ? 0.03 : 0.01;
    return Math.max(0.5, amount * rate);
  }
  // [/fee]

  public static void main(String[] args) throws Exception {
    Path dir = Files.createTempDirectory("scarlet-guide");

    // [write]
    Table someOrders = Table.fromRecords(Order.class, List.of(
        new Order(1, "ada", LocalDate.of(2026, 11, 3), 40.0),
        new Order(2, "ada", LocalDate.of(2026, 12, 1), 15.0),
        new Order(3, "grace", LocalDate.of(2026, 12, 5), 80.0),
        new Order(4, "linus", LocalDate.of(2026, 12, 9), 5.0)));
    Table someCustomers = Table.fromRecords(Customer.class, List.of(
        new Customer("ada", "GB"),
        new Customer("grace", "US"),
        new Customer("linus", "FI")));

    Parquet.write(someOrders, dir.resolve("orders.parquet"));
    Parquet.write(someCustomers, dir.resolve("customers.parquet"));
    // [/write]

    // [query]
    Table orders = Parquet.scan(dir.resolve("orders.parquet"));

    List<Spend> top = Sql.run("""
        select customer, count(*) as orders, sum(amount) as total
        from orders
        group by customer
        order by total desc
        limit 2""", Map.of("orders", orders)).as(Spend.class);

    top.forEach(System.out::println);
    // [/query]

    // [join]
    Table customers = Parquet.scan(dir.resolve("customers.parquet"));

    List<CountryTotal> byCountry = Sql.run("""
        select c.country, sum(o.amount) as total
        from orders o
        join customers c on o.customer = c.name
        where o.day >= date '2026-12-01'
        group by c.country
        order by c.country""",
        Map.of("orders", orders, "customers", customers)).as(CountryTotal.class);

    byCountry.forEach(System.out::println);
    // [/join]

    // [function]
    SqlFunctions functions = SqlFunctions.builder()
        .add("fee", SqlFunction.of(MethodHandles.lookup(), Guide.class, "fee"))
        .build();
    // [/function]

    // [engine]
    try (Engine engine = Engine.create(functions)) {
      PreparedQuery charges = engine.prepare("""
          select o.id, fee(o.amount, c.country) as fee
          from orders o
          join customers c on o.customer = c.name
          where o.customer = ?
          order by o.id""");

      QueryOptions limits = QueryOptions.builder()
          .memoryLimitBytes(256L * 1024 * 1024)
          .maxResultRows(10_000)
          .timeout(Duration.ofSeconds(5))
          .build();

      List<Charge> ada = charges.run(
          Map.of("orders", orders, "customers", customers),
          List.of("ada"),
          limits).as(Charge.class);

      ada.forEach(System.out::println);
    }
    // [/engine]

    Files.delete(dir.resolve("orders.parquet"));
    Files.delete(dir.resolve("customers.parquet"));
    Files.delete(dir);
  }
}
