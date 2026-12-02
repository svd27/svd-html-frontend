package svd.ui.html

import web.dom.document

enum class ThemeMode(val value: String, val dataTheme: String?) {
    SYSTEM("system", null),
    LIGHT("light", "light"),
    DARK("dark", "dark");

    companion object {
        fun fromValue(value: String): ThemeMode = entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

object Theme {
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
        }
}