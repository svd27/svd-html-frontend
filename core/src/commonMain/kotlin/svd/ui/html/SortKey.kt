package svd.ui.html

import kotlinx.serialization.Serializable

@Serializable
data class SortKey(val name: String) {
    init {
        require(name.isNotBlank()) { "A sort key name must not be blank" }
    }
}

@Serializable
enum class SortDirection {
    ASCENDING,
    DESCENDING,
}