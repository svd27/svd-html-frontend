package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ContainerAttributesTest : FunSpec({
    test("sets and clears the browser-native tooltip") {
        val container = Div()

        container.tooltip("Groq / openai/gpt-oss-20b")
        container.element.getAttribute("title") shouldBe "Groq / openai/gpt-oss-20b"

        container.tooltip("")
        container.element.hasAttribute("title") shouldBe false

        container.tooltip("Model provider/model")
        container.tooltip(null)
        container.element.hasAttribute("title") shouldBe false
    }
})