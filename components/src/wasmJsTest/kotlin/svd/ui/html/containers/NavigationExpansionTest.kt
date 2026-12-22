@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class NavigationExpansionTest : FunSpec({
    test("supports expandable navigation with click and programmatic control") {
        runTest {
            val root = Div()
            val host = ComponentTestHost(this)
            host.addChild("root", root)
            val navigation = root.navigation(
                ariaLabel = "Chat actions",
                items = listOf(
                    NavigationItem("new", "New", "#chat/new"),
                    NavigationItem("load", "Load", "#chat/load"),
                    NavigationItem("save", "Save", "#chat/save"),
                ),
                expandable = true,
                initiallyExpanded = false,
                expansionLabel = "Chat actions",
            )
            val toggle = navigation.element.querySelector("button.svd-navigation__toggle")!!
            val submenu = navigation.element.querySelector(".svd-navigation__submenu")!!

            navigation.isExpanded shouldBe false
            toggle.getAttribute("aria-expanded") shouldBe "false"
            submenu.hasAttribute("hidden") shouldBe true
            navigation.element.querySelector(".svd-navigation__expansion-handle")?.textContent shouldBe "▸"
            submenu.querySelector("a[href='#chat/new']")?.getAttribute("href") shouldBe "#chat/new"

            navigation.setExpanded(true)
            navigation.isExpanded shouldBe true
            toggle.getAttribute("aria-expanded") shouldBe "true"
            submenu.hasAttribute("hidden") shouldBe false
            navigation.element.querySelector(".svd-navigation__expansion-handle")?.textContent shouldBe "▾"
            submenu.querySelector("a[href='#chat/new']")?.getAttribute("href") shouldBe "#chat/new"

            navigation.setExpanded(false)
            navigation.isExpanded shouldBe false
            toggle.getAttribute("aria-expanded") shouldBe "false"
            submenu.hasAttribute("hidden") shouldBe true

            navigation.setExpanded(true)
            toggle.dispatchClick()
            runCurrent()
            navigation.isExpanded shouldBe false
            toggle.getAttribute("aria-expanded") shouldBe "false"
            submenu.hasAttribute("hidden") shouldBe true
            navigation.element.querySelector(".svd-navigation__expansion-handle")?.textContent shouldBe "▸"

            host.removeChild("root")
        }
    }

    test("expands a group's action submenu without consuming its navigation link")
        .config(coroutineTestScope = true) {
            val root = Div()
            val host = ComponentTestHost(this)
            host.addChild("root", root)
            val navigated = mutableListOf<String>()
            val navigation = root.navigation(
                id = "chat-navigation",
                groups = listOf(
                    NavigationGroup(
                        items = listOf(NavigationItem("chat", "Chat", "#chat")),
                        content = {
                            button(id = "new-chat") {
                                element.setAttribute("id", "new-chat")
                                element.setAttribute("data-navigation-action", "")
                                +"New chat"
                            }
                            button(id = "settings-action") {
                                element.setAttribute("id", "settings-action")
                                +"Settings"
                            }
                        },
                        expansionKey = "chat-actions",
                        expandable = true,
                        initiallyExpanded = false,
                        expansionLabel = "Chat actions",
                    ),
                ),
                selectedKey = "chat",
                onNavigate = { key, _ -> navigated += key },
            )
            val chatLink = navigation.element.querySelector("a[href='#chat']")!!
            val toggle = navigation.element.querySelector("span.svd-navigation__group-toggle")!!
            val submenu = navigation.element.querySelector("#chat-navigation-submenu-0")!!

            navigation.isGroupExpanded("chat-actions") shouldBe false
            toggle.tagName shouldBe "SPAN"
            toggle.getAttribute("role") shouldBe "button"
            toggle.getAttribute("tabindex") shouldBe "0"
            toggle.nextElementSibling?.tagName shouldBe "A"
            toggle.getAttribute("aria-expanded") shouldBe "false"
            submenu.hasAttribute("hidden") shouldBe true
            submenu.querySelector("button#new-chat")?.textContent shouldBe "New chat"

            chatLink.dispatchClick()
            testCoroutineScheduler.runCurrent()
            navigated shouldBe listOf("chat")

            navigation.setGroupExpanded("chat-actions", true)
            navigation.isGroupExpanded("chat-actions") shouldBe true
            toggle.getAttribute("aria-expanded") shouldBe "true"
            submenu.hasAttribute("hidden") shouldBe false

            val settingsAction = submenu.querySelector("button#settings-action")!!
            settingsAction.dispatchClick()
            testCoroutineScheduler.runCurrent()
            navigation.isGroupExpanded("chat-actions") shouldBe true
            settingsAction.dispatchDomEvent("change")
            testCoroutineScheduler.runCurrent()
            navigation.isGroupExpanded("chat-actions") shouldBe true

            submenu.querySelector("button#new-chat")!!.dispatchClick()
            testCoroutineScheduler.runCurrent()
            navigation.isGroupExpanded("chat-actions") shouldBe false
            toggle.getAttribute("aria-expanded") shouldBe "false"
            submenu.hasAttribute("hidden") shouldBe true

            toggle.dispatchClick()
            testCoroutineScheduler.runCurrent()
            navigation.isGroupExpanded("chat-actions") shouldBe true

            toggle.dispatchClick()
            testCoroutineScheduler.runCurrent()
            navigation.isGroupExpanded("chat-actions") shouldBe false
            toggle.getAttribute("aria-expanded") shouldBe "false"
            submenu.hasAttribute("hidden") shouldBe true

            host.removeChild("root")
    }

})