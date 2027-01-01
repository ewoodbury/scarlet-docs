import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ApiGuide1501BorrowedExecutor {
  public static void main(String[] args) throws Exception {
    Table amounts =
        Table.builder().int32("amount", new int[] {40, 15, 20}).build();

    ExecutorService pool = Executors.newFixedThreadPool(2);
    ScarletEngine engine = ScarletEngine.create(pool);
    System.out.println("count: " + engine.count(amounts));
    engine.close();
    // Closing the engine does not stop the borrowed pool.
    System.out.println("pool running: " + !pool.isShutdown());
    pool.shutdown();
  }
}
