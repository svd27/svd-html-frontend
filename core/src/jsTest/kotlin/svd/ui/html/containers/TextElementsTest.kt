package svd.ui.html.containers

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

class TextElementsTest : FunSpec({
    test("heading and paragraph DSL helpers create their matching elements") {
        val root = Div()
        var headingOneInitialized = false

        val headingOne = root.h1 {
            headingOneInitialized = true
            +"Heading one"
        }
        val headingTwo = root.h2 { +"Heading two" }
        val headingThree = root.h3 { +"Heading three" }
        val paragraph = root.p { +"Paragraph" }
        val preformatted = root.pre { code { +"val answer = 42" } }

        headingOne.element.tagName shouldBe "H1"
        headingTwo.element.tagName shouldBe "H2"
        headingThree.element.tagName shouldBe "H3"
        paragraph.element.tagName shouldBe "P"
        preformatted.element.tagName shouldBe "PRE"

        eventually(5.seconds) {
            headingOneInitialized shouldBe true
            headingOne.element.textContent shouldBe "Heading one"
            headingTwo.element.textContent shouldBe "Heading two"
            headingThree.element.textContent shouldBe "Heading three"
            paragraph.element.textContent shouldBe "Paragraph"
            preformatted.element.querySelector("code")?.textContent shouldBe "val answer = 42"
        }

        root.dispose()
    }
})