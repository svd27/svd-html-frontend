package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain

class InlineLiteralHTMLTest : FunSpec({
    test("inlineLiteralHTML creates a managed span containing the supplied markup") {
        val root = Div()
        val literalHtml = "<svg aria-hidden=\"true\"><path d=\"M0 0\"></path></svg>"

        val inline = root.inlineLiteralHTML(literalHtml)

        inline.element.tagName shouldBe "SPAN"
        inline.element.innerHTML.toString() shouldContain "<svg"
        inline.element.innerHTML.toString() shouldContain "<path"
        inline.element.querySelector("svg").shouldNotBeNull()

        root.dispose()
    }
})