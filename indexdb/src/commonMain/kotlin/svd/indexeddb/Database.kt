package svd.indexeddb

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/** Entry point for opening IndexedDB databases; bound to the browser API per platform. */
interface IndexedDb {
    /**
     * Opens the database, creating or upgrading it to [DatabaseSchema.version].
     * Pending [migrations] run in version order inside the upgrade transaction.
     */
    suspend fun open(schema: DatabaseSchema, migrations: List<Migration> = emptyList()): Database
}

interface Database : AutoCloseable {
    val schema: DatabaseSchema

    suspend fun <T> readOnly(vararg stores: String, block: suspend TransactionScope.() -> T): T
    suspend fun <T> readWrite(vararg stores: String, block: suspend TransactionScope.() -> T): T
}

/**
 * Scope of a running transaction. Each store call issues its IndexedDB request
 * synchronously before suspending on its result; suspending on unrelated work
 * (network, delay) inside the block lets the transaction auto-commit and fails
 * all further calls on it.
 */
interface TransactionScope {
    fun store(name: String): StoreScope
}

interface StoreScope {
    /** Stores [value] under the key derived from the store's keyPath; returns that key. */
    suspend fun put(value: JsonObject): Key

    /** Stores [value] under an explicit out-of-line key. */
    suspend fun put(key: Key, value: JsonObject): Key
    suspend fun get(key: Key): JsonObject?
    /** Reads one string field without serializing the rest of the stored record. */
    suspend fun getStringField(key: Key, field: String): String?
    suspend fun delete(key: Key)
    suspend fun count(range: KeyRange? = null): Int

    fun index(name: String): IndexScope

    /**
     * Lazily emits cursor entries. Browser implementations buffer rows while a collector suspends so the
     * transaction stays active; constrain large scans with [range] when consumers may be slow.
     */
    fun cursor(range: KeyRange? = null, direction: Direction = Direction.NEXT): Flow<CursorEntry>
}

interface IndexScope {
    /** First record matching [key], or null. */
    suspend fun get(key: Key): JsonObject?

    /** Primary keys only — cheap; the primitive for cross-index intersection. */
    suspend fun keys(range: KeyRange? = null): List<Key>

    /**
     * Emits matching entries, buffering rows while a collector suspends so the browser transaction stays active.
     */
    fun entries(range: KeyRange? = null, direction: Direction = Direction.NEXT): Flow<CursorEntry>

    /** Emits one string field per matching row without serializing each full record. */
    fun stringFieldValues(field: String, range: KeyRange? = null, direction: Direction = Direction.NEXT): Flow<String?>
}

/** One schema upgrade step, applied when the stored version is [fromVersion]. */
data class Migration(
    val fromVersion: Int,
    val toVersion: Int,
    val upgrade: UpgradeScope.() -> Unit,
)

interface UpgradeScope {
    fun createStore(schema: ObjectStoreSchema)
    fun deleteStore(name: String)
    fun createIndex(store: String, schema: IndexSchema)
    fun deleteIndex(store: String, index: String)
}
