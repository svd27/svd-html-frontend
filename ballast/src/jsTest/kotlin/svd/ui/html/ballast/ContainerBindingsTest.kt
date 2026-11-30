@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import svd.ui.html.Application
import svd.ui.html.containers.Container
import svd.ui.html.containers.Div
import svd.ui.html.containers.bindItems
import svd.ui.html.containers.div
import svd.ui.html.containers.TextInput
import svd.ui.html.containers.textInput
import web.dom.ElementId
import web.dom.document
import web.events.Event
import web.events.EventType

class ContainerBindingsTest : FunSpec({
    val inputEventType = "input".toJsString().unsafeCast<EventType<Event>>()

    test("renders initial and subsequent state") {
        val viewModel = TestViewModel()
        viewModel.send(TestInput.SetValue("before binding"))
        val rendered = mutableListOf<String>()
        lateinit var root: Container<*>
        lateinit var container: Div
        val host = mountApplication {
            root = this
            container = div {}
        }
        awaitBrowserEventLoop()

        container.bind(viewModel) { state ->
            rendered += state.value
            element.textContent = state.value
        }
        awaitBrowserEventLoop()

        container.element.textContent shouldBe "before binding"
        rendered shouldContainExactly listOf("before binding")

        viewModel.send(TestInput.SetValue("updated"))
        awaitBrowserEventLoop()

        container.element.textContent shouldBe "updated"
        rendered shouldContainExactly listOf("before binding", "updated")
        removeManagedChild(root, container, host)
    }

    test("can omit the current state when binding and still render later updates") {
        val viewModel = TestViewModel()
        viewModel.send(TestInput.SetValue("before binding"))
        val rendered = mutableListOf<String>()
        lateinit var root: Container<*>
        lateinit var container: Div
        val host = mountApplication {
            root = this
            container = div {}
        }
        awaitBrowserEventLoop()

        container.bind(viewModel, emitInitialState = false) { state -> rendered += state.value }
        awaitBrowserEventLoop()
        rendered shouldBe emptyList()

        viewModel.send(TestInput.SetValue("updated"))
        awaitBrowserEventLoop()
        rendered shouldContainExactly listOf("updated")
        removeManagedChild(root, container, host)

        viewModel.send(TestInput.SetValue("after removal"))
        awaitBrowserEventLoop()
        rendered shouldContainExactly listOf("updated")
    }

    test("state based value bindings can omit the current state") {
        val viewModel = TestViewModel()
        lateinit var root: Container<*>
        lateinit var initialInput: TextInput
        lateinit var deferredInput: TextInput
        val host = mountApplication {
            root = this
            initialInput = textInput {}
            deferredInput = textInput {}
        }
        awaitBrowserEventLoop()
        initialInput.value = "original"
        deferredInput.value = "original"

        initialInput.bindTo(viewModel, { it.value }, { TestInput.SetValue(it) })
        deferredInput.bindTo(
            viewModel = viewModel,
            emitInitialState = false,
            value = { it.value },
            onChange = { TestInput.SetValue(it) }
        )
        awaitBrowserEventLoop()
        initialInput.value shouldBe "initial"
        deferredInput.value shouldBe "original"
        viewModel.handledInputs shouldBe emptyList()

        viewModel.send(TestInput.SetValue("updated"))
        awaitBrowserEventLoop()
        initialInput.value shouldBe "updated"
        deferredInput.value shouldBe "updated"
        root.element.removeChild(initialInput.element)
        removeManagedChild(root, deferredInput, host)
    }

    test("select can omit the current state separately for each collector") {
        val viewModel = TestViewModel()
        val selected = viewModel.select(emitInitialState = false) { it.value }
        val first = mutableListOf<String>()
        val second = mutableListOf<String>()
        lateinit var root: Container<*>
        lateinit var container: Div
        val host = mountApplication {
            root = this
            container = div {}
        }
        awaitBrowserEventLoop()

        container.bindValues(selected) { first += it }
        awaitBrowserEventLoop()
        viewModel.send(TestInput.SetValue("first update"))
        awaitBrowserEventLoop()
        first shouldContainExactly listOf("first update")

        container.bindValues(selected) { second += it }
        awaitBrowserEventLoop()
        second shouldBe emptyList()
        viewModel.send(TestInput.SetValue("second update"))
        awaitBrowserEventLoop()
        first shouldContainExactly listOf("first update", "second update")
        second shouldContainExactly listOf("second update")
        removeManagedChild(root, container, host)
    }

    test("sends ordered inputs and applies only selected events") {
        val viewModel = TestViewModel()
        val events = MutableSharedFlow<TestEvent>(extraBufferCapacity = 1)
        lateinit var root: Container<*>
        lateinit var input: TextInput
        val host = mountApplication {
            root = this
            input = textInput {}
        }
        awaitBrowserEventLoop()

        input.bindTo(
            viewModel = viewModel,
            events = events,
            input = { value -> TestInput.SetValue(value) },
            valueFromEvent = { event ->
                when (event) {
                    is TestEvent.ValueChanged -> event.value
                    TestEvent.Ignored -> null
                }
            }
        )
        awaitBrowserEventLoop()

        events.emit(TestEvent.ValueChanged("from event"))
        awaitBrowserEventLoop()
        input.value shouldBe "from event"
        viewModel.handledInputs shouldBe emptyList()

        input.value = "first"
        input.element.dispatchEvent(Event(inputEventType))
        input.value = "second"
        input.element.dispatchEvent(Event(inputEventType))
        awaitBrowserEventLoop()
        viewModel.handledInputs.toList() shouldContainExactly listOf(
            TestInput.SetValue("first"),
            TestInput.SetValue("second")
        )

        events.emit(TestEvent.Ignored)
        awaitBrowserEventLoop()
        input.value shouldBe "second"
        viewModel.handledInputs.size shouldBe 2
        removeManagedChild(root, input, host)
    }

    test("stops sending and applying events after managed child removal") {
        val viewModel = TestViewModel()
        val events = MutableSharedFlow<TestEvent>(extraBufferCapacity = 1)
        lateinit var root: Container<*>
        lateinit var input: TextInput
        val host = mountApplication {
            root = this
            input = textInput {}
        }
        awaitBrowserEventLoop()

        input.bindTo(
            viewModel = viewModel,
            events = events,
            input = { value -> TestInput.SetValue(value) },
            valueFromEvent = { event -> (event as? TestEvent.ValueChanged)?.value }
        )
        awaitBrowserEventLoop()

        root.element.removeChild(input.element)
        awaitBrowserEventLoop()

        events.emit(TestEvent.ValueChanged("after removal"))
        input.value = "ignored input"
        input.element.dispatchEvent(Event(inputEventType))
        awaitBrowserEventLoop()

        input.value shouldBe "ignored input"
        viewModel.handledInputs shouldBe emptyList()
        document.body.removeChild(host.element)
    }

    test("select exposes scalar and collection state flows to core bindings") {
        val viewModel = TestViewModel()
        lateinit var root: Container<*>
        lateinit var container: Div
        val host = mountApplication {
            root = this
            container = div {}
        }
        awaitBrowserEventLoop()

        val scalar = container.div {}
        scalar.bindValues(viewModel.select { it.value }) { scalar.element.textContent = it }
        val wrappers = mutableListOf<Div>()
        container.bindItems(
            items = viewModel.select { it.items },
            key = { it.id },
            wrap = { Div().also(wrappers::add) }
        ) { item ->
            div(id = "name") { +item.name }
        }
        awaitBrowserEventLoop()

        scalar.element.textContent shouldBe "initial"
        wrappers shouldBe emptyList()
        viewModel.send(TestInput.SetItems(listOf(TestItem(1, "one"), TestItem(2, "two"))))
        viewModel.send(TestInput.SetValue("updated"))
        awaitBrowserEventLoop()

        scalar.element.textContent shouldBe "updated"
        wrappers.map { it.element.textContent } shouldContainExactly listOf("one", "two")
        removeManagedChild(root, container, host)
    }
})

private data class TestState(val value: String, val items: List<TestItem> = emptyList())
private data class TestItem(val id: Int, val name: String)

private sealed interface TestInput {
    data class SetValue(val value: String) : TestInput
    data class SetItems(val items: List<TestItem>) : TestInput
}

private sealed interface TestEvent {
    data class ValueChanged(val value: String) : TestEvent
    data object Ignored : TestEvent
}

private class TestViewModel : BallastViewModel<TestInput, TestEvent, TestState> {
    private val state = MutableStateFlow(TestState("initial"))
    private val unusedInputChannel = Channel<Unit>(Channel.UNLIMITED)
    val handledInputs = mutableListOf<TestInput>()

    override fun observeStates(): StateFlow<TestState> = state

    override fun trySend(element: TestInput) = unusedInputChannel.trySend(Unit)

    override suspend fun send(element: TestInput) {
        handledInputs += element
        when (element) {
            is TestInput.SetValue -> state.value = state.value.copy(value = element.value)
            is TestInput.SetItems -> state.value = state.value.copy(items = element.items)
        }
    }

    override suspend fun sendAndAwaitCompletion(element: TestInput) = send(element)

    override fun close() {
        unusedInputChannel.close()
    }
}

private var nextApplicationId = 0

private fun mountApplication(init: suspend Container<*>.() -> Unit): Div {
    val id = "container-bindings-test-${nextApplicationId++}"
    val host = Div()
    host.element.id = ElementId(id)
    document.body.appendChild(host.element)
    Application(id, init)
    return host
}

private suspend fun awaitBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}

private suspend fun removeManagedChild(root: Container<*>, child: Container<*>, host: Div) {
    root.element.removeChild(child.element)
    awaitBrowserEventLoop()
    document.body.removeChild(host.element)
}