@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.core.test.testCoroutineScheduler
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class NavigationTest : FunSpec({
    test("renders accessible navigation links and marks the selected page") {
        runTest {
            val root = Div()
            val host = ComponentTestHost(this)
            host.addChild("root", root)
            val selected = mutableListOf<String>()
            val navigation = root.navigation(
                ariaLabel = "Application",
                items = listOf(
                    NavigationItem("home", "Home", "#home"),
                    NavigationItem("admin", "Admin", "#admin"),
                ),
                selectedKey = "home",
                onNavigate = { key, _ -> selected += key },
            )

            navigation.element.tagName.lowercase() shouldBe "nav"
            navigation.element.getAttribute("aria-label") shouldBe "Application"
            navigation.element.querySelectorAll("ul > li > a").length shouldBe 2
            navigation.element.querySelector(".svd-navigation__toggle") shouldBe null
            navigation.isExpanded shouldBe true
            navigation.element.querySelector("a[href='#home']")?.getAttribute("aria-current") shouldBe "page"
            navigation.element.querySelector("a[href='#admin']")?.getAttribute("aria-current") shouldBe null

            navigation.select("admin")
            navigation.element.querySelector("a[href='#home']")?.getAttribute("aria-current") shouldBe null
            navigation.element.querySelector("a[href='#admin']")?.getAttribute("aria-current") shouldBe "page"

            navigation.element.querySelector("a[href='#admin']")!!.dispatchClick()
            runCurrent()
            selected shouldBe listOf("admin")

            host.removeChild("root")
        }
    }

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

    test("keeps a navigation link separate from its expandable action submenu")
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
                        expansionHandle = { +"custom handle" },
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
            toggle.hasAttribute("hidden") shouldBe false
            toggle.getAttribute("aria-controls") shouldBe "chat-navigation-submenu-0"
            submenu.hasAttribute("hidden") shouldBe true
            submenu.querySelector("button#new-chat")?.textContent shouldBe "New chat"

            chatLink.dispatchClick()
            testCoroutineScheduler.runCurrent()
            navigated shouldBe listOf("chat")
            navigation.isGroupExpanded("chat-actions") shouldBe false

            toggle.dispatchClick()
            testCoroutineScheduler.runCurrent()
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

            navigation.setGroupExpanded("chat-actions", false)
            navigation.isGroupExpanded("chat-actions") shouldBe false
            toggle.getAttribute("aria-expanded") shouldBe "false"
            toggle.hasAttribute("hidden") shouldBe false
            submenu.hasAttribute("hidden") shouldBe true

            host.removeChild("root")
    }


    test("renders grouped links and custom controls in separate list groups") {
        runTest {
            val root = Div()
            val host = ComponentTestHost(this)
            host.addChild("root", root)
            val navigation = root.navigation(
                groups = listOf(
                    NavigationGroup(
                        items = listOf(NavigationItem("home", "Home", "#home")),
                        className = "main-links",
                    ),
                    NavigationGroup<String>(
                        ariaLabel = "Display settings",
                        className = "end-group",
                        content = { button(id = "theme-toggle") { +"Theme" } },
                    ),
                ),
                selectedKey = "home",
            )

            navigation.element.querySelectorAll(":scope > ul").length shouldBe 2
            navigation.element.querySelector("ul.main-links > li > a[href='#home']")
                ?.getAttribute("aria-current") shouldBe "page"
            navigation.element.querySelector("ul.end-group")?.getAttribute("aria-label") shouldBe "Display settings"
            navigation.element.querySelector("ul.end-group > li > button#theme-toggle")?.textContent shouldBe "Theme"

            host.removeChild("root")
        }
    }

    test("updates navigation groups and selection dynamically") {
        runTest {
            val root = Div()
            val host = ComponentTestHost(this)
            host.addChild("root", root)
            val navigated = mutableListOf<String>()
            val navigation = root.navigation(
                ariaLabel = "Admin navigation",
                groups = listOf(NavigationGroup(items = listOf(NavigationItem("providers", "Providers", "#providers")))),
                selectedKey = "providers",
                onNavigate = { key, _ -> navigated += key },
            )

            navigation.update(
                groups = listOf(
                    NavigationGroup(items = listOf(NavigationItem("providers", "Providers", "#providers"))),
                    NavigationGroup(
                        ariaLabel = "Selected provider",
                        items = listOf(NavigationItem("models", "Models", "#models")),
                    ),
                ),
                selectedKey = "models",
            )

            navigation.element.querySelectorAll(":scope > ul").length shouldBe 2
            navigation.element.querySelector("a[href='#models']")?.getAttribute("aria-current") shouldBe "page"
            navigation.element.querySelector("a[href='#models']")!!.dispatchClick()
            runCurrent()
            navigated shouldBe listOf("models")

            navigation.update(
                groups = listOf(NavigationGroup(items = listOf(NavigationItem("providers", "Providers", "#providers")))),
                selectedKey = "providers",
            )
            navigation.element.querySelector("a[href='#models']") shouldBe null
            navigation.element.querySelector("a[href='#providers']")?.getAttribute("aria-current") shouldBe "page"

            host.removeChild("root")
        }
    }

    test("requires distinct keys and accessible link content") {
        val root = Div()

        shouldThrow<IllegalArgumentException> {
            root.navigation(
                items = listOf(
                    NavigationItem("same", "Home", "#home"),
                    NavigationItem("same", "Admin", "#admin"),
                ),
            )
        }
        shouldThrow<IllegalArgumentException> {
            root.navigation(items = listOf(NavigationItem("home", " ", "#home")))
        }
        shouldThrow<IllegalArgumentException> {
            root.navigation(
                items = listOf(NavigationItem("home", "Home", "#home")),
                expandable = true,
                expansionLabel = " ",
            )
        }
        shouldThrow<IllegalArgumentException> {
            root.navigation(
                groups = listOf(
                    NavigationGroup(
                        items = listOf(NavigationItem("chat", "Chat", "#chat")),
                        content = { button { +"New chat" } },
                        expandable = true,
                        expansionLabel = "Chat actions",
                    ),
                ),
            )
        }
    }
})