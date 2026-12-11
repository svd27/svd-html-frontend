package svd.ui.html

import kotlinx.serialization.KSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer
import web.storage.localStorage

/** A typed key and serializer for one value stored in the browser's local storage. */
class LocalStorageKey<T>(
    val name: String,
    internal val serializer: KSerializer<T>,
) {
    init {
        require(name.isNotBlank()) { "A local storage key name must not be blank" }
    }
}

/** Creates a local storage key using the generated kotlinx-serialization serializer for [T]. */
inline fun <reified T> localStorageKey(name: String): LocalStorageKey<T> =
    LocalStorageKey(name, serializer())

/** Reads and writes typed values as JSON in the browser's local storage. */
object LocalStorage {
    /** Returns the decoded value, or `null` when [key] has no stored value. */
    fun <T> get(key: LocalStorageKey<T>): T? =
        localStorage.getItem(key.name)?.let { Json.decodeFromString(key.serializer, it) }

    /** Encodes [value] as JSON and stores it under [key]. */
    fun <T> put(key: LocalStorageKey<T>, value: T) {
        localStorage.setItem(key.name, Json.encodeToString(key.serializer, value))
    }

    /** Removes the value stored under [key], if present. */
    fun <T> remove(key: LocalStorageKey<T>) {
        localStorage.removeItem(key.name)
    }
}