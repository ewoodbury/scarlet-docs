import com.ewoodbury.scarlet.javaapi.Batch;
import com.ewoodbury.scarlet.javaapi.ColumnView;
import com.ewoodbury.scarlet.javaapi.Cursor;
import com.ewoodbury.scarlet.javaapi.ScarletEngine;
import com.ewoodbury.scarlet.javaapi.Table;

public class ApiGuide1503Cursor {
  public static void main(String[] args) throws Exception {
    Table orders =
        Table.builder()
            .int32("customer", new int[] {1, 1, 2})
            .int64("amount", new long[] {40L, 15L, 20L})
            .build();

    try (ScarletEngine engine = ScarletEngine.create();
        Cursor cursor = engine.openCursor(orders)) {
      while (cursor.hasNext()) {
        Batch batch = cursor.next();
        ColumnView customer = batch.column("customer");
        ColumnView amount = batch.column("amount");
        for (int i = 0; i < batch.rowCount(); i++) {
          System.out.println(customer.intValues()[i] + " " + amount.longValues()[i]);
        }
      }
    }
  }
}
