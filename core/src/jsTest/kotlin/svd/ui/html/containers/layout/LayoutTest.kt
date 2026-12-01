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
        layout.hasClass("svd-app-layout") shouldBe true
        header.element.tagName shouldBe "HEADER"
        header.hasClass("svd-app-layout__header") shouldBe true
        start.element.tagName shouldBe "ASIDE"
        start.element.getAttribute("aria-label") shouldBe "Primary navigation"
        start.hasClass("svd-app-layout__start") shouldBe true
        main.element.tagName shouldBe "MAIN"
        main.hasClass("svd-app-layout__main") shouldBe true
        end.element.tagName shouldBe "ASIDE"
        end.hasClass("svd-app-layout__end") shouldBe true
        footer.element.tagName shouldBe "FOOTER"
        footer.hasClass("svd-app-layout__footer") shouldBe true

        layout.dispose()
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
        borderLayout.hasClass("svd-border-layout") shouldBe true
        articleHeader.element.tagName shouldBe "HEADER"
        articleCenter.element.tagName shouldBe "SECTION"
        articleCenter.hasClass("svd-border-layout__center") shouldBe true
        articleCenter.element.parentNode shouldBe borderLayout.element
        appMain.element.tagName shouldBe appLayout.element.children.item(0)?.tagName
        appMain shouldBeSameInstanceAs appLayout.main()

        appLayout.dispose()
        borderLayout.dispose()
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
        layout.element.children.item(0)?.getAttribute("class") shouldBe "svd-app-layout__main"
        layout.element.children.item(1)?.getAttribute("class") shouldBe "svd-app-layout__header"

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