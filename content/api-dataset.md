# `com.ewoodbury.scarlet.api`

The core Scala API. See [Datasets and tables](datasets.html) for concepts and examples.

Method signatures are generated from Scaladoc; use the links below instead of
hand-copied listings. The prose on this page is the hand-written part.

## `Dataset[A]`

A lazy, immutable collection. Transformations build a plan; actions run it. The constructor is private; build datasets with the companion.

[Generated Scaladoc: `Dataset`](api/scarlet-api/com/ewoodbury/scarlet/api/Dataset.html)
— [companion](api/scarlet-api/com/ewoodbury/scarlet/api/Dataset$.html)

### Transformations

`reduceByKey` requires `op` to be associative and commutative; a null key is dropped. `intersect` and `except` treat a null cell as equal. See [Transformations](transformations.html) and [Joins](joins.html).

### Joins

A null key never matches. See [Joins](joins.html#null-keys).

### Actions

`first` and `reduce` throw `NoSuchElementException` on an empty dataset. `sum` applies to `Int`, `Long`, `Double`, and `Float` datasets; an `Int` sum returns `Long`. `explain` runs nothing. See [Datasets and tables](datasets.html#actions) and [Performance](performance.html).

### `Dataset` companion

Each `of*` source is one partition and copies the caller's arrays. `fromRecords` refuses a null collection, a null element, or an unmapped field type, naming the field. See [Datasets and tables](datasets.html#build).

## `Table`

`type Table = Dataset[Row]` — a table is a dataset of rows. SQL and the readers speak this type. See [`Dataset`](api/scarlet-api/com/ewoodbury/scarlet/api/Dataset.html).

## `Column`

One named, typed column. The constructor is private; build columns with the companion. Every factory copies the caller's arrays.

[Generated Scaladoc: `Column`](api/scarlet-api/com/ewoodbury/scarlet/api/Column.html)
— [companion](api/scarlet-api/com/ewoodbury/scarlet/api/Column$.html)

The `nullable*` factories take a `present` mask of the same length; `false` is a null cell. See [Types and nulls](types.html).

## `ScarletEngine`

An isolated, closeable engine. The constructor is private and there is no public Scala factory; create one through the Java entry point `com.ewoodbury.scarlet.javaapi.ScarletEngine.create()`. Actions run under the engine's own configuration and runtime.

[Generated Scaladoc: `ScarletEngine`](api/scarlet-api/com/ewoodbury/scarlet/api/ScarletEngine.html)
— [companion](api/scarlet-api/com/ewoodbury/scarlet/api/ScarletEngine$.html)

`close` is idempotent. An action after `close` fails with `IllegalStateException`. See the [Guide](guide.html#engines).
