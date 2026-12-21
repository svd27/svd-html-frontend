@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers.layout

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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

    test("AppLayout without minimizable regions renders no floating toggle or backdrop") {
        val layout = AppLayout(fillViewport = true)
        layout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        layout.renderBindingPass {
            layout.main { +"Page" }
        }

        layout.element.querySelector(".region-toggle") shouldBe null
        layout.element.querySelector(".region-backdrop") shouldBe null
        layout.dispose()
    }

    test("AppLayout minimizable end aside toggles collapsed state and survives render passes") {
        runTest {
            val changes = mutableListOf<Pair<LayoutRegion, Boolean>>()
            val layout = AppLayout(
                endAsideMinimizable = true,
                endAsideLabel = "Inspector",
                onMinimizedChange = { region, minimized -> changes += region to minimized },
            )
            layout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
            val host = Div()
            host.element.appendChild(layout.element)
            document.body.appendChild(host.element)
            runCurrent()

            layout.renderBindingPass {
                layout.main { +"Story" }
                layout.endAside { +"Inspector content" }
            }
            runCurrent()

            val aside = layout.element.querySelector("aside.end") as web.html.HTMLElement
            val toggle = layout.element.querySelector("button.region-toggle") as web.html.HTMLButtonElement
            aside.id shouldBe toggle.getAttribute("aria-controls")
            toggle.hasAttribute("hidden") shouldBe false
            toggle.getAttribute("aria-expanded") shouldBe "true"
            toggle.getAttribute("aria-label") shouldBe "Hide Inspector"

            toggle.click()
            runCurrent()
            layout.endAsideMinimized shouldBe true
            aside.getAttribute("data-minimized") shouldBe ""
            aside.hasAttribute("inert") shouldBe true
            aside.getAttribute("aria-hidden") shouldBe "true"
            layout.element.getAttribute("data-minimized-end") shouldBe ""
            toggle.getAttribute("aria-expanded") shouldBe "false"
            toggle.getAttribute("aria-label") shouldBe "Show Inspector"
            changes shouldBe listOf(LayoutRegion.END to true)

            layout.renderBindingPass {
                layout.main { +"Updated story" }
                layout.endAside { +"Inspector content" }
            }
            runCurrent()
            layout.endAsideMinimized shouldBe true
            layout.element.querySelectorAll("button.region-toggle").length shouldBe 1

            layout.renderBindingPass {
                layout.main { +"Story only" }
            }
            runCurrent()
            toggle.hasAttribute("hidden") shouldBe true

            host.element.remove()
        }
    }

    test("AppLayout Escape collapses an expanded minimizable start aside") {
        runTest {
            val layout = AppLayout(
                startAsideMinimizable = true,
                startAsideInitiallyMinimized = false,
            )
            layout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
            val host = Div()
            host.element.appendChild(layout.element)
            document.body.appendChild(host.element)
            runCurrent()

            layout.renderBindingPass {
                layout.startAside { +"Navigation" }
                layout.main { +"Page" }
            }
            runCurrent()
            layout.startAsideMinimized shouldBe false
            val aside = layout.element.querySelector("aside.start") as web.html.HTMLElement
            aside.dispatchEvent(
                js("new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true })")
                    .unsafeCast<web.events.Event>(),
            )
            runCurrent()
            layout.startAsideMinimized shouldBe true

            host.element.remove()
        }
    }
})

private var nextLayoutTestId = 0

private suspend fun awaitBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}