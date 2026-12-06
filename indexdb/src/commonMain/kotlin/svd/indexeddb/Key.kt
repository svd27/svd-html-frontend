package svd.indexeddb

import kotlinx.serialization.json.JsonObject

/** A valid IndexedDB key. */
sealed interface Key {
    data class Str(val value: String) : Key
    data class Num(val value: Double) : Key
    data class Date(val epochMs: Double) : Key
    data class Compound(val parts: List<Key>) : Key
}

sealed interface KeyRange {
    data class Only(val key: Key) : KeyRange
    data class LowerBound(val key: Key, val open: Boolean = false) : KeyRange
    data class UpperBound(val key: Key, val open: Boolean = false) : KeyRange
    data class Bound(
        val lower: Key,
        val upper: Key,
        val lowerOpen: Boolean = false,
        val upperOpen: Boolean = false,
    ) : KeyRange
}

enum class Direction { NEXT, NEXT_UNIQUE, PREV, PREV_UNIQUE }

data class CursorEntry(
    val key: Key,
    val primaryKey: Key,
    val value: JsonObject,
)
