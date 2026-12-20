@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers.layout

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.js.unsafeCast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import svd.ui.html.containers.ComponentTestHost
import svd.ui.html.containers.Div
import web.dom.document
import web.events.Event

class DeckLayoutTest : FunSpec({
    test("DeckLayout keeps keyed views and only displays the selected one") {
        val host = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
        val deck = DeckLayout()
        host.addChild("deck", deck)
        val summary = Div().apply { +"Summary" }
        val details = Div().apply { +"Details" }

        deck.addView("summary", summary)
        deck.addView("details", details)

        deck.selectedViewId shouldBe "summary"
        summary.element.hasAttribute("hidden") shouldBe false
        details.element.hasAttribute("hidden") shouldBe true
        deck.selectView("details") shouldBe true
        deck.selectedViewId shouldBe "details"
        summary.element.hasAttribute("hidden") shouldBe true
        details.element.hasAttribute("hidden") shouldBe false
        summary.element.parentNode shouldBe deck.element.querySelector(".decklayout-panels")
        summary.element.parentNode shouldBe deck.element.querySelector(".decklayout-panels")
        deck.selectView("missing") shouldBe false
        deck.removeView("details") shouldBe true
        deck.selectedViewId shouldBe "summary"
        details.element.parentNode shouldBe null
        deck.removeView("summary") shouldBe true
        deck.selectedViewId shouldBe null
        summary.element.parentNode shouldBe null
        host.removeChild("deck")
    }

    test("TabPanel synchronizes accessible tabs and views for pointer and keyboard activation") {
        val testHost = ComponentTestHost(CoroutineScope(currentCoroutineContext()))
        val host = Div()
        testHost.addChild("page", host)
        document.body.appendChild(testHost.element)
        val tabs = host.tabPanel("settings", ariaLabel = "Settings")
        val profile = Div().apply { +"Profile settings" }
        val security = Div().apply { +"Security settings" }

        tabs.addTab("profile", "Profile", profile)
        tabs.addTab("security", "Security", security)

        val tabList = tabs.element.querySelector("[role='tablist']")
        tabList?.getAttribute("aria-label") shouldBe "Settings"
        val tabElements = tabs.element.querySelectorAll("[role='tab']")
        tabElements.length shouldBe 2
        val profileTab = tabElements.item(0) ?: error("Profile tab was not rendered")
        val securityTab = tabElements.item(1) ?: error("Security tab was not rendered")

        profileTab.getAttribute("aria-selected") shouldBe "true"
        profileTab.getAttribute("tabindex") shouldBe "0"
        profile.element.getAttribute("role") shouldBe "tabpanel"
        profile.element.getAttribute("aria-labelledby") shouldBe profileTab.getAttribute("id")
        profileTab.getAttribute("aria-controls") shouldBe profile.element.getAttribute("id")
        securityTab.getAttribute("aria-selected") shouldBe "false"
        security.element.hasAttribute("hidden") shouldBe true

        securityTab.dispatchEvent(js("new Event('click', { bubbles: true })").unsafeCast<Event>())
        tabs.selectedViewId shouldBe "security"
        securityTab.getAttribute("aria-selected") shouldBe "true"
        security.element.hasAttribute("hidden") shouldBe false

        val arrowLeft = js("new KeyboardEvent('keydown', { key: 'ArrowLeft', bubbles: true, cancelable: true })")
            .unsafeCast<Event>()
        securityTab.dispatchEvent(arrowLeft)
        arrowLeft.defaultPrevented shouldBe true
        tabs.selectedViewId shouldBe "profile"
        document.activeElement shouldBe profileTab
        profileTab.getAttribute("tabindex") shouldBe "0"
        securityTab.getAttribute("tabindex") shouldBe "-1"

        val end = js("new KeyboardEvent('keydown', { key: 'End', bubbles: true, cancelable: true })")
            .unsafeCast<Event>()
        profileTab.dispatchEvent(end)
        tabs.selectedViewId shouldBe "security"
        document.activeElement shouldBe securityTab

        val home = js("new KeyboardEvent('keydown', { key: 'Home', bubbles: true, cancelable: true })")
            .unsafeCast<Event>()
        securityTab.dispatchEvent(home)
        tabs.selectedViewId shouldBe "profile"

        profile.element.parentNode shouldBe tabs.element.querySelector(".decklayout-panels")
        tabs.removeTab("security") shouldBe true
        tabs.selectedViewId shouldBe "profile"
        security.element.parentNode shouldBe null

        testHost.removeChild("page")
        document.body.removeChild(testHost.element)
    }
})