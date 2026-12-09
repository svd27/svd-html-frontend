package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class FormElementTest : FunSpec({
    test("builds associated labels and dynamic select options") {
        val container = Div()
        val label = container.label("prompt-scope-label") {
            htmlFor = "prompt-scope"
            +"Prompt scope"
        }
        val select = container.select {}
        select.element.setAttribute("id", "prompt-scope")
        val globalOption = select.option("global-option") {
            value = "global"
            +"Global"
        }
        val familyOption = select.option("family-option") {
            value = "family"
            disabled = true
            +"Model family"
        }

        label.htmlFor shouldBe "prompt-scope"
        label.element.textContent shouldBe "Prompt scope"
        globalOption.value shouldBe "global"
        globalOption.element.textContent shouldBe "Global"
        familyOption.disabled shouldBe true
        select.element.querySelectorAll("option").length shouldBe 2

        container.dispose()
    }
})