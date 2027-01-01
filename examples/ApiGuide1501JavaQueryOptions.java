import com.ewoodbury.scarlet.core.RowLimitExceededException;
import com.ewoodbury.scarlet.javaapi.Cancellation;
import com.ewoodbury.scarlet.javaapi.QueryOptions;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.time.Duration;
import java.util.concurrent.CancellationException;

public class ApiGuide1501JavaQueryOptions {
  public static void main(String[] args) throws Exception {
    Table amounts =
        Table.builder().int32("amount", new int[] {40, 15, 20, 80, 5}).build();
    ScarletEngine engine = ScarletEngine.create();

    // QueryOptions bounds one action: a memory limit, a timeout, and a
    // result-row bound. The defaults are all unset (no bound).
    QueryOptions options =
        QueryOptions.builder()
            .memoryLimitBytes(64L * 1024L * 1024L)
            .timeout(Duration.ofSeconds(30))
            .maxResultRows(2L)
            .build();
    try {
      engine.collect(amounts, options);
    } catch (RowLimitExceededException e) {
      // A result-row bound fails the action instead of truncating it.
      System.out.println("exceeded: RowLimitExceededException");
    }
    // A count is a scalar, so maxResultRows does not bound it.
    System.out.println("count: " + engine.count(amounts));

    Cancellation token = Cancellation.create();
    token.cancel();
    try {
      engine.count(amounts, QueryOptions.builder().cancellation(token).build());
    } catch (CancellationException e) {
      System.out.println("cancelled: " + e.getClass().getSimpleName());
    }
    engine.close();
  }
}
