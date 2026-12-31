# `javaapi.sql`, `javaapi.io`, `javaapi.parquet`

Java SQL, I/O, and Parquet entry points. See the [SQL guide](sql.html) and the [I/O guide](io.html) for statements and formats.

Method signatures are generated from Scaladoc; use the links below instead of
hand-copied listings. The prose on this page is the hand-written part.

## `javaapi.sql.Sql`

[Generated Scaladoc: `Sql`](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/Sql$.html)

Parameters are plain Java values: `null`, `Integer`/`Long`/`Short`/`Byte`, `Double`/`Float`, `Boolean`, `String`, `byte[]`, `UUID`, `LocalDate`, `LocalTime`, `LocalDateTime`, `Instant`, `BigDecimal` (integer-valued, scale 0). They bind as data, never parsed as SQL.

## `javaapi.sql.Engine`

[Generated Scaladoc: `Engine`](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/Engine.html)
— [companion](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/Engine$.html)

An isolated engine for SQL. A borrowed executor keeps running when the engine closes. `close` is idempotent.

## `javaapi.sql.PreparedQuery`

[Generated Scaladoc: `PreparedQuery`](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/PreparedQuery.html)

Parse once with `Engine.prepare`; run many times with different tables and parameters.

## `javaapi.sql.SqlFunction`

[Generated Scaladoc: `SqlFunction`](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/SqlFunction.html)
— [companion](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/SqlFunction$.html)

One Java scalar function for SQL. `of` reads the SQL types from the method's JVM
signature (supported: `int`, `long`, `float`, `double`, `boolean`, `String`,
`LocalDate`, `Instant`, `LocalTime`, `BigDecimal`, `UUID`, `byte[]`); pass a
`MethodType` for overloaded methods. `decimalResult` is required for a
`BigDecimal` result.

## `javaapi.sql.SqlFunctions`

[Generated Scaladoc: `SqlFunctions`](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/SqlFunctions.html)
— [builder](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/SqlFunctions$$Builder.html)

An immutable set of functions for one engine, validated by `build()`: names are
case-insensitive, built-in names and duplicates are refused, and
`acceptNulls()` on an all-primitive function is refused. Create an engine with
`Engine.create(functions)` to use them in SQL.

## `javaapi.sql.TableFunctions`

[Generated Scaladoc: `TableFunctions`](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/TableFunctions$.html)

The same functions without SQL: `withColumn` appends a computed column and
`filter` keeps rows where the function returns `true`.

## `javaapi.sql.QueryResult`

[Generated Scaladoc: `QueryResult`](api/scarlet-sql/com/ewoodbury/scarlet/javaapi/sql/QueryResult.html)

## `javaapi.io.Io`

[Generated Scaladoc: `Io`](api/scarlet-io/com/ewoodbury/scarlet/javaapi/io/Io$.html)

Reads return a lazy table; the schema comes from `Columns`.

## `javaapi.io.Jdbc`

[Generated Scaladoc: `Jdbc`](api/scarlet-io/com/ewoodbury/scarlet/javaapi/io/Jdbc$.html)

A lazy source over a JDBC `ResultSet`; it takes ownership of the result set. Register it with `Table.from(source)`.

## `javaapi.parquet.Parquet`

[Generated Scaladoc: `Parquet`](api/scarlet-parquet/com/ewoodbury/scarlet/javaapi/parquet/Parquet$.html)

Compression is the `Compression` enum: `Uncompressed`, `Snappy`, `Zstd`.

## Example {#example}

```java source=examples/SqlEngine.java
import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import com.ewoodbury.scarlet.javaapi.sql.PreparedQuery;
import com.ewoodbury.scarlet.javaapi.sql.QueryResult;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

public class SqlEngine {
  public static void main(String[] args) {
    Table orders = Table.builder()
        .int32("customer", new int[] {1, 1, 2, 2, 3})
        .int64("amount", new long[] {40L, 15L, 20L, 80L, 5L})
        .build();

    try (Engine engine = Engine.create()) {
      PreparedQuery query = engine.prepare(
          "select customer, amount from orders where amount > ? order by amount");
      QueryResult result = query.run(
          Map.of("orders", orders), List.of(19L), com.ewoodbury.scarlet.javaapi.QueryOptions.builder().build());
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
  }
}
```

Output:

```text
[2, 20]
[1, 40]
[2, 80]
```
