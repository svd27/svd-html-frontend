@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers.layout

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.*
import svd.ui.html.Application
import svd.ui.html.containers.*
import web.dom.ElementId
import web.dom.document

class LayoutTest : FunSpec({
    test("AppLayout uses semantic page regions and stable CSS classes") {
        val layout = AppLayout()
        layout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))

        lateinit var header: Header
        lateinit var start: Aside
        lateinit var main: Main
        lateinit var end: Aside
        lateinit var footer: Footer
        layout.renderBindingPass {
            header = layout.header { +"Header" }
            start = layout.startAside {
                element.setAttribute("aria-label", "Primary navigation")
            }
            main = layout.main { +"Page" }
            end = layout.endAside {
                element.setAttribute("aria-label", "Related content")
            }
            footer = layout.footer { +"Footer" }
        }

        layout.element.tagName shouldBe "DIV"
        layout.hasClass("applayout") shouldBe true
        header.element.tagName shouldBe "HEADER"
        start.element.tagName shouldBe "ASIDE"
        start.element.getAttribute("aria-label") shouldBe "Primary navigation"
        start.hasClass("start") shouldBe true
        main.element.tagName shouldBe "MAIN"
        end.element.tagName shouldBe "ASIDE"
        end.hasClass("end") shouldBe true
        footer.element.tagName shouldBe "FOOTER"

        layout.dispose()
    }

    test("AppLayout fillViewport opts into the pinned viewport modifier class") {
        val layout = AppLayout(fillViewport = true)
        layout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))

        layout.hasClass("applayout") shouldBe true
        layout.hasClass("applayout--viewport") shouldBe true
        layout.dispose()

        val nested = svd.ui.html.containers.Div("host").appLayout("nested", fillViewport = true) {}
        nested.hasClass("applayout--viewport") shouldBe true
        nested.dispose()
    }

    test("keyed regions are reused, reordered, and removed when omitted") {
        val layout = AppLayout()
        layout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        lateinit var header: Header
        lateinit var main: Main
        lateinit var footer: Footer

        layout.renderBindingPass {
            header = layout.header { +"Header" }
            main = layout.main { +"Original" }
            footer = layout.footer { +"Footer" }
        }
        layout.element.children.length shouldBe 3

        lateinit var reusedMain: Main
        lateinit var reusedHeader: Header
        layout.renderBindingPass {
            reusedMain = layout.main { +"Updated" }
            reusedHeader = layout.header { +"Header" }
        }

        reusedMain shouldBeSameInstanceAs main
        reusedHeader shouldBeSameInstanceAs header
        reusedMain.element.textContent shouldBe "Updated"
        footer.element.parentNode shouldBe null
        layout.element.children.length shouldBe 2
        layout.element.children.item(0)?.tagName shouldBe "MAIN"
        layout.element.children.item(1)?.tagName shouldBe "HEADER"

        layout.dispose()
    }

    test("Application mounts and initializes the requested typed root") {
        val id = "layout-test-${nextLayoutTestId++}"
        val host = Div()
        host.element.id = ElementId(id)
        document.body.appendChild(host.element)
        lateinit var mounted: AppLayout
        lateinit var main: Main

        Application(id, ::AppLayout) {
            mounted = this
            main = main { +"Mounted content" }
        }
        awaitBrowserEventLoop()

        mounted.element.tagName shouldBe "DIV"
        mounted.element.parentNode shouldBe host.element
        main.element.tagName shouldBe "MAIN"
        main.element.textContent shouldBe "Mounted content"

        mounted.dispose()
        host.element.parentNode?.removeChild(host.element)
    }
})

private var nextLayoutTestId = 0

private suspend fun awaitBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}