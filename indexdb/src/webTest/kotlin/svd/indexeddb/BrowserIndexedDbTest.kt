package svd.indexeddb

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.random.Random
import web.idb.IDBDatabase
import web.idb.indexedDB
import web.events.EventHandler

class BrowserIndexedDbTest : FunSpec({
    test("creates the declared object stores and indexes when opening a new database") {
        val name = uniqueDatabaseName()
        var database: Database? = null
        var nativeDatabase: IDBDatabase? = null

        try {
            val schema = DatabaseSchema(
                name = name,
                version = 1,
                stores = listOf(
                    ObjectStoreSchema(
                        name = "assets",
                        keyPath = "id",
                        indexes = listOf(
                            IndexSchema(
                                name = "byTag",
                                keyPath = KeyPath.Field("tags"),
                                multiEntry = true,
                            ),
                        ),
                    ),
                ),
            )

            val openedDatabase = BrowserIndexedDb.open(schema)
            database = openedDatabase
            openedDatabase.schema shouldBe schema

            val value = buildJsonObject {
                put("id", "asset-1")
                put("tags", JsonArray(listOf(JsonPrimitive("cat"), JsonPrimitive("cute"))))
            }
            openedDatabase.readWrite("assets") { store("assets").put(value) } shouldBe Key.Str("asset-1")
            openedDatabase.close()
            database = null

            val reopenedDatabase = BrowserIndexedDb.open(schema)
            database = reopenedDatabase
            reopenedDatabase.readOnly("assets") { store("assets").get(Key.Str("asset-1")) } shouldBe value
            reopenedDatabase.readOnly("assets") {
                store("assets").index("byTag").keys(KeyRange.Only(Key.Str("cute")))
            } shouldBe listOf(Key.Str("asset-1"))
            reopenedDatabase.readOnly("assets") { store("assets").cursor().toList().single().value } shouldBe value

            nativeDatabase = openNativeDatabase(name)
            nativeDatabase.objectStoreNames.contains("assets") shouldBe true
            nativeDatabase.transaction("assets")
                .objectStore("assets")
                .indexNames
                .contains("byTag") shouldBe true
        } finally {
            nativeDatabase?.close()
            database?.close()
            deleteNativeDatabase(name)
        }
    }

    test("reads selected string fields without converting complete indexed records") {
        val name = uniqueDatabaseName()
        var database: Database? = null

        try {
            val openedDatabase = BrowserIndexedDb.open(
                DatabaseSchema(
                    name = name,
                    version = 1,
                    stores = listOf(
                        ObjectStoreSchema(
                            name = "assets",
                            keyPath = "id",
                            indexes = listOf(IndexSchema("byOwner", KeyPath.Field("ownerUserId"))),
                        ),
                    ),
                ),
            )
            database = openedDatabase
            val metadata = "{\"assetId\":\"asset-1\"}"
            val imageDataUrl = "x".repeat(100_000)
            openedDatabase.readWrite("assets") {
                store("assets").put(
                    buildJsonObject {
                        put("id", "asset-1")
                        put("ownerUserId", "user-a")
                        put("metadata", metadata)
                        put("imageDataUrl", imageDataUrl)
                    },
                )
            }

            openedDatabase.readOnly("assets") {
                store("assets").getStringField(Key.Str("asset-1"), "imageDataUrl") shouldBe imageDataUrl
                store("assets").getStringField(Key.Str("asset-1"), "missing") shouldBe null
                store("assets").index("byOwner")
                    .stringFieldValues("metadata", KeyRange.Only(Key.Str("user-a"))).toList() shouldBe
                    listOf(metadata)
            }
        } finally {
            database?.close()
            deleteNativeDatabase(name)
        }
    }

    test("supports CRUD, counts, multi-store transactions, and rollback") {
        val name = uniqueDatabaseName()
        var database: Database? = null

        try {
            val openedDatabase = BrowserIndexedDb.open(
                DatabaseSchema(
                    name = name,
                    version = 1,
                    stores = listOf(
                        ObjectStoreSchema(name = "profiles", keyPath = "id"),
                        ObjectStoreSchema(name = "preferences"),
                    ),
                ),
            )
            database = openedDatabase
            val profile = buildJsonObject {
                put("id", "profile-1")
                put("name", "Ada")
            }
            val preference = buildJsonObject { put("value", "dark") }

            openedDatabase.readWrite("profiles", "preferences") {
                store("profiles").put(profile) shouldBe Key.Str("profile-1")
                store("preferences").put(Key.Str("theme"), preference) shouldBe Key.Str("theme")
            }
            openedDatabase.readOnly("profiles", "preferences") {
                store("profiles").get(Key.Str("profile-1")) shouldBe profile
                store("profiles").get(Key.Str("missing")) shouldBe null
                store("profiles").count() shouldBe 1
                store("profiles").count(KeyRange.Only(Key.Str("profile-1"))) shouldBe 1
                store("profiles").count(KeyRange.LowerBound(Key.Str("profile-1"), open = true)) shouldBe 0
                store("profiles").count(KeyRange.UpperBound(Key.Str("profile-1"), open = true)) shouldBe 0
                store("preferences").get(Key.Str("theme")) shouldBe preference
            }

            shouldThrow<IndexedDbException.NotFound> {
                openedDatabase.readOnly("profiles") { store("missing") }
            }
            shouldThrow<IllegalArgumentException> {
                openedDatabase.readOnly { Unit }
            }
            shouldThrow<IndexedDbException.TransactionAborted> {
                openedDatabase.readWrite("profiles") {
                    store("profiles").put(profile)
                    error("abort this transaction")
                }
            }
            openedDatabase.readOnly("profiles") { store("profiles").count() } shouldBe 1

            openedDatabase.readWrite("profiles") { store("profiles").delete(Key.Str("profile-1")) }
            openedDatabase.readOnly("profiles") { store("profiles").count() } shouldBe 0
        } finally {
            database?.close()
            deleteNativeDatabase(name)
        }
    }

    test("streams cursor results when a flow consumer suspends") {
        val name = uniqueDatabaseName()
        var database: Database? = null

        try {
            val openedDatabase = BrowserIndexedDb.open(
                DatabaseSchema(
                    name = name,
                    version = 1,
                    stores = listOf(ObjectStoreSchema(name = "records", keyPath = "id")),
                ),
            )
            database = openedDatabase
            openedDatabase.readWrite("records") {
                listOf("record-1", "record-2").forEach { id ->
                    store("records").put(buildJsonObject { put("id", id) })
                }
            }

            val streamedKeys = openedDatabase.readOnly("records") {
                store("records").cursor()
                    .map { entry ->
                        delay(1)
                        entry
                    }
                    .toList()
                    .map { entry -> entry.primaryKey }
            }

            streamedKeys shouldBe listOf(Key.Str("record-1"), Key.Str("record-2"))
        } finally {
            database?.close()
            deleteNativeDatabase(name)
        }
    }

    test("queries indexes and streams ordered cursor results across key ranges") {
        val name = uniqueDatabaseName()
        var database: Database? = null

        try {
            val openedDatabase = BrowserIndexedDb.open(
                DatabaseSchema(
                    name = name,
                    version = 1,
                    stores = listOf(
                        ObjectStoreSchema(
                            name = "orders",
                            keyPath = "id",
                            indexes = listOf(
                                IndexSchema("byOwner", KeyPath.Field("owner")),
                                IndexSchema(
                                    "byOwnerAndTime",
                                    KeyPath.Compound(listOf("owner", "createdAt")),
                                ),
                                IndexSchema("byTag", KeyPath.Field("tags"), multiEntry = true),
                            ),
                        ),
                    ),
                ),
            )
            database = openedDatabase
            val orders = listOf(
                buildJsonObject {
                    put("id", "order-1")
                    put("owner", "alice")
                    put("createdAt", 1)
                    put("tags", JsonArray(listOf(JsonPrimitive("cat"), JsonPrimitive("cute"))))
                },
                buildJsonObject {
                    put("id", "order-2")
                    put("owner", "alice")
                    put("createdAt", 2)
                    put("tags", JsonArray(listOf(JsonPrimitive("dog"))))
                },
                buildJsonObject {
                    put("id", "order-3")
                    put("owner", "bob")
                    put("createdAt", 1)
                    put("tags", JsonArray(listOf(JsonPrimitive("cat"))))
                },
            )
            openedDatabase.readWrite("orders") {
                orders.forEach { store("orders").put(it) }
            }

            val aliceFirst = Key.Compound(listOf(Key.Str("alice"), Key.Num(1.0)))
            val aliceSecond = Key.Compound(listOf(Key.Str("alice"), Key.Num(2.0)))
            openedDatabase.readOnly("orders") {
                store("orders").index("byOwnerAndTime")
                    .keys(KeyRange.Only(aliceFirst)) shouldBe listOf(Key.Str("order-1"))
                store("orders").index("byOwnerAndTime")
                    .entries(KeyRange.Bound(aliceFirst, aliceSecond))
                    .toList()
                    .map { it.key } shouldBe listOf(aliceFirst, aliceSecond)
                store("orders").index("byOwnerAndTime")
                    .entries(KeyRange.Bound(aliceFirst, aliceSecond), Direction.PREV)
                    .toList()
                    .map { it.primaryKey } shouldBe listOf(Key.Str("order-2"), Key.Str("order-1"))
                store("orders").index("byTag")
                    .get(Key.Str("cat")) shouldBe orders.first()
                store("orders").index("byTag")
                    .keys(KeyRange.Only(Key.Str("cat"))) shouldBe listOf(Key.Str("order-1"), Key.Str("order-3"))
                store("orders").index("byTag")
                    .entries(KeyRange.Only(Key.Str("cat")), Direction.PREV)
                    .toList()
                    .map { it.primaryKey } shouldBe listOf(Key.Str("order-3"), Key.Str("order-1"))
                store("orders").index("byOwner")
                    .entries(direction = Direction.NEXT_UNIQUE)
                    .toList()
                    .map { it.key } shouldBe listOf(Key.Str("alice"), Key.Str("bob"))
                store("orders").index("byOwner")
                    .entries(direction = Direction.PREV_UNIQUE)
                    .toList()
                    .map { it.key } shouldBe listOf(Key.Str("bob"), Key.Str("alice"))
                store("orders")
                    .cursor(KeyRange.Bound(Key.Str("order-1"), Key.Str("order-3"), lowerOpen = true), Direction.PREV)
                    .toList()
                    .map { it.primaryKey } shouldBe listOf(Key.Str("order-3"), Key.Str("order-2"))
                store("orders")
                    .cursor(direction = Direction.NEXT)
                    .take(1)
                    .toList()
                    .map { it.primaryKey } shouldBe listOf(Key.Str("order-1"))
            }
        } finally {
            database?.close()
            deleteNativeDatabase(name)
        }
    }

    test("translates unique index violations to typed errors and aborts the transaction") {
        val name = uniqueDatabaseName()
        var database: Database? = null

        try {
            val openedDatabase = BrowserIndexedDb.open(
                DatabaseSchema(
                    name = name,
                    version = 1,
                    stores = listOf(
                        ObjectStoreSchema(
                            name = "users",
                            keyPath = "id",
                            indexes = listOf(IndexSchema("byEmail", KeyPath.Field("email"), unique = true)),
                        ),
                    ),
                ),
            )
            database = openedDatabase
            val firstUser = buildJsonObject {
                put("id", "user-1")
                put("email", "user@example.test")
            }
            val duplicateEmail = buildJsonObject {
                put("id", "user-2")
                put("email", "user@example.test")
            }

            shouldThrow<IndexedDbException.Constraint> {
                openedDatabase.readWrite("users") {
                    store("users").put(firstUser)
                    store("users").put(duplicateEmail)
                }
            }
            openedDatabase.readOnly("users") { store("users").count() } shouldBe 0
        } finally {
            database?.close()
            deleteNativeDatabase(name)
        }
    }

    test("applies each migration from the stored version to the requested version") {
        val name = uniqueDatabaseName()
        var initialDatabase: Database? = null
        var upgradedDatabase: Database? = null
        var nativeDatabase: IDBDatabase? = null
        val migrationOrder = mutableListOf<Int>()

        try {
            val openedDatabase = BrowserIndexedDb.open(
                DatabaseSchema(
                    name = name,
                    version = 1,
                    stores = listOf(
                        ObjectStoreSchema(
                            name = "records",
                            keyPath = "id",
                            indexes = listOf(IndexSchema("byLegacy", KeyPath.Field("legacy"))),
                        ),
                        ObjectStoreSchema(name = "obsolete", keyPath = "id"),
                    ),
                ),
            )
            initialDatabase = openedDatabase
            openedDatabase.close()
            initialDatabase = null

            val schema = DatabaseSchema(
                name = name,
                version = 3,
                stores = listOf(
                    ObjectStoreSchema(
                        name = "records",
                        keyPath = "id",
                        indexes = listOf(
                            IndexSchema("byTag", KeyPath.Field("tags"), multiEntry = true),
                            IndexSchema("byOwner", KeyPath.Field("owner")),
                        ),
                    ),
                    ObjectStoreSchema(name = "archives", keyPath = "id"),
                    ObjectStoreSchema(name = "audit", keyPath = "id"),
                ),
            )
            val upgraded = BrowserIndexedDb.open(
                schema = schema,
                migrations = listOf(
                    Migration(fromVersion = 1, toVersion = 2) {
                        migrationOrder += 1
                        deleteIndex("records", "byLegacy")
                        createIndex(
                            "records",
                            IndexSchema("byTag", KeyPath.Field("tags"), multiEntry = true),
                        )
                        createStore(ObjectStoreSchema(name = "archives", keyPath = "id"))
                        deleteStore("obsolete")
                    },
                    Migration(fromVersion = 2, toVersion = 3) {
                        migrationOrder += 2
                        createIndex("records", IndexSchema("byOwner", KeyPath.Field("owner")))
                        createStore(ObjectStoreSchema(name = "audit", keyPath = "id"))
                    },
                ),
            )
            upgradedDatabase = upgraded

            migrationOrder shouldBe listOf(1, 2)
            upgraded.schema shouldBe schema
            nativeDatabase = openNativeDatabase(name)
            nativeDatabase.objectStoreNames.contains("records") shouldBe true
            nativeDatabase.objectStoreNames.contains("archives") shouldBe true
            nativeDatabase.objectStoreNames.contains("audit") shouldBe true
            nativeDatabase.objectStoreNames.contains("obsolete") shouldBe false
            val indexes = nativeDatabase.transaction("records").objectStore("records").indexNames
            indexes.contains("byLegacy") shouldBe false
            indexes.contains("byTag") shouldBe true
            indexes.contains("byOwner") shouldBe true
        } finally {
            nativeDatabase?.close()
            initialDatabase?.close()
            upgradedDatabase?.close()
            deleteNativeDatabase(name)
        }
    }

    test("rejects an upgrade when no migration is defined for the stored version") {
        val name = uniqueDatabaseName()
        var database: Database? = null

        try {
            database = BrowserIndexedDb.open(
                DatabaseSchema(
                    name = name,
                    version = 1,
                    stores = listOf(ObjectStoreSchema(name = "records", keyPath = "id")),
                ),
            )
            database.close()
            database = null

            val failure = try {
                BrowserIndexedDb.open(
                    DatabaseSchema(
                        name = name,
                        version = 3,
                        stores = listOf(ObjectStoreSchema(name = "records", keyPath = "id")),
                    ),
                    migrations = listOf(Migration(fromVersion = 2, toVersion = 3) {}),
                )
                null
            } catch (error: IndexedDbException) {
                error
            }

            failure.shouldBeInstanceOf<IndexedDbException.TransactionAborted>()
        } finally {
            database?.close()
            deleteNativeDatabase(name)
        }
    }
})

private fun uniqueDatabaseName(): String = "svd-indexeddb-test-${Random.nextLong()}"

private suspend fun openNativeDatabase(name: String): IDBDatabase = suspendCancellableCoroutine { continuation ->
    val request = indexedDB.open(name)
    request.onsuccess = EventHandler { continuation.resume(request.result) }
    request.onerror = EventHandler {
        continuation.resumeWithException(IllegalStateException(request.error?.message ?: "Database open failed"))
    }
}

private suspend fun deleteNativeDatabase(name: String) = suspendCancellableCoroutine { continuation ->
    val request = indexedDB.deleteDatabase(name)
    request.onsuccess = EventHandler { continuation.resume(Unit) }
    request.onerror = EventHandler {
        continuation.resumeWithException(IllegalStateException(request.error?.message ?: "Database deletion failed"))
    }
}