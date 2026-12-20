package svd.ui.html.lucide

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import svd.ui.html.containers.Div

class LucideIconTest : FunSpec({
    test("creates SVG elements from structured icon nodes") {
        val icon = createElement(
            iconNode = listOf(
                IconNodeElement("path", mapOf("d" to "M4 12h16")),
                IconNodeElement("circle", mapOf("cx" to 12, "cy" to 12, "r" to 2)),
            ),
            customAttrs = mapOf("width" to 32, "class" to "brand-mark", "stroke-width" to 1),
        )

        icon.namespaceURI shouldBe "http://www.w3.org/2000/svg"
        icon.getAttribute("width") shouldBe "32"
        icon.getAttribute("height") shouldBe "24"
        icon.getAttribute("class") shouldBe "brand-mark"
        icon.getAttribute("stroke-width") shouldBe "1"
        icon.querySelector("path")?.getAttribute("d") shouldBe "M4 12h16"
        icon.querySelector("circle")?.getAttribute("r") shouldBe "2"
    }

    test("rejects unsupported SVG attribute values") {
        shouldThrow<IllegalArgumentException> {
            createElement(listOf(IconNodeElement("path", mapOf("d" to true))))
        }
    }

    test("renders a decorative icon in a managed span") {
        val root = Div()

        val icon = root.lucideIcon(
            LucideIcons.Search,
            size = 20,
            strokeWidth = 1,
            className = "toolbar-icon",
            id = "search-icon",
        )

        icon.id shouldBe "search-icon"
        val svg = icon.element.innerHTML.toString()
        svg shouldContain "<svg"
        svg shouldContain "width=\"20\" height=\"20\""
        svg shouldContain "stroke-width=\"1\""
        svg shouldContain "class=\"toolbar-icon\""
        svg shouldContain "aria-hidden=\"true\""
        svg shouldContain "<circle cx=\"11\" cy=\"11\" r=\"8\">"
    }

    test("renders labeled icons with escaped accessible names") {
        val root = Div()
        val label = "Find \"this\" & <that>"

        val icon = root.lucideIcon(LucideIcons.Menu, label = label)
        val svg = icon.element.querySelector("svg") ?: error("SVG was not rendered")

        svg.getAttribute("role") shouldBe "img"
        svg.getAttribute("aria-label") shouldBe label
        svg.getAttribute("aria-hidden") shouldBe null

    }

    test("provides Lucide icons for unsorted and directional sort states") {
        val root = Div()

        val unsorted = root.lucideIcon(LucideIcons.ArrowUpDown)
        val ascending = root.lucideIcon(LucideIcons.ArrowUp)
        val descending = root.lucideIcon(LucideIcons.ArrowDown)

        unsorted.element.querySelectorAll("svg path").length shouldBe 4
        ascending.element.querySelectorAll("svg path").length shouldBe 2
        descending.element.querySelectorAll("svg path").length shouldBe 2
    }

    test("provides system, light, and dark theme icons") {
        val root = Div()

        val monitor = root.lucideIcon(LucideIcons.Monitor)
        val sun = root.lucideIcon(LucideIcons.Sun)
        val moon = root.lucideIcon(LucideIcons.Moon)

        monitor.element.querySelector("svg rect")?.getAttribute("rx") shouldBe "2"
        sun.element.querySelectorAll("svg path").length shouldBe 8
        moon.element.querySelectorAll("svg path").length shouldBe 1
    }

    test("provides account action icons") {
        val root = Div()

        val logIn = root.lucideIcon(LucideIcons.LogIn)
        val logOut = root.lucideIcon(LucideIcons.LogOut)
        val userPlus = root.lucideIcon(LucideIcons.UserPlus)

        logIn.element.querySelectorAll("svg path, svg polyline, svg line").length shouldBe 3
        logOut.element.querySelectorAll("svg path, svg polyline, svg line").length shouldBe 3
        userPlus.element.querySelectorAll("svg path, svg circle, svg line").length shouldBe 4
    }

    test("provides a copy action icon") {
        val root = Div()

        val copy = root.lucideIcon(LucideIcons.Copy)

        copy.element.querySelectorAll("svg rect, svg path").length shouldBe 2
    }

    test("provides a retry action icon") {
        val root = Div()

        val retry = root.lucideIcon(LucideIcons.RotateCcw)

        retry.element.querySelectorAll("svg path").length shouldBe 2
    }

    test("provides an AI sparkles icon") {
        val root = Div()

        val sparkles = root.lucideIcon(LucideIcons.Sparkles)

        sparkles.element.querySelectorAll("svg path").length shouldBe 2
        sparkles.element.querySelectorAll("svg circle").length shouldBe 1
    }

    test("provides image prompt and delete action icons") {
        val root = Div()

        val prompt = root.lucideIcon(LucideIcons.FileText)
        val delete = root.lucideIcon(LucideIcons.Trash2)

        prompt.element.querySelectorAll("svg path").length shouldBe 5
        delete.element.querySelectorAll("svg path").length shouldBe 5
    }

    test("provides right and down disclosure chevrons") {
        val root = Div()

        val right = root.lucideIcon(LucideIcons.ChevronRight)
        val down = root.lucideIcon(LucideIcons.ChevronDown)

        right.element.querySelector("svg path")?.getAttribute("d") shouldBe "m9 18 6-6-6-6"
        down.element.querySelector("svg path")?.getAttribute("d") shouldBe "m6 9 6 6 6-6"
    }

    test("rejects invalid icon dimensions and blank labels") {
        val root = Div()

        shouldThrow<IllegalArgumentException> { root.lucideIcon(LucideIcons.X, size = 0) }
        shouldThrow<IllegalArgumentException> { root.lucideIcon(LucideIcons.X, strokeWidth = 0) }
        shouldThrow<IllegalArgumentException> { root.lucideIcon(LucideIcons.X, label = " ") }

    }
})