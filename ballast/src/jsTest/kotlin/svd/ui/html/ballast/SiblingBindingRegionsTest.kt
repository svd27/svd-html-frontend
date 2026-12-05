@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import svd.ui.html.Application
import svd.ui.html.containers.Container
import svd.ui.html.containers.Div
import svd.ui.html.containers.TextInput
import svd.ui.html.containers.addClass
import svd.ui.html.containers.div
import svd.ui.html.containers.textInput
import web.dom.ElementId
import web.dom.document

class SiblingBindingRegionsTest : FunSpec({
    test("sibling bindings on one container keep DOM identity and focus while either side changes") {
        val navViewModel = FakeViewModel<NavState, NavInput>(NavState()) { state, input ->
            when (input) {
                is NavInput.Add -> state.copy(items = state.items + input.item)
            }
        }
        val detailViewModel = FakeViewModel<DetailState, DetailInput>(DetailState()) { state, input ->
            when (input) {
                is DetailInput.Edit -> state.copy(note = input.note)
                DetailInput.Bump -> state.copy(version = state.version + 1)
            }
        }
        lateinit var root: Container<*>
        lateinit var bound: Div
        lateinit var navDiv: Div
        lateinit var detailDiv: Div
        lateinit var detailInput: TextInput
        val host = mountApplication {
            root = this
            bound = div("bound-root") {}
            bound.bind(navViewModel) { navState ->
                navDiv = div("nav") {
                    navState.items.forEach { item ->
                        div("nav-$item") { +item }
                    }
                }
            }
            bound.bind(detailViewModel) { detailState ->
                detailDiv = div("detail") {
                    div("detail-note") { +"Note: ${detailState.note}" }
                    detailInput = textInput("detail-input") {}
                }
            }
        }
        awaitBrowserEventLoop()

        val initialNav = navDiv
        val initialDetail = detailDiv
        val initialInput = detailInput
        navDiv.element.textContent shouldBe "one"
        detailDiv.element.textContent shouldBe "Note: "

        detailInput.element.focus()
        document.activeElement shouldBe detailInput.element

        // Change the navigation side; the detail region must not be touched at all.
        navViewModel.trySend(NavInput.Add("two"))
        awaitBrowserEventLoop()

        navDiv shouldBeSameInstanceAs initialNav
        navDiv.element.textContent shouldBe "onetwo"
        detailDiv shouldBeSameInstanceAs initialDetail
        document.activeElement shouldBe initialInput.element

        // Re-render the detail region without changing its rendered content;
        // reconciliation must not move nodes, so focus survives.
        detailViewModel.trySend(DetailInput.Bump)
        awaitBrowserEventLoop()

        detailDiv shouldBeSameInstanceAs initialDetail
        detailInput shouldBeSameInstanceAs initialInput
        document.activeElement shouldBe initialInput.element

        // Change rendered detail content; the navigation region stays untouched.
        detailViewModel.trySend(DetailInput.Edit("hello"))
        awaitBrowserEventLoop()

        detailDiv shouldBeSameInstanceAs initialDetail
        detailDiv.element.textContent shouldBe "Note: hello"
        document.activeElement shouldBe initialInput.element
        navDiv shouldBeSameInstanceAs initialNav
        navDiv.element.textContent shouldBe "onetwo"

        root.element.removeChild(bound.element)
        awaitBrowserEventLoop()
        document.body.removeChild(host.element)
    }

    test("a conditionally rendered nested binding cleans up only its own region") {
        val parentViewModel = FakeViewModel<ParentState, ParentInput>(ParentState()) { state, input ->
            when (input) {
                is ParentInput.ShowDetail -> state.copy(showDetail = input.show)
            }
        }
        val detailViewModel = FakeViewModel<DetailState, DetailInput>(DetailState()) { state, input ->
            when (input) {
                is DetailInput.Edit -> state.copy(note = input.note)
                DetailInput.Bump -> state.copy(version = state.version + 1)
            }
        }
        lateinit var root: Container<*>
        lateinit var bound: Div
        lateinit var navDiv: Div
        val host = mountApplication {
            root = this
            bound = div("bound-root") {}
            bound.bind(parentViewModel) { parentState ->
                navDiv = div("nav") { +"navigation" }
                if (parentState.showDetail) {
                    bind(detailViewModel) { detailState ->
                        div("detail") {
                            addClass("bound-detail")
                            +"Detail ${detailState.note}"
                        }
                    }
                }
            }
        }
        awaitBrowserEventLoop()

        val initialNav = navDiv
        root.element.querySelectorAll(".bound-detail").length shouldBe 1

        parentViewModel.trySend(ParentInput.ShowDetail(false))
        awaitBrowserEventLoop()

        root.element.querySelectorAll(".bound-detail").length shouldBe 0
        navDiv shouldBeSameInstanceAs initialNav

        parentViewModel.trySend(ParentInput.ShowDetail(true))
        awaitBrowserEventLoop()

        root.element.querySelectorAll(".bound-detail").length shouldBe 1
        navDiv shouldBeSameInstanceAs initialNav

        parentViewModel.trySend(ParentInput.ShowDetail(false))
        awaitBrowserEventLoop()
        parentViewModel.trySend(ParentInput.ShowDetail(true))
        awaitBrowserEventLoop()

        root.element.querySelectorAll(".bound-detail").length shouldBe 1
        navDiv shouldBeSameInstanceAs initialNav

        root.element.removeChild(bound.element)
        awaitBrowserEventLoop()
        document.body.removeChild(host.element)
    }
})

private data class NavState(val items: List<String> = listOf("one"))

private sealed interface NavInput {
    data class Add(val item: String) : NavInput
}

private data class DetailState(val note: String = "", val version: Int = 0)

private sealed interface DetailInput {
    data class Edit(val note: String) : DetailInput
    data object Bump : DetailInput
}

private data class ParentState(val showDetail: Boolean = true)

private sealed interface ParentInput {
    data class ShowDetail(val show: Boolean) : ParentInput
}

private class FakeViewModel<S : Any, I : Any>(
    initialState: S,
    private val reduce: (S, I) -> S
) : BallastViewModel<I, Unit, S> {
    val state = MutableStateFlow(initialState)
    private val inputChannel = Channel<Unit>(Channel.UNLIMITED)

    override fun observeStates(): StateFlow<S> = state

    override fun trySend(element: I) = inputChannel.trySend(Unit).also {
        state.value = reduce(state.value, element)
    }

    override suspend fun send(element: I) {
        state.value = reduce(state.value, element)
    }

    override suspend fun sendAndAwaitCompletion(element: I) = send(element)

    override fun close() {
        inputChannel.close()
    }
}

private var nextHostId = 0

private fun mountApplication(init: suspend Container<*>.() -> Unit): Div {
    val id = "sibling-bindings-test-${nextHostId++}"
    val host = Div()
    host.element.id = ElementId(id)
    document.body.appendChild(host.element)
    Application(id, init)
    return host
}

private suspend fun awaitBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}
