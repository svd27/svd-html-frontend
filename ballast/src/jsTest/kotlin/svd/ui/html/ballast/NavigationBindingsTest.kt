@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import svd.ui.html.Application
import svd.ui.html.containers.Container
import svd.ui.html.containers.Div
import svd.ui.html.containers.Navigation
import svd.ui.html.containers.NavigationGroup
import svd.ui.html.containers.NavigationItem
import svd.ui.html.containers.navigation
import web.dom.ElementId
import web.dom.document
import web.events.Event

class NavigationBindingsTest : FunSpec({
    test("synchronizes the selected link and sends navigation inputs") {
        val viewModel = NavigationViewModel()
        lateinit var root: Container<*>
        lateinit var navigation: Navigation<String>
        val host = mountApplication {
            root = this
            navigation = this.navigation(
                ariaLabel = "Application",
                items = listOf(
                    NavigationItem("home", "Home", "#home"),
                    NavigationItem("admin", "Admin", "#admin"),
                ),
                selectedKey = "home",
            )
            navigation.bindTo(
                viewModel = viewModel,
                selectedKey = { it.screen },
                input = { NavigationInput.ChangeScreen(it) },
            )
        }
        awaitBrowserEventLoop()

        navigation.selectedKey shouldBe "home"

        val clickEvent = cancelableClickEvent()
        navigation.element.querySelector("a[href='#admin']")!!.dispatchEvent(clickEvent)
        awaitBrowserEventLoop()

        clickEvent.defaultPrevented shouldBe true
        viewModel.state.value.screen shouldBe "admin"
        navigation.selectedKey shouldBe "admin"
        navigation.element.querySelector("a[href='#admin']")?.getAttribute("aria-current") shouldBe "page"

        root.element.removeChild(navigation.element)
        awaitBrowserEventLoop()
        document.body.removeChild(host.element)
    }

    test("updates navigation groups from state while retaining navigation inputs") {
        val viewModel = NavigationViewModel()
        lateinit var root: Container<*>
        lateinit var navigation: Navigation<String>
        val host = mountApplication {
            root = this
            navigation = this.navigation(
                ariaLabel = "Application",
                items = listOf(NavigationItem("home", "Home", "#home")),
                selectedKey = "home",
            )
            navigation.bindTo(
                viewModel = viewModel,
                selectedKey = { it.screen },
                input = { NavigationInput.ChangeScreen(it) },
                groups = { state ->
                    buildList {
                        add(NavigationGroup(items = listOf(NavigationItem("home", "Home", "#home"))))
                        if (state.hasProvider) {
                            add(
                                NavigationGroup(
                                    ariaLabel = "Selected provider",
                                    items = listOf(NavigationItem("models", "Models", "#models")),
                                ),
                            )
                        }
                    }
                },
            )
        }
        awaitBrowserEventLoop()

        navigation.element.querySelector("a[href='#models']") shouldBe null

        viewModel.send(NavigationInput.SelectProvider(true))
        awaitBrowserEventLoop()

        navigation.element.querySelector("a[href='#models']")?.textContent shouldBe "Models"
        val clickEvent = cancelableClickEvent()
        navigation.element.querySelector("a[href='#models']")!!.dispatchEvent(clickEvent)
        awaitBrowserEventLoop()

        clickEvent.defaultPrevented shouldBe true
        viewModel.state.value.screen shouldBe "models"
        navigation.element.querySelector("a[href='#models']")?.getAttribute("aria-current") shouldBe "page"

        viewModel.send(NavigationInput.SelectProvider(false))
        awaitBrowserEventLoop()

        navigation.element.querySelector("a[href='#models']") shouldBe null

        root.element.removeChild(navigation.element)
        awaitBrowserEventLoop()
        document.body.removeChild(host.element)
    }
})

private data class NavigationState(val screen: String = "home", val hasProvider: Boolean = false)

private sealed interface NavigationInput {
    data class ChangeScreen(val screen: String) : NavigationInput
    data class SelectProvider(val selected: Boolean) : NavigationInput
}

private class NavigationViewModel : BallastViewModel<NavigationInput, Unit, NavigationState> {
    val state = MutableStateFlow(NavigationState())
    private val inputChannel = Channel<Unit>(Channel.UNLIMITED)

    override fun observeStates(): StateFlow<NavigationState> = state

    override fun trySend(element: NavigationInput) = inputChannel.trySend(Unit).also {
        updateState(element)
    }

    override suspend fun send(element: NavigationInput) {
        updateState(element)
    }

    override suspend fun sendAndAwaitCompletion(element: NavigationInput) = send(element)

    override fun close() {
        inputChannel.close()
    }

    private fun updateState(input: NavigationInput) {
        state.value = when (input) {
            is NavigationInput.ChangeScreen -> state.value.copy(screen = input.screen)
            is NavigationInput.SelectProvider -> state.value.copy(hasProvider = input.selected)
        }
    }
}

private var nextHostId = 0

private fun mountApplication(init: suspend Container<*>.() -> Unit): Div {
    val id = "navigation-bindings-test-${nextHostId++}"
    val host = Div()
    host.element.id = ElementId(id)
    document.body.appendChild(host.element)
    Application(id, init)
    return host
}

private suspend fun awaitBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}

private fun cancelableClickEvent(): Event = js("new Event('click', { cancelable: true })")