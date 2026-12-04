package svd.ui.html.containers

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds
import svd.ui.html.Tag

class MixedContentTest : FunSpec({
    test("appends text around containers in DSL order") {
        val root = Div()

        root.apply {
            +"some text "
            tag(Tag.I) { +"italics" }
            +" more text "
            tag(Tag.B) { +"bold" }
        }

        eventually(5.seconds) {
            root.element.textContent shouldBe "some text italics more text bold"
            root.element.children.length shouldBe 2
            root.element.querySelector("i")?.textContent shouldBe "italics"
            root.element.querySelector("b")?.textContent shouldBe "bold"
        }

        root.dispose()
    }

    test("updates and removes tracked text when rendering again") {
        val root = Div()
        var includePrefix = true
        var label = "middle"
        var suffix = " end"

        fun renderContent() {
            root.render {
                with(root) {
                    if (includePrefix) +"prefix "
                    span { +label }
                    +suffix
                }
            }
        }

        renderContent()
        root.element.textContent shouldBe "prefix middle end"
        root.element.children.length shouldBe 1
        root.element.querySelector("span")?.textContent shouldBe "middle"

        includePrefix = false
        label = "updated"
        suffix = " done"
        renderContent()

        root.element.textContent shouldBe "updated done"
        root.element.children.length shouldBe 1
        root.element.querySelector("span")?.textContent shouldBe "updated"

        root.setText("replacement")
        root.element.textContent shouldBe "replacement"
        root.element.children.length shouldBe 0

        root.dispose()
    }
})