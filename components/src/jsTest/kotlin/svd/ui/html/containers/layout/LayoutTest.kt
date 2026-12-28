@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers.layout

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import svd.ui.html.containers.*
import web.html.HTMLButtonElement
import web.html.HTMLElement

class LayoutTest : FunSpec({
    test("BorderLayout is an independent article layout with a section center") {
        val host = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
        val appLayout = AppLayout()
        val borderLayout = BorderLayout()
        host.addChild("app", appLayout)
        host.addChild("article", borderLayout)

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

        host.removeChild("app")
        host.removeChild("article")
    }

    test("BorderLayout reuses and exposes its dynamically managed regions") {
        val host = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
        val layout = BorderLayout()
        host.addChild("article", layout)
        val center = layout.center { +"First" }

        layout.getChild("center") shouldBeSameInstanceAs center
        val reusedCenter = layout.center { +"Updated" }
        reusedCenter shouldBeSameInstanceAs center
        center.element.textContent shouldBe "Updated"

        layout.removeChild("center") shouldBe true
        layout.getChild("center") shouldBe null
        center.element.parentNode shouldBe null
        host.removeChild("article")
    }

    test("StackLayout creates a vertical stack with managed dynamic children") {
        val testHost = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
        val host = Div()
        testHost.addChild("stack-host", host)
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
        first.element.parentNode shouldBe null
        testHost.removeChild("stack-host")
        host.element.parentNode shouldBe null
        second.element.parentNode shouldBe stack.element
    }

    test("a nested keyed BorderLayout is reused and its regions are disposed when omitted") {
        runTest {
            val host = ComponentTestHost(this)
            val layout = AppLayout()
            host.addChild("app", layout)
            lateinit var article: BorderLayout
            lateinit var articleCenter: Section
            var centerClicks = 0

            layout.renderBindingPass {
                layout.main {
                    article = borderLayout(id = "article") {
                        articleCenter = center {
                            +"First"
                            onClick { centerClicks++ }
                        }
                    }
                }
            }
            var rendered: BorderLayout? = null
            layout.renderBindingPass {
                layout.main {
                    rendered = borderLayout(id = "article") {
                        center {
                            +"Updated"
                            onClick { centerClicks++ }
                        }
                    }
                }
            }
            rendered shouldBeSameInstanceAs article
            article.element.textContent shouldBe "Updated"
            articleCenter.element.parentNode shouldBe article.element

            layout.renderBindingPass { layout.main() }
            article.element.parentNode shouldBe null
            articleCenter.element.parentNode shouldBe article.element
            articleCenter.element.dispatchClick()
            runCurrent()
            centerClicks shouldBe 0
            host.removeChild("app")
        }
    }

    test("BorderLayout fillViewport opts into the bounded viewport class") {
        val testHost = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
        val host = Div()
        testHost.addChild("host", host)
        val layout = host.borderLayout("bounded", fillViewport = true) {
            center { +"Center" }
        }

        layout.hasClass("borderlayout") shouldBe true
        layout.hasClass("borderlayout--viewport") shouldBe true
        layout.element.querySelector(".region-toggle") shouldBe null
        testHost.removeChild("host")
    }

    test("BorderLayout minimizable end aside collapses, expands, and collapses on Escape") {
        runTest {
            val changes = mutableListOf<Pair<LayoutRegion, Boolean>>()
            val testHost = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
            val host = Div()
            testHost.addChild("host", host)
            val layout = host.borderLayout(
                id = "rp-layout",
                fillViewport = true,
                endAsideMinimizable = true,
                endAsideLabel = "Inspector",
                onMinimizedChange = { region, minimized -> changes += region to minimized },
            ) {
                center { +"Transcript" }
                endAside { +"Scene and bible" }
            }

            val aside = layout.element.querySelector("aside.end") as HTMLElement
            val toggle = layout.element.querySelector("button.region-toggle") as HTMLButtonElement
            toggle.hasAttribute("hidden") shouldBe false
            toggle.getAttribute("aria-controls") shouldBe aside.id
            toggle.getAttribute("aria-expanded") shouldBe "true"
            aside.hasAttribute("data-minimized") shouldBe false

            toggle.dispatchClick()
            runCurrent()
            layout.endAsideMinimized shouldBe true
            aside.getAttribute("data-minimized") shouldBe ""
            aside.hasAttribute("inert") shouldBe true
            aside.getAttribute("aria-hidden") shouldBe "true"
            layout.element.getAttribute("data-minimized-end") shouldBe ""
            toggle.getAttribute("aria-expanded") shouldBe "false"
            toggle.getAttribute("aria-label") shouldBe "Show Inspector"
            changes shouldBe listOf(LayoutRegion.END to true)

            toggle.dispatchClick()
            runCurrent()
            layout.endAsideMinimized shouldBe false
            aside.hasAttribute("data-minimized") shouldBe false
            aside.hasAttribute("inert") shouldBe false
            layout.element.hasAttribute("data-minimized-end") shouldBe false

            layout.element.dispatchEvent(
                js("new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true })")
                    .unsafeCast<web.events.Event>(),
            )
            runCurrent()
            layout.endAsideMinimized shouldBe true
            changes shouldBe listOf(LayoutRegion.END to true, LayoutRegion.END to false, LayoutRegion.END to true)

            testHost.removeChild("host")
        }
    }

    test("BorderLayout resizable end aside exposes a keyboard separator and respects its maximum width") {
        val testHost = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
        val host = Div()
        testHost.addChild("host", host)
        val layout = host.borderLayout(
            id = "resizable-layout",
            endAsideResizable = true,
            endAsideInitialWidth = 0.39f,
        ) {
            center { +"Transcript" }
            endAside { +"Summary" }
        }
        val separator = checkNotNull(layout.element.querySelector(".borderlayout-end-resizer")) {
            "layout html=${layout.element.innerHTML}"
        } as HTMLElement

        separator.getAttribute("role") shouldBe "separator"
        separator.getAttribute("aria-orientation") shouldBe "vertical"
        separator.getAttribute("aria-label") shouldBe "Resize Panel"
        separator.getAttribute("aria-valuemin") shouldBe "20"
        separator.getAttribute("aria-valuemax") shouldBe "40"
        separator.getAttribute("aria-valuenow") shouldBe "39"

        separator.dispatchEvent(
            js("new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true, cancelable: true })")
                .unsafeCast<web.events.Event>(),
        )

        separator.getAttribute("aria-valuenow") shouldBe "40"
        layout.element.style.getPropertyValue("--borderlayout-end-width") shouldBe "40%"
        testHost.removeChild("host")
    }
})