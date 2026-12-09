package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import web.dom.document

class PopoverTest : FunSpec({
    test("supports automatic popover mode and programmatic visibility") {
        val root = Div()
        val popover = root.popover("prompt-editor") {
            div { +"Prompt editor" }
        }
        document.body.appendChild(root.element)

        try {
            popover.element.tagName.lowercase() shouldBe "div"
            popover.element.getAttribute("popover") shouldBe "auto"
            popover.element.getAttribute("data-svd-id") shouldBe "prompt-editor"
            popover.isOpen shouldBe false

            popover.show()
            popover.isOpen shouldBe true

            popover.toggle() shouldBe false
            popover.isOpen shouldBe false
            popover.toggle() shouldBe true
            popover.isOpen shouldBe true
            popover.hide()
            popover.isOpen shouldBe false
        } finally {
            if (popover.isOpen) popover.hide()
            root.dispose()
            document.body.removeChild(root.element)
        }
    }

    test("manual popovers stay open until explicitly dismissed") {
        val root = Div()
        val popover = root.popover("manual-panel", mode = PopoverMode.MANUAL) {
            +"Manual panel"
        }
        document.body.appendChild(root.element)

        try {
            popover.element.getAttribute("popover") shouldBe "manual"
            popover.show()
            popover.isOpen shouldBe true

            popover.toggle() shouldBe false
            popover.isOpen shouldBe false
            popover.show()
            popover.hide()
            popover.isOpen shouldBe false
        } finally {
            if (popover.isOpen) popover.hide()
            root.dispose()
            document.body.removeChild(root.element)
        }
    }
})