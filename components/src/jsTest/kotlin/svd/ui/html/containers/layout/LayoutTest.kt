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
})