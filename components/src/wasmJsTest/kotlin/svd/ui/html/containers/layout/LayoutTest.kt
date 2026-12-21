@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers.layout

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import svd.ui.html.containers.ComponentTestHost
import svd.ui.html.containers.Div
import svd.ui.html.containers.dispatchClick
import web.events.Event
import web.html.HTMLButtonElement
import web.html.HTMLElement
import kotlin.js.js

class BorderLayoutMinimizableTest : FunSpec({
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

            layout.element.dispatchEvent(escapeKeyEvent())
            runCurrent()
            layout.endAsideMinimized shouldBe true
            changes shouldBe listOf(LayoutRegion.END to true, LayoutRegion.END to false, LayoutRegion.END to true)

            testHost.removeChild("host")
        }
    }
})

private fun escapeKeyEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true })")
