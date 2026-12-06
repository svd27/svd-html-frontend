# svd-indexeddb

`svd-indexeddb` is a thin Kotlin Multiplatform wrapper over browser IndexedDB.
It provides declarative schemas and migrations, suspend transaction and
object-store operations, key ranges, indexes (including compound and
`multiEntry` indexes), typed errors, and Flow-based cursor scans. It does not
map objects to entities or provide a query DSL; consumers own serialization
and domain modeling.

The browser implementation targets JS and WasmJs. The common API is
platform-neutral and also compiles for JVM, but JVM is not an IndexedDB runtime
target. The module has no dependency on `svd-html-core`. In this repository,
consumers can depend on the Gradle project with
`implementation(project(":svd-indexeddb"))`; the module's coordinates are
`svd.indexeddb:svd-indexeddb`.

## Usage

Declare the stores and indexes before opening the database. A store with a
`keyPath` derives its key from the JSON object. A store without one accepts an
explicit key with `put(key, value)`; when `autoIncrement` is enabled, IndexedDB
can generate the key for `put(value)`.

```kotlin
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import svd.indexeddb.BrowserIndexedDb
import svd.indexeddb.DatabaseSchema
import svd.indexeddb.IndexSchema
import svd.indexeddb.Key
import svd.indexeddb.KeyPath
import svd.indexeddb.KeyRange
import svd.indexeddb.Migration
import svd.indexeddb.ObjectStoreSchema

private val assetSchema = DatabaseSchema(
    name = "assets",
    version = 1,
    stores = listOf(
        ObjectStoreSchema(
            name = "assets",
            keyPath = "id",
            indexes = listOf(
                IndexSchema("byTag", KeyPath.Field("tags"), multiEntry = true),
            ),
        ),
    ),
)

suspend fun saveAssetAndFindByTag(tag: String): List<Key> {
    val database = BrowserIndexedDb.open(assetSchema)
    try {
        val asset: JsonObject = buildJsonObject {
            put("id", "asset-1")
            put("tags", JsonArray(listOf(JsonPrimitive("cat"), JsonPrimitive("cute"))))
        }
        return database.readWrite("assets") {
            store("assets").put(asset)
            store("assets").index("byTag").keys(KeyRange.Only(Key.Str(tag)))
        }
    } finally {
        database.close()
    }
}
```

`readOnly` and `readWrite` accept every store participating in the native
transaction. Store operations include `put`, `get`, `delete`, and `count`;
index scopes provide `get`, primary-key `keys`, and `entries`. `Key` supports
string, numeric, date, and compound keys. `KeyRange` supports exact, lower,
upper, and bounded ranges, and cursors can scan forward or backward.

To upgrade an existing database, increment the schema version and provide a
contiguous migration chain from its stored version. A fresh database creates
the declared stores and indexes directly; migrations run synchronously inside
the browser's version-change transaction:

```kotlin
val versionTwoSchema = assetSchema.copy(version = 2)
val migrations = listOf(
    Migration(fromVersion = 1, toVersion = 2) {
        createIndex("assets", IndexSchema("byOwner", KeyPath.Field("owner")))
    },
)
val database = BrowserIndexedDb.open(versionTwoSchema, migrations)
```

Schema changes to an existing database are explicit: migrations must create or
delete stores and indexes as needed. The wrapper does not reconcile the
declared schema on an unchanged-version open.

## Transaction and error behavior

IndexedDB transactions may auto-commit when control returns to the event loop
without a pending request. Calls to `store`, `index`, and their request
operations should therefore stay within the transaction block; avoid unrelated
suspension such as network calls or delays between database operations. Consume
cursor `Flow`s inside the transaction that created them rather than returning
them for later collection. A suspended IndexedDB request is supported; an
unrelated suspension can make later requests fail because the transaction has
already completed.

Browser DOM exceptions are translated to `IndexedDbException.Constraint`,
`QuotaExceeded`, `NotFound`, or `TransactionAborted`. If an operation or the
transaction block fails, the transaction is aborted and the failure is
propagated. Always close an opened `Database` when its owning scope is done.

## Validation and design notes

Browser regression tests run against JS and WasmJs, and `compileKotlinJvm`
checks that the common API remains platform-neutral. The test suite covers
schema creation and reopen persistence, migrations, CRUD and rollback,
multi-store transactions, key-range/index/cursor behavior, and typed errors.

Design direction, requirements, and known risks live in [`goals.md`](goals.md).
The public API is in `src/commonMain/kotlin/svd/indexeddb/`; the browser
adapter is in `src/webMain/kotlin/svd/indexeddb/`.
