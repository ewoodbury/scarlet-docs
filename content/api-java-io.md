# `javaapi.sql`, `javaapi.io`, `javaapi.parquet`

Java SQL, I/O, and Parquet entry points. See the [SQL guide](sql.html) and the [I/O guide](io.html) for statements and formats.

## `javaapi.sql.Sql`

```java
QueryResult run(String sql, Map<String, Table> tables)
QueryResult run(String sql, Map<String, Table> tables, List<?> params, QueryOptions options)
String explain(String sql, Map<String, Table> tables)
String explain(String sql, Map<String, Table> tables, List<?> params)
```

Parameters are plain Java values: `null`, `Integer`/`Long`/`Short`/`Byte`, `Double`/`Float`, `Boolean`, `String`, `byte[]`, `UUID`, `LocalDate`, `LocalTime`, `LocalDateTime`, `Instant`, `BigDecimal` (integer-valued, scale 0). They bind as data, never parsed as SQL.

## `javaapi.sql.Engine`

```java
Engine create()
Engine create(ExecutorService executor)
PreparedQuery prepare(String sql)
QueryResult sql(String sql, Map<String, Table> tables)
QueryResult sql(String sql, Map<String, Table> tables, QueryOptions options)
QueryResult sql(String sql, Map<String, Table> tables, List<?> params)
QueryResult sql(String sql, Map<String, Table> tables, List<?> params, QueryOptions options)
String explain(String sql, Map<String, Table> tables)
String explain(String sql, Map<String, Table> tables, List<?> params)
void close()
```

An isolated engine for SQL. A borrowed executor keeps running when the engine closes. `close` is idempotent.

## `javaapi.sql.PreparedQuery`

```java
QueryResult run(Map<String, Table> tables)
QueryResult run(Map<String, Table> tables, List<?> params, QueryOptions options)
String explain(Map<String, Table> tables)
String explain(Map<String, Table> tables, List<?> params)
```

Parse once with `Engine.prepare`; run many times with different tables and parameters.

## `javaapi.sql.QueryResult`

```java
boolean isScalar()
long scalarValue()                       // scalar aggregate; refuses a row result
Row[] rows()                             // row result; refuses a scalar
Cursor openCursor()                      // row result; refuses a scalar
Stream<Row> stream()                     // row result; refuses a scalar
<R> List<R> as(Class<R> recordClass)     // row result as records; refuses a scalar
```

## `javaapi.io.Io`

```java
Table readCsv(Path path, Columns columns)
Table readCsv(Path path, Columns columns, char delimiter)
Table readNdjson(Path path, Columns columns)
void writeCsv(Table table, Path path)
void writeCsv(Table table, Path path, char delimiter)
void writeNdjson(Table table, Path path)
```

Reads return a lazy table; the schema comes from `Columns`.

## `javaapi.io.Jdbc`

```java
TableSource source(ResultSet resultSet)
```

A lazy source over a JDBC `ResultSet`; it takes ownership of the result set. Register it with `Table.from(source)`.

## `javaapi.parquet.Parquet`

```java
Table read(Path path, Columns columns)
void write(Table table, Path path)
void write(Table table, Path path, Compression compression)
```

```java
enum Compression { Uncompressed, Snappy, Zstd }
```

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

```java
[2, 20]
[1, 40]
[2, 80]
```
