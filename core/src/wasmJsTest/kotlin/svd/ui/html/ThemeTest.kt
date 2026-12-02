package svd.ui.html

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import web.dom.document

class ThemeTest : FunSpec({
    test("sets light and dark themes on the document root") {
        val root = document.documentElement
        val previousTheme = root.getAttribute("data-theme")
        val previousColorScheme = root.style.getPropertyValue("color-scheme")

        try {
            Theme.mode = ThemeMode.LIGHT
            root.getAttribute("data-theme") shouldBe "light"
            root.style.getPropertyValue("color-scheme") shouldBe "light"
            Theme.mode shouldBe ThemeMode.LIGHT

            Theme.mode = ThemeMode.DARK
            root.getAttribute("data-theme") shouldBe "dark"
            root.style.getPropertyValue("color-scheme") shouldBe "dark"
            Theme.mode shouldBe ThemeMode.DARK

            Theme.mode = ThemeMode.SYSTEM
            root.getAttribute("data-theme") shouldBe null
            root.style.getPropertyValue("color-scheme") shouldBe "light dark"
            Theme.mode shouldBe ThemeMode.SYSTEM
        } finally {
            if (previousTheme == null) root.removeAttribute("data-theme")
            else root.setAttribute("data-theme", previousTheme)
            if (previousColorScheme.isEmpty()) root.style.removeProperty("color-scheme")
            else root.style.setProperty("color-scheme", previousColorScheme)
        }
    }
})