# Guide

This page takes you from an empty project to a query that is ready for a service. Read it from top to bottom. It takes about 15 minutes, and every step has Java and Scala.

The steps are parts of one program, [Guide.java](https://github.com/ewoodbury/scarlet-docs/blob/main/examples/Guide.java) or [Guide.scala](https://github.com/ewoodbury/scarlet-docs/blob/main/examples/Guide.scala). To run it all at once, copy that file.

## 1. Install {#install}

You need JDK 17 or newer. Scarlet is not on Maven Central yet, so build it once from source. This needs [sbt](https://www.scala-sbt.org/):

```sh
git clone https://github.com/ewoodbury/scarlet.git
cd scarlet
sbt publishLocal
```

That puts the jars in the local Ivy repository, `~/.ivy2/local`. Add two of them to your project. `scarlet` is the engine with SQL, and `scarlet-parquet` reads and writes Parquet. With sbt:

```scala
libraryDependencies += "com.ewoodbury" %% "scarlet" % "0.1.0-SNAPSHOT"
```

```scala
libraryDependencies += "com.ewoodbury" %% "scarlet-parquet" % "0.1.0-SNAPSHOT"
```

With Gradle:

```groovy
repositories {
    ivy {
        url = uri("${System.getProperty("user.home")}/.ivy2/local")
        patternLayout {
            artifact("[organisation]/[module]/[revision]/[type]s/[artifact].[ext]")
            ivy("[organisation]/[module]/[revision]/ivys/ivy.xml")
        }
    }
    mavenCentral()
}

dependencies {
    implementation("com.ewoodbury:scarlet_3:0.1.0-SNAPSHOT")
    implementation("com.ewoodbury:scarlet-parquet_3:0.1.0-SNAPSHOT")
}
```

The code below uses these imports. In Java:

```java source=examples/Guide.java#imports
```

In Scala:

```scala source=examples/Guide.scala#imports
```

## 2. Make two files {#files}

You probably have Parquet files already. For this guide, make two small ones from your own objects. A row can be a Java record or a Scala case class. The Java record must be `public`.

```java source=examples/Guide.java#records
```

```scala source=examples/Guide.scala#records
```

The names and types of the fields become the columns of the table. `dir` is a folder of your choice:

```java source=examples/Guide.java#write
```

```scala source=examples/Guide.scala#write
```

## 3. Query a file {#query}

Write a type for one row of the result. Its fields are matched to the columns by name:

```java source=examples/Guide.java#spend
```

```scala source=examples/Guide.scala#spend
```

Then scan the file and run a query. You choose the name that the table has in the SQL:

```java source=examples/Guide.java#query
```

```scala source=examples/Guide.scala#query
```

The Java program prints:

```text
Spend[customer=grace, orders=1, total=80.0]
Spend[customer=ada, orders=2, total=55.0]
```

Three things to know about a scan:

- It takes a file, a folder or a list of files. A folder includes the folders below it, and all files must have the same columns.
- It reads the names and types of the columns, and no rows. The rows are read when the query runs.
- A query reads only the columns it needs. It skips parts of a file that cannot match a condition.

## 4. Join two files {#join}

Give each table a name, and use both in one statement:

```java source=examples/Guide.java#join
```

```scala source=examples/Guide.scala#join
```

The Java program prints:

```text
CountryTotal[country=FI, total=5.0]
CountryTotal[country=GB, total=15.0]
CountryTotal[country=US, total=80.0]
```

Tables can come from different places. A CSV file, the result of a JDBC query and a list of your own objects can meet in one join. [Bring in your data](data.html) has the other readers, and [SQL](sql.html) lists what a statement can contain.

## 5. Call your own method {#function}

Some rules are easier to write in your own language, or already exist there. Here is one, a fee that depends on the country:

```java source=examples/Guide.java#fee
```

```scala source=examples/Guide.scala#fee
```

Register it under a name. In Java, a static method needs its class and its name. In Scala, a method of an object needs its signature too:

```java source=examples/Guide.java#function
```

```scala source=examples/Guide.scala#function
```

The next step uses it in a query. Scarlet calls the method from several threads at once, so it must be thread-safe. When an argument is null, the result is null and the method is not called. [User functions](api-functions.html) has the types you can use and the options.

## 6. Use it in a service {#engines}

`Sql.run` is fine for a script. A service should create one engine when it starts, use it for all queries and close it when it stops. The engine holds your functions and its own threads.

```java source=examples/Guide.java#engine
```

```scala source=examples/Guide.scala#engine
```

The Java program prints:

```text
Charge[id=1, fee=1.2]
Charge[id=2, fee=0.5]
```

This example has three habits worth keeping:

- **Prepare a statement once.** Later runs do not parse it again.
- **Pass values as parameters.** Each `?` takes a value from the list. A value is never read as SQL, so user input cannot change the statement.
- **Set limits.** This query may use 256 MB for its work, return 10,000 rows and take 5 seconds. It fails when it needs more, and other queries go on.

All queries of a JVM share one pool of memory, which is half of the heap. Change it with `-Dscarlet.memory.limit=60%` or `-Dscarlet.memory.limit=4g`.

## 7. When a query fails {#errors}

| Exception | Meaning | What to do |
| --- | --- | --- |
| `ScarletUserException` | The SQL, a column name or a file is wrong | Read the message, and fix the statement or the file |
| `ScarletUnsupportedException` | Scarlet does not support this | Write it in another way. The message names the part. |
| `MemoryLimitExceededException` | The query needed more memory than its limit | Raise the limit, or read less |
| `RowLimitExceededException` | The query read or returned too many rows | Raise the limit, or add a condition |
| `TimeoutException` | The query took too long | Raise the limit, or read less |

The same call fails in the same way again, so do not retry the first four. [Errors](api-errors.html) has the details.

## Where next {#next}

You have seen the whole library once. The next chapters explain each part:

- [How Scarlet works](how-it-works.html): the four ideas behind it.
- [Bring in your data](data.html): files, databases, your own objects, types and nulls.
- [Ask questions with SQL](queries.html): steps, windows, and reading results.
- [Work in code](datasets.html): your own methods, and typed data in Scala.
- [Run in a service](services.html): memory, limits, disk, errors and monitoring.
- [Make it fast](speed.html): what to do when a query is slow.

To look something up, use the [API reference](api.html).
