package svd.indexeddb

/** Declarative schema of an IndexedDB database: name, version, and object stores. */
data class DatabaseSchema(
    val name: String,
    val version: Int,
    val stores: List<ObjectStoreSchema>,
)

data class ObjectStoreSchema(
    val name: String,
    /** Property path used as the primary key; null means out-of-line keys supplied on put. */
    val keyPath: String? = null,
    val autoIncrement: Boolean = false,
    val indexes: List<IndexSchema> = emptyList(),
)

data class IndexSchema(
    val name: String,
    val keyPath: KeyPath,
    val unique: Boolean = false,
    /** Indexes each element of an array value separately; the basis for tag search. */
    val multiEntry: Boolean = false,
)

sealed interface KeyPath {
    data class Field(val path: String) : KeyPath

    /** Compound index over several properties, matched left to right. */
    data class Compound(val paths: List<String>) : KeyPath
}
