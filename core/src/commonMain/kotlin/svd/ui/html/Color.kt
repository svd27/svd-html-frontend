package svd.ui.html

import kotlinx.serialization.Serializable

@Serializable
data class Color(val cssValue: String) {
    override fun toString(): String = cssValue
}