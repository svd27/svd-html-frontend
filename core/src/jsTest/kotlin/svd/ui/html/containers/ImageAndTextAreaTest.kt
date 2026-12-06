package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class ImageAndTextAreaTest : FunSpec({
    test("image and multi-line input builders expose their typed properties") {
        val root = Div()

        val image = root.image("generated-image") {
            src = "https://cdn.example.test/image.png"
            alt = "A generated landscape"
        }
        val textArea = root.textArea("reference-urls") {
            element.rows = 4
            value = "https://cdn.example.test/reference.png"
        }

        image.element.tagName shouldBe "IMG"
        image.element.getAttribute("src") shouldBe "https://cdn.example.test/image.png"
        image.alt shouldBe "A generated landscape"
        textArea.element.tagName shouldBe "TEXTAREA"
        textArea.element.getAttribute("data-svd-id") shouldBe "reference-urls"
        textArea.element.rows shouldBe 4
        textArea.value shouldBe "https://cdn.example.test/reference.png"

        root.dispose()
    }
})