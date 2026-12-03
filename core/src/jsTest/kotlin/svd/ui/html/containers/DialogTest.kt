package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import web.dom.document

class DialogTest : FunSpec({
    test("creates a managed dialog with native non-modal and modal display modes") {
        val root = Div()
        val dialog = root.dialog("confirmation") {
            div { +"Continue?" }
        }
        document.body.appendChild(root.element)

        try {
            dialog.element.tagName.lowercase() shouldBe "dialog"
            dialog.element.getAttribute("data-svd-id") shouldBe "confirmation"
            dialog.isOpen shouldBe false

            dialog.show()
            dialog.isOpen shouldBe true
            dialog.element.matches(":modal") shouldBe false

            dialog.close("confirmed")
            dialog.isOpen shouldBe false
            dialog.element.returnValue shouldBe "confirmed"

            dialog.showModal()
            dialog.isOpen shouldBe true
            dialog.element.matches(":modal") shouldBe true

            dialog.close()
            dialog.isOpen shouldBe false
        } finally {
            if (dialog.isOpen) dialog.close()
            root.dispose()
            document.body.removeChild(root.element)
        }
    }
})