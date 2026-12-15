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

    test("BorderLayout is an independent article layout with a section center") {
        val appLayout = AppLayout()
        val borderLayout = BorderLayout()
        appLayout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        borderLayout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))

        val appMain = appLayout.main { +"Page content" }
        val articleHeader = borderLayout.header { +"Article heading" }
        val articleCenter = borderLayout.center { +"Article content" }

        appLayout.element.tagName shouldBe "DIV"
        appMain.element.tagName shouldBe "MAIN"
        appMain.element.parentNode shouldBe appLayout.element
        borderLayout.element.tagName shouldBe "ARTICLE"
        borderLayout.hasClass("borderlayout") shouldBe true
        articleHeader.element.tagName shouldBe "HEADER"
        articleCenter.element.tagName shouldBe "SECTION"
        articleCenter.hasClass("center") shouldBe true
        articleCenter.element.parentNode shouldBe borderLayout.element
        appMain.element.tagName shouldBe appLayout.element.children.item(0)?.tagName
        appMain shouldBeSameInstanceAs appLayout.main()

        appLayout.dispose()
        borderLayout.dispose()
    }

    test("BorderLayout reuses and exposes its dynamically managed regions") {
        val layout = BorderLayout()
        val center = layout.center { +"First" }

        layout.getChild("center") shouldBeSameInstanceAs center
        val reusedCenter = layout.center { +"Updated" }
        reusedCenter shouldBeSameInstanceAs center
        center.element.textContent shouldBe "Updated"

        layout.removeChild("center") shouldBe true
        layout.getChild("center") shouldBe null
        center.isDisposed shouldBe true
        layout.dispose()
    }

    test("StackLayout creates a vertical stack with managed dynamic children") {
        val host = Div()
        val stack = host.stackLayout("items")
        val first = Div()
        val second = Section()

        stack.addChild("first", first)
        stack.addChild("second", second)

        stack.element.tagName shouldBe "DIV"
        stack.hasClass("stacklayout") shouldBe true
        stack.getChild("first") shouldBeSameInstanceAs first
        stack.element.children.length shouldBe 2
        first.element.parentNode shouldBe stack.element
        second.element.parentNode shouldBe stack.element

        stack.removeChild("first") shouldBe true
        first.isDisposed shouldBe true
        host.dispose()
        second.isDisposed shouldBe true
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

    test("a nested keyed BorderLayout is reused and its regions are disposed when omitted") {
        val layout = AppLayout()
        layout.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        lateinit var article: BorderLayout
        var disposed = 0

        layout.renderBindingPass {
            layout.main {
                article = borderLayout(id = "article") {
                    center { +"First" }
                }
            }
        }
        article.addContentDisposer { disposed++ }
        var rendered: BorderLayout? = null
        layout.renderBindingPass {
            layout.main {
                rendered = borderLayout(id = "article") {
                    center { +"Updated" }
                }
            }
        }
        rendered shouldBeSameInstanceAs article
        article.element.textContent shouldBe "Updated"
        disposed shouldBe 0

        layout.renderBindingPass { layout.main() }
        article.element.parentNode shouldBe null
        disposed shouldBe 1
        layout.dispose()
        disposed shouldBe 1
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