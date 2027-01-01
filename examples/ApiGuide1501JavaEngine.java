import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;
import java.util.Arrays;

public class ApiGuide1501JavaEngine {
  public static void main(String[] args) throws Exception {
    Table amounts =
        Table.builder().int32("amount", new int[] {40, 15, 20}).build();

    // create() makes an engine over the default configuration.
    ScarletEngine engine = ScarletEngine.create();
    System.out.println("count: " + engine.count(amounts));
    for (Row row : engine.collect(amounts)) {
      System.out.println(Arrays.toString(row.values()));
    }
    engine.close();
    System.out.println("closed: " + engine.isClosed());
  }
}
