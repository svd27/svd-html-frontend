@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.indexeddb

import js.array.ReadonlyArray
import js.date.Date
import js.numbers.JsNumbers.toKotlinInt
import js.reflect.unsafeCast
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import web.events.EventHandler
import web.idb.IDBCursorDirection
import web.idb.IDBCursorWithValue
import web.idb.IDBDatabase
import web.idb.IDBIndex
import web.idb.IDBIndexParameters
import web.idb.IDBKeyRange
import web.idb.IDBObjectStore
import web.idb.IDBObjectStoreParameters
import web.idb.IDBRequest
import web.idb.IDBTransaction
import web.idb.IDBTransactionMode
import web.idb.IDBValidKey
import web.idb.IDBVersionChangeEvent
import web.idb.indexedDB
import web.idb.next
import web.idb.nextunique
import web.idb.prev
import web.idb.prevunique
import web.idb.readonly
import web.idb.readwrite
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object BrowserIndexedDb : IndexedDb {
    override suspend fun open(schema: DatabaseSchema, migrations: List<Migration>): Database {
        validate(schema, migrations)

        val request = try {
            indexedDB.open(schema.name, schema.version.toDouble())
        } catch (error: Throwable) {
            throw error.toIndexedDbException()
        }
        var upgradeFailure: Throwable? = null

        return suspendCancellableCoroutine { continuation ->
            request.onupgradeneeded = EventHandler { event: IDBVersionChangeEvent ->
                try {
                    val database = request.result
                    val transaction = requireNotNull(request.transaction)
                    val upgradeScope = BrowserUpgradeScope(database, transaction)
                    if (event.oldVersion.toInt() == 0) {
                        schema.stores.forEach(upgradeScope::createStore)
                    } else {
                        applyMigrations(event.oldVersion.toInt(), schema.version, migrations, upgradeScope)
                    }
                } catch (error: Throwable) {
                    upgradeFailure = error
                    try {
                        request.transaction?.abort()
                    } catch (_: Throwable) {
                    }
                }
            }
            request.onsuccess = EventHandler {
                if (continuation.isActive) continuation.resume(BrowserDatabase(schema, request.result))
                else request.result.close()
            }
            request.onerror = EventHandler {
                if (continuation.isActive) {
                    continuation.resumeWithException(
                        upgradeFailure?.toIndexedDbException() ?: request.error.toIndexedDbException(),
                    )
                }
            }
        }
    }
}

private class BrowserDatabase(
    override val schema: DatabaseSchema,
    private val database: IDBDatabase,
) : Database {
    override suspend fun <T> readOnly(
        vararg stores: String,
        block: suspend TransactionScope.() -> T,
    ): T = transact(IDBTransactionMode.readonly, stores, block)

    override suspend fun <T> readWrite(
        vararg stores: String,
        block: suspend TransactionScope.() -> T,
    ): T = transact(IDBTransactionMode.readwrite, stores, block)

    override fun close() {
        database.close()
    }

    private suspend fun <T> transact(
        mode: IDBTransactionMode,
        stores: Array<out String>,
        block: suspend TransactionScope.() -> T,
    ): T {
        require(stores.isNotEmpty()) { "A transaction must include at least one object store" }
        val missingStore = stores.firstOrNull { !database.objectStoreNames.contains(it) }
        if (missingStore != null) throw IndexedDbException.NotFound("Object store '$missingStore' does not exist")

        val transaction = try {
            database.transaction(stores.toNativeArray(), mode)
        } catch (error: Throwable) {
            throw error.toIndexedDbException()
        }
        val completion = CompletableDeferred<Unit>()
        transaction.oncomplete = EventHandler { completion.complete(Unit) }
        transaction.onabort = EventHandler {
            completion.completeExceptionally(transaction.error.toIndexedDbException())
        }

        try {
            val result = block(BrowserTransactionScope(transaction))
            completion.await()
            return result
        } catch (error: Throwable) {
            try {
                transaction.abort()
            } catch (_: Throwable) {
            }
            throw error.toIndexedDbException()
        }
    }
}

private class BrowserTransactionScope(
    private val transaction: IDBTransaction,
) : TransactionScope {
    override fun store(name: String): StoreScope {
        if (!transaction.objectStoreNames.contains(name)) {
            throw IndexedDbException.NotFound("Object store '$name' is not part of this transaction")
        }
        return BrowserStoreScope(transaction.objectStore(name))
    }
}

private class BrowserStoreScope(
    private val store: IDBObjectStore,
) : StoreScope {
    override suspend fun put(value: JsonObject): Key = store.put(value.toNativeValue()).await().toKey()

    override suspend fun put(key: Key, value: JsonObject): Key =
        store.put(value.toNativeValue(), key.toNativeKey()).await().toKey()

    override suspend fun get(key: Key): JsonObject? = store.get(key.toNativeKey()).await().toJsonObject()

    override suspend fun getStringField(key: Key, field: String): String? =
        store.get(key.toNativeKey()).await().stringField(field)

    override suspend fun delete(key: Key) {
        store.delete(key.toNativeKey()).await()
    }

    override suspend fun count(range: KeyRange?): Int =
        (range?.let { store.count(requireNotNull(it.toNativeRange())) } ?: store.count()).await().toKotlinInt()

    override fun index(name: String): IndexScope {
        if (!store.indexNames.contains(name)) throw IndexedDbException.NotFound("Index '$name' does not exist")
        return BrowserIndexScope(store.index(name))
    }

    override fun cursor(range: KeyRange?, direction: Direction): Flow<CursorEntry> =
        cursorEntries(store.openCursor(range.toNativeRange(), direction.toNativeDirection()))
}

private class BrowserIndexScope(
    private val index: IDBIndex,
) : IndexScope {
    override suspend fun get(key: Key): JsonObject? = index.get(key.toNativeKey()).await().toJsonObject()

    override suspend fun keys(range: KeyRange?): List<Key> {
        val request = index.openKeyCursor(range.toNativeRange(), IDBCursorDirection.next)
        val keys = mutableListOf<Key>()
        while (true) {
            val cursor = request.await() ?: break
            keys += cursor.primaryKey.toKey()
            cursor.`continue`()
        }
        return keys
    }

    override fun entries(range: KeyRange?, direction: Direction): Flow<CursorEntry> =
        cursorEntries(index.openCursor(range.toNativeRange(), direction.toNativeDirection()))

    override fun stringFieldValues(field: String, range: KeyRange?, direction: Direction): Flow<String?> =
        cursorStringFieldValues(index.openCursor(range.toNativeRange(), direction.toNativeDirection()), field)
}

private class BrowserUpgradeScope(
    private val database: IDBDatabase,
    private val transaction: IDBTransaction,
) : UpgradeScope {
    override fun createStore(schema: ObjectStoreSchema) {
        val store = database.createObjectStore(
            schema.name,
            schema.toNativeParameters(),
        )
        schema.indexes.forEach { store.createIndex(it) }
    }

    override fun deleteStore(name: String) {
        database.deleteObjectStore(name)
    }

    override fun createIndex(store: String, schema: IndexSchema) {
        transaction.objectStore(store).createIndex(schema)
    }

    override fun deleteIndex(store: String, index: String) {
        transaction.objectStore(store).deleteIndex(index)
    }
}

private fun validate(schema: DatabaseSchema, migrations: List<Migration>) {
    require(schema.name.isNotBlank()) { "Database name must not be blank" }
    require(schema.version > 0) { "Database version must be positive" }
    require(schema.stores.map(ObjectStoreSchema::name).distinct().size == schema.stores.size) {
        "Object store names must be unique"
    }
    schema.stores.forEach { store ->
        require(store.name.isNotBlank()) { "Object store name must not be blank" }
        require(!(store.autoIncrement && store.keyPath == "")) {
            "An auto-increment store cannot use an empty key path"
        }
        require(store.indexes.map(IndexSchema::name).distinct().size == store.indexes.size) {
            "Index names must be unique within object store '${store.name}'"
        }
        store.indexes.forEach { it.validate() }
    }
    require(migrations.map(Migration::fromVersion).distinct().size == migrations.size) {
        "Only one migration may start at each version"
    }
    migrations.forEach { migration ->
        require(migration.fromVersion >= 1 && migration.toVersion > migration.fromVersion) {
            "Migration versions must be positive and increase"
        }
        require(migration.toVersion <= schema.version) {
            "Migration ${migration.fromVersion}->${migration.toVersion} exceeds schema version ${schema.version}"
        }
    }
}

private fun IndexSchema.validate() {
    require(name.isNotBlank()) { "Index name must not be blank" }
    if (keyPath is KeyPath.Compound) {
        require(keyPath.paths.isNotEmpty()) { "A compound index must include at least one key path" }
        require(!multiEntry) { "A multiEntry index cannot use a compound key path" }
    }
}

private fun applyMigrations(
    oldVersion: Int,
    currentVersion: Int,
    migrations: List<Migration>,
    scope: UpgradeScope,
) {
    val migrationsByVersion = migrations.associateBy(Migration::fromVersion)
    var version = oldVersion
    while (version < currentVersion) {
        val migration = migrationsByVersion[version]
            ?: throw IllegalStateException("No migration is defined from database version $version")
        migration.upgrade(scope)
        version = migration.toVersion
    }
}

private fun IDBObjectStore.createIndex(schema: IndexSchema) {
    val parameters = schema.toNativeParameters()
    when (val keyPath = schema.keyPath) {
        is KeyPath.Field -> createIndex(schema.name, keyPath.path, parameters)
        is KeyPath.Compound -> createIndex(schema.name, keyPath.paths.toNativeStringArray(), parameters)
    }
}

private fun Array<out String>.toNativeArray(): ReadonlyArray<JsString> =
    BrowserArray.of(*map(::nativeString).toTypedArray()).unsafeCast<ReadonlyArray<JsString>>()

private fun List<String>.toNativeStringArray(): ReadonlyArray<JsString> =
    BrowserArray.of(*map(::nativeString).toTypedArray()).unsafeCast<ReadonlyArray<JsString>>()

private fun nativeString(value: String): JsAny =
    requireNotNull(JSON.parse(Json.encodeToString(JsonPrimitive(value))))

private fun JsonElement.toNativeValue(): JsAny = requireNotNull(JSON.parse(Json.encodeToString(this)))

private fun ObjectStoreSchema.toNativeParameters(): IDBObjectStoreParameters {
    val options = buildMap {
        put("autoIncrement", JsonPrimitive(autoIncrement))
        keyPath?.let { put("keyPath", JsonPrimitive(it)) }
    }
    return JsonObject(options).toNativeValue().unsafeCast<IDBObjectStoreParameters>()
}

private fun IndexSchema.toNativeParameters(): IDBIndexParameters =
    JsonObject(
        mapOf(
            "unique" to JsonPrimitive(unique),
            "multiEntry" to JsonPrimitive(multiEntry),
        ),
    ).toNativeValue().unsafeCast<IDBIndexParameters>()

private fun Key.toNativeKey(): IDBValidKey = toNativeJsValue().unsafeCast<IDBValidKey>()

private fun Key.toNativeJsValue(): JsAny = when (this) {
    is Key.Str -> nativeString(value)
    is Key.Num -> requireNotNull(JSON.parse(value.toString()))
    is Key.Date -> Date(epochMs).unsafeCast<JsAny>()
    is Key.Compound -> BrowserArray.of(*parts.map(Key::toNativeJsValue).toTypedArray())
}

private fun KeyRange?.toNativeRange(): IDBKeyRange? = when (this) {
    null -> null
    is KeyRange.Only -> IDBKeyRange.only(key.toNativeJsValue())
    is KeyRange.LowerBound -> IDBKeyRange.lowerBound(key.toNativeJsValue(), open)
    is KeyRange.UpperBound -> IDBKeyRange.upperBound(key.toNativeJsValue(), open)
    is KeyRange.Bound -> IDBKeyRange.bound(
        lower.toNativeJsValue(),
        upper.toNativeJsValue(),
        lowerOpen,
        upperOpen,
    )
}

private fun Direction.toNativeDirection(): IDBCursorDirection = when (this) {
    Direction.NEXT -> IDBCursorDirection.next
    Direction.NEXT_UNIQUE -> IDBCursorDirection.nextunique
    Direction.PREV -> IDBCursorDirection.prev
    Direction.PREV_UNIQUE -> IDBCursorDirection.prevunique
}

private fun cursorEntries(request: IDBRequest<IDBCursorWithValue?>): Flow<CursorEntry> = callbackFlow<CursorEntry> {
    request.onsuccess = EventHandler {
        try {
            val cursor = request.result
            if (cursor == null) {
                close()
            } else {
                val entry = CursorEntry(
                    cursor.key.toKey(),
                    cursor.primaryKey.toKey(),
                    requireNotNull(cursor.value.toJsonObject()),
                )
                cursor.`continue`()
                val sendResult = trySend(entry)
                if (sendResult.isFailure) close(sendResult.exceptionOrNull())
            }
        } catch (error: Throwable) {
            close(error.toIndexedDbException())
        }
    }
    request.onerror = EventHandler {
        close(request.error.toIndexedDbException())
    }
    awaitClose {
        request.onsuccess = null
        request.onerror = null
    }
}.buffer(Channel.UNLIMITED)

private fun cursorStringFieldValues(request: IDBRequest<IDBCursorWithValue?>, field: String): Flow<String?> =
    callbackFlow<String?> {
        request.onsuccess = EventHandler {
            try {
                val cursor = request.result
                if (cursor == null) {
                    close()
                } else {
                    val value = cursor.value.stringField(field)
                    cursor.`continue`()
                    val sendResult = trySend(value)
                    if (sendResult.isFailure) close(sendResult.exceptionOrNull())
                }
            } catch (error: Throwable) {
                close(error.toIndexedDbException())
            }
        }
        request.onerror = EventHandler {
            close(request.error.toIndexedDbException())
        }
        awaitClose {
            request.onsuccess = null
            request.onerror = null
        }
    }.buffer(Channel.UNLIMITED)

private suspend fun <T : JsAny?> IDBRequest<T>.await(): T = suspendCancellableCoroutine { continuation ->
    onsuccess = EventHandler {
        if (continuation.isActive) continuation.resume(result)
    }
    onerror = EventHandler {
        if (continuation.isActive) continuation.resumeWithException(error.toIndexedDbException())
    }
}

private fun JsAny?.toJsonObject(): JsonObject? {
    if (this == null) return null
    val json = JSON.stringify(this) ?: throw IndexedDbException.TransactionAborted("IndexedDB returned an unserializable value")
    return Json.parseToJsonElement(json) as? JsonObject
        ?: throw IndexedDbException.TransactionAborted("IndexedDB returned a non-object JSON value")
}

private fun JsAny?.stringField(field: String): String? {
    val fieldValue = this?.let { getStringFieldValue(it, field) } ?: return null
    return fieldValue.toString()
}

private fun IDBValidKey.toKey(): Key {
    val value = unsafeCast<JsAny>()
    val json = JSON.stringify(value) ?: throw IllegalStateException("IndexedDB returned an unserializable key")
    val parsed = Json.parseToJsonElement(json)
    if (parsed is JsonArray) {
        val parts = value.unsafeCast<ReadonlyArray<JsAny?>>()
        return Key.Compound((0 until arrayLength(parts)).map { index ->
            requireNotNull(parts[index]).unsafeCast<IDBValidKey>().toKey()
        })
    }
    if (parsed is JsonPrimitive && parsed.isString) {
        val epochMs = try {
            value.unsafeCast<Date>().getTime()
        } catch (_: Throwable) {
            Double.NaN
        }
        return if (epochMs.isNaN()) Key.Str(parsed.content) else Key.Date(epochMs)
    }
    return Key.Num((parsed as JsonPrimitive).doubleOrNull ?: error("IndexedDB returned an invalid numeric key"))
}

private fun Throwable.toIndexedDbException(): Throwable = when (this) {
    is IndexedDbException -> this
    is CancellationException -> this
    else -> IndexedDbException.TransactionAborted(message ?: "IndexedDB operation failed", this)
}

private fun web.errors.DOMException?.toIndexedDbException(): IndexedDbException = when (this?.name?.toString()) {
    "ConstraintError" -> IndexedDbException.Constraint(this.message)
    "QuotaExceededError" -> IndexedDbException.QuotaExceeded(this.message)
    "NotFoundError" -> IndexedDbException.NotFound(this.message)
    else -> IndexedDbException.TransactionAborted(this?.message ?: "IndexedDB operation failed")
}

@JsName("JSON")
private external object JSON {
    fun parse(text: String): JsAny?
    fun stringify(value: JsAny?): String?
}

@JsName("Array")
private external object BrowserArray {
    fun of(vararg values: JsAny?): JsAny
}

@JsFun("(array) => array.length")
private external fun arrayLength(array: JsAny): Int

@JsFun("(value, field) => value != null && typeof value[field] === 'string' ? value[field] : null")
private external fun getStringFieldValue(value: JsAny, field: String): JsAny?