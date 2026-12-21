import com.ewoodbury.scarlet.api.DistCollection;
import com.ewoodbury.scarlet.core.WideInput;
import com.ewoodbury.scarlet.core.WideRow;
import com.ewoodbury.scarlet.sql.Sql;
import com.ewoodbury.scarlet.sql.SqlResult;
import java.util.List;
import java.util.Map;
import scala.collection.immutable.Vector;
import scala.jdk.javaapi.CollectionConverters;

public class Totals {
  public static void main(String[] args) {
    Vector<WideInput> columns = Vector.from(CollectionConverters.asScala(List.of(
      WideInput.ints("customer", new int[] {1, 1, 2, 2, 3}),
      WideInput.longs("amount", new long[] {40L, 15L, 20L, 80L, 5L})
    )));

    DistCollection<WideRow> orders = DistCollection.ofColumns(columns, 2);

    scala.collection.immutable.Map<String, DistCollection<WideRow>> tables =
      scala.collection.immutable.Map.from(
        CollectionConverters.asScala(Map.of("orders", orders))
      );

    SqlResult result = Sql.run(
      "select customer, sum(amount) as total from orders group by customer",
      tables
    );

    if (result instanceof SqlResult.Rows rows) {
      for (WideRow row : CollectionConverters.asJava(rows.rows().collect())) {
        System.out.println(row.cells());
      }
    } else if (result instanceof SqlResult.Value value) {
      System.out.println(value.result());
    }
  }
}
