package svd.ui.html

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import web.dom.document

@Serializable
enum class ThemeMode(val value: String, val dataTheme: String?) {
    SYSTEM("system", null),
    LIGHT("light", "light"),
    DARK("dark", "dark");

    companion object {
        fun fromValue(value: String): ThemeMode = entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

object Theme {
    private val defaultPersistenceKey = localStorageKey<ThemeMode>("svd-html-theme")
    private var persistenceKey: LocalStorageKey<ThemeMode>? = null

    var mode: ThemeMode
        get() = when (document.documentElement.getAttribute("data-theme")) {
            "light" -> ThemeMode.LIGHT
            "dark" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
        set(value) {
            val root = document.documentElement
            value.dataTheme?.let { root.setAttribute("data-theme", it) }
                ?: root.removeAttribute("data-theme")
            root.style.setProperty(
                "color-scheme",
                when (value) {
                    ThemeMode.SYSTEM -> "light dark"
                    ThemeMode.LIGHT -> "light"
                    ThemeMode.DARK -> "dark"
                },
            )
            persistenceKey?.let { key ->
                if (value == ThemeMode.SYSTEM) LocalStorage.remove(key)
                else LocalStorage.put(key, value)
            }
        }

    /** Restores the saved theme and persists later selections using [key]. */
    fun enablePersistence(key: LocalStorageKey<ThemeMode> = defaultPersistenceKey) {
        val savedMode = try {
            LocalStorage.get(key)
        } catch (_: SerializationException) {
            LocalStorage.remove(key)
            null
        }
        persistenceKey = key
        mode = savedMode ?: ThemeMode.SYSTEM
    }

    /** Stops persisting theme changes without removing the last saved selection. */
    fun disablePersistence() {
        persistenceKey = null
    }
}