# User functions

Call your own Java and Scala methods on columns, from SQL or directly on a table.

## Import {#import}

- Java: `com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions, TableFunctions, Engine}`
- Scala: `com.ewoodbury.scarlet.javaapi.sql.{SqlFunction, SqlFunctions}` and `com.ewoodbury.scarlet.sql.*`

## Signatures: Java {#java}

`SqlFunction` is one method. Its options return a new value:

```java
public static SqlFunction of(MethodHandles.Lookup lookup, Class<?> owner, String method);
public static SqlFunction of(MethodHandles.Lookup lookup, Class<?> owner, String method, MethodType methodType);
public static SqlFunction of(MethodHandle handle);
public SqlFunction acceptNulls();
public SqlFunction notDeterministic();
public SqlFunction decimalResult(int precision, int scale);
```

`SqlFunctions.builder()` collects them for an engine, and `Engine.create(functions)` uses them:

```java
public Builder add(String name, SqlFunction function);
public SqlFunctions build();
public String[] names();
```

`TableFunctions` works without SQL:

```java
public static Table withColumn(Table table, String name, SqlFunction function, String... columns);
public static Table filter(Table table, SqlFunction function, String... columns);
```

## Signatures: Scala {#scala}

On an engine, and on a table:

```scala
def withFunctions(functions: SqlFunctions): ScarletEngine
def withFunctionColumn(name: String, function: SqlFunction, columns: String*): Dataset[Row]
def filterFunction(function: SqlFunction, columns: String*): Dataset[Row]
```

## Rules {#rules}

**Which method**

| You have | Use |
| --- | --- |
| A static Java method with one signature | `of(lookup, owner, "name")` |
| A static Java method with several | `of(lookup, owner, "name", methodType)` |
| A method of an object, or a method of a Scala object | `of(handle)`, with `lookup.findVirtual(class, "name", methodType).bindTo(object)` |

`lookup` is `MethodHandles.lookup()` in a class that can see the method.

**Types**

- Parameters and results: `int`, `long`, `float`, `double`, `boolean`, `String`, `LocalDate`, `Instant`, `LocalTime`, `BigDecimal`, `UUID`, `byte[]`.
- A method has 0 to 8 parameters.
- An `int` column can go to a `long` or `double` parameter. Every other kind must match. Use `CAST` in the statement if it does not.
- A `BigDecimal` result needs `decimalResult(precision, scale)`.

**Names**

- Upper and lower case are the same. A name cannot be that of a built-in function, and cannot repeat.
- Functions belong to one engine. `Sql.run` cannot see them.

**Nulls**

- If an argument is null, the result is null, and the method is not called.
- With `acceptNulls()`, the method gets `null` for parameters that are objects. A null for a primitive parameter still gives null.

**Calls**

- Several threads call the method at once. It must be thread-safe.
- Scarlet can call it fewer times than there are rows, in any order. Mark it with `notDeterministic()` if its result can change.
- `filter` and `filterFunction` need a `boolean` result.

## Errors {#errors}

| Cause | Exception | Raised by |
| --- | --- | --- |
| A method that is not found or has an unsupported type, a name that is taken, a missing `decimalResult` | `IllegalArgumentException` | `build()` |
| A column kind that does not fit a parameter | `IllegalArgumentException` | `sql`, `withColumn` |
| Your method throws an exception | `ScarletUserFailure`. `getCause()` is your exception. | Reading the rows |
| Your method throws an `Error` | The same `Error` | Reading the rows |

## Not supported {#not-supported}

- Your own aggregates, window functions and functions that return tables.
- A call inside `COALESCE` or `NULLIF`.
- Structs, lists and maps as arguments or results.

## Example {#example}

```java source=examples/ApiGuide1505Sql.java
```

```scala source=examples/ApiGuide1505Sql.scala
```
