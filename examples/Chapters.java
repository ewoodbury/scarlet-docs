import com.ewoodbury.scarlet.core.MemoryLimitExceededException;
import com.ewoodbury.scarlet.core.RowLimitExceededException;
import com.ewoodbury.scarlet.core.ScarletUnsupportedException;
import com.ewoodbury.scarlet.core.ScarletUserException;
import com.ewoodbury.scarlet.javaapi.Batch;
import com.ewoodbury.scarlet.javaapi.Cancellation;
import com.ewoodbury.scarlet.javaapi.Columns;
import com.ewoodbury.scarlet.javaapi.Cursor;
import com.ewoodbury.scarlet.javaapi.EngineOptions;
import com.ewoodbury.scarlet.javaapi.ExecutionMetrics;
import com.ewoodbury.scarlet.javaapi.Measured;
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.io.Io;
import com.ewoodbury.scarlet.javaapi.io.Jdbc;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import com.ewoodbury.scarlet.javaapi.sql.Sql;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunction;
import com.ewoodbury.scarlet.javaapi.sql.SqlFunctions;
import com.ewoodbury.scarlet.javaapi.sql.TableFunctions;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class Chapters {
  // [records]
  public record Order(long id, String customer, LocalDate day, BigDecimal amount, String note) {}
  // [/records]

  public record Total(String customer, BigDecimal total) {}

  // [fee]
  public static double fee(double amount) {
    return Math.max(0.5, amount * 0.02);
  }
  // [/fee]

  // [jdbc]
  static List<Total> openInvoices(Connection db, Table customers) throws SQLException {
    var found = db.createStatement().executeQuery("SELECT customer, amount FROM invoices");
    Table invoices = Table.from(Jdbc.source(found));
    return Sql.run("""
        select i.customer, sum(i.amount) as total
        from invoices i
        join customers c on i.customer = c.name
        group by i.customer""",
        Map.of("invoices", invoices, "customers", customers)).as(Total.class);
  }
  // [/jdbc]

  public static void main(String[] args) throws Exception {
    Path dir = Files.createTempDirectory("scarlet-chapters");

    // [table]
    Table orders = Table.fromRecords(Order.class, List.of(
        new Order(1, "ada", LocalDate.of(2026, 11, 3), new BigDecimal("40.00"), "gift"),
        new Order(2, "ada", LocalDate.of(2026, 12, 1), new BigDecimal("15.00"), null),
        new Order(3, "grace", LocalDate.of(2026, 12, 5), new BigDecimal("80.00"), "rush")));
    // [/table]
    Map<String, Table> tables = Map.of("orders", orders);

    // [lazy]
    QueryResult big = Sql.run(
        "select id, customer from orders where amount > 20 order by id", tables);
    // Nothing has run yet.
    for (Row row : big.rows()) {
      System.out.println(Arrays.toString(row.values()));
    }
    // [/lazy]

    // [columns]
    Table readings = Table.builder()
        .int32("sensor", new int[] {1, 1, 2})
        .nullableFloat64("value", new double[] {20.5, 0, 19.0}, new boolean[] {true, false, true})
        .build();
    // [/columns]
    System.out.println(readings.columnCount());

    Path csv = dir.resolve("prices.csv");
    Files.writeString(csv, "product,price\npen,1.20\nbook,\n");
    // [csv]
    Table prices = Io.readCsv(csv, Columns.builder().utf8("product").decimal("price", 9, 2).build());
    // [/csv]
    Parquet.write(prices, dir.resolve("prices.parquet"));

    // [nulls]
    Sql.run("""
        select count(*) as orders, count(note) as with_note
        from orders
        where note is null or note <> 'rush'""", tables)
        .rows();
    // [/nulls]

    // [stream]
    try (Cursor cursor = Sql.run("select id, customer from orders", tables).openCursor()) {
      while (cursor.hasNext()) {
        Batch batch = cursor.next();
        long[] ids = batch.column("id").longValues();
        String[] customers = batch.column("customer").stringValues();
        for (int i = 0; i < batch.rowCount(); i++) {
          System.out.println(ids[i] + " " + customers[i]);
        }
      }
    }
    // [/stream]

    // [service]
    EngineOptions settings = EngineOptions.builder()
        .threads(8)
        .spillTo(dir.resolve("spill"), 50L << 30)
        .build();

    Engine engine = Engine.create(settings);
    PreparedQuery totals = engine.prepare("""
        select customer, sum(amount) as total
        from orders
        where day >= ?
        group by customer
        order by customer""");
    // [/service]

    // [limits]
    QueryOptions limits = QueryOptions.builder()
        .memoryLimitBytes(512L << 20)
        .maxResultRows(10_000)
        .timeout(Duration.ofSeconds(10))
        .build();

    List<Total> december = totals
        .run(tables, List.of(LocalDate.of(2026, 12, 1)), limits)
        .as(Total.class);
    // [/limits]
    december.forEach(System.out::println);

    // [cancel]
    Cancellation stop = Cancellation.create();
    QueryOptions stoppable = QueryOptions.builder().cancellation(stop).build();
    // Later, from another thread, for example when the client goes away:
    stop.cancel();
    // [/cancel]
    try {
      totals.run(tables, List.of(LocalDate.of(2026, 12, 1)), stoppable).rows();
    } catch (java.util.concurrent.CancellationException e) {
      System.out.println("cancelled");
    }

    // [errors]
    try {
      totals.run(tables, List.of(LocalDate.of(2026, 12, 1)), limits).rows();
    } catch (MemoryLimitExceededException | RowLimitExceededException e) {
      // The query was too big. Answer "narrow your request", and do not retry.
    } catch (IllegalArgumentException e) {
      if (e instanceof ScarletUserException || e instanceof ScarletUnsupportedException) {
        // The statement or its input is wrong. The message names the part.
      }
    }
    // [/errors]
    engine.close();

    // [function]
    SqlFunction fee = SqlFunction.of(MethodHandles.lookup(), Chapters.class, "fee");
    Table payments = Table.builder().float64("amount", new double[] {10, 100}).build();
    Table charged = TableFunctions.withColumn(payments, "fee", fee, "amount");
    // [/function]

    // [measure]
    try (ScarletEngine direct = ScarletEngine.create()) {
      Measured<Row[]> run = direct.collectMeasured(charged);
      ExecutionMetrics metrics = run.metrics();
      System.out.println(run.result().length + " rows, columnar: " + metrics.columnarPath()
          + ", spilled bytes: " + metrics.spillByteCount());
    }
    // [/measure]

    // [all]
    try (Engine all = Engine.create(settings, SqlFunctions.builder().add("fee", fee).build())) {
      for (Row row : all.sql("select amount, fee(amount) as fee from payments order by amount",
          Map.of("payments", payments)).rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
    // [/all]
  }
}
