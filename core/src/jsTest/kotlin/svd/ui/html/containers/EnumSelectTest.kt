package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private enum class DemoRole {
    USER,
    ADMIN,
    EDITOR,
}

class EnumSelectTest : FunSpec({
    test("exposes enum-typed single selection and labels") {
        val select = Div().enumSelect<DemoRole>(
            optionLabel = { it.name.lowercase().replaceFirstChar(Char::uppercase) },
        )

        select.typeValue = DemoRole.ADMIN

        select.typeValue shouldBe DemoRole.ADMIN
        select.selectedValues shouldBe setOf(DemoRole.ADMIN)
        select.element.querySelector("option[value='ADMIN']")?.textContent shouldBe "Admin"
        select.element.multiple shouldBe false
        select.dispose()
    }

    test("supports typed multi-selection and disabled options") {
        val select = Div().enumSelect<DemoRole>(
            multiple = true,
            optionDisabled = { it == DemoRole.USER },
        )

        select.selectedValues = setOf(DemoRole.USER, DemoRole.ADMIN)

        select.element.multiple shouldBe true
        select.selectedValues shouldBe setOf(DemoRole.USER, DemoRole.ADMIN)
        select.element.querySelector("option[value='USER']")?.getAttribute("disabled") shouldBe ""
        select.dispose()
    }
})