@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import svd.ui.html.Application
import svd.ui.html.containers.*
import web.dom.ElementId
import web.dom.document
import web.events.Event
import web.events.EventType
import web.html.HTMLOptionElement

class ContainerBindingsTest : FunSpec({
    val changeEventType = "change".toJsString().unsafeCast<EventType<Event>>()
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

    test("sibling state bindings render independently without replacing static siblings") {
        val firstViewModel = TestViewModel()
        val secondViewModel = TestViewModel()
        lateinit var root: Container<*>
        lateinit var firstRegion: Div
        lateinit var secondRegion: Div
        val host = mountApplication {
            root = this
            div(id = "static-before") { +"before" }
            bind(firstViewModel) { state ->
                firstRegion = div(id = "shared-region") { +state.value }
            }
            bind(secondViewModel) { state ->
                secondRegion = div(id = "shared-region") { +state.value }
            }
            div(id = "static-after") { +"after" }
        }
        awaitBrowserEventLoop()

        firstViewModel.send(TestInput.SetValue("first updated"))
        awaitBrowserEventLoop()
        secondViewModel.send(TestInput.SetValue("second updated"))
        awaitBrowserEventLoop()

        root.element.children.length shouldBe 4
        root.element.children.item(0)?.getAttribute("data-svd-id") shouldBe "static-before"
        root.element.children.item(1)?.getAttribute("data-svd-id") shouldBe "shared-region"
        root.element.children.item(2)?.getAttribute("data-svd-id") shouldBe "shared-region"
        firstRegion.id shouldBe "shared-region"
        secondRegion.id shouldBe "shared-region"
        root.element.children.item(3)?.getAttribute("data-svd-id") shouldBe "static-after"
        firstRegion.element.textContent shouldBe "first updated"
        secondRegion.element.textContent shouldBe "second updated"

        document.body.removeChild(host.element)
    }

    test("nested ViewModel bindings refresh with the current state when the parent rerenders") {
        val parentViewModel = TestViewModel()
        val nestedViewModel = TestViewModel()
        val firstNestedValues = mutableListOf<String>()
        val secondNestedValues = mutableListOf<String>()
        val host = mountApplication {
            bind(parentViewModel) {
                div(id = "nested-bind-owner") {
                    bind(nestedViewModel) { state -> firstNestedValues += state.value }
                    bind(nestedViewModel) { state -> secondNestedValues += state.value }
                }
            }
        }
        awaitBrowserEventLoop()
        firstNestedValues shouldContainExactly listOf("initial")
        secondNestedValues shouldContainExactly listOf("initial")

        parentViewModel.send(TestInput.SetOtherValue("parent updated"))
        awaitBrowserEventLoop()
        firstNestedValues shouldContainExactly listOf("initial", "initial")
        secondNestedValues shouldContainExactly listOf("initial", "initial")

        nestedViewModel.send(TestInput.SetValue("nested updated"))
        awaitBrowserEventLoop()
        firstNestedValues shouldContainExactly listOf("initial", "initial", "nested updated")
        secondNestedValues shouldContainExactly listOf("initial", "initial", "nested updated")

        document.body.removeChild(host.element)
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

    test("refreshes selectors and callbacks without overwriting an active edit") {
        val viewModel = TestViewModel()
        lateinit var root: Container<*>
        lateinit var input: TextInput
        var selectOtherValue = false
        val host = mountApplication { root = this }
        awaitBrowserEventLoop()

        fun renderBinding() {
            root.renderBindingPass {
                input = root.textInput(id = "field") {}
                input.bindTo(
                    viewModel = viewModel,
                    value = { state -> if (selectOtherValue) state.otherValue else state.value },
                    onChange = { value ->
                        if (selectOtherValue) TestInput.SetOtherValue(value) else TestInput.SetValue(value)
                    }
                )
            }
        }

        renderBinding()
        awaitBrowserEventLoop()
        input.value shouldBe "initial"

        selectOtherValue = true
        renderBinding()
        awaitBrowserEventLoop()
        input.value shouldBe "other initial"

        input.value = "draft"
        input.element.dispatchEvent(Event(inputEventType))
        awaitBrowserEventLoop()
        viewModel.send(TestInput.SetValue("unrelated state update"))
        awaitBrowserEventLoop()
        input.value shouldBe "draft"

        input.element.dispatchEvent(Event(changeEventType))
        awaitBrowserEventLoop()
        input.value shouldBe "draft"
        viewModel.handledInputs.toList() shouldContainExactly listOf(
            TestInput.SetValue("unrelated state update"),
            TestInput.SetOtherValue("draft")
        )
        removeManagedChild(root, input, host)
    }

    test("an edit made while a committed input is processing is preserved") {
        val viewModel = TestViewModel()
        val pending = CompletableDeferred<Unit>()
        viewModel.inputGate = pending
        lateinit var root: Container<*>
        lateinit var input: TextInput
        val host = mountApplication {
            root = this
            input = textInput {}
        }
        awaitBrowserEventLoop()
        input.bindTo(viewModel, { it.value }, { TestInput.SetValue(it) })
        awaitBrowserEventLoop()

        input.value = "first edit"
        input.element.dispatchEvent(Event(inputEventType))
        input.element.dispatchEvent(Event(changeEventType))
        awaitBrowserEventLoop()
        input.value = "new draft"
        input.element.dispatchEvent(Event(inputEventType))
        pending.complete(Unit)
        awaitBrowserEventLoop()

        viewModel.handledInputs shouldContainExactly listOf(TestInput.SetValue("first edit"))
        input.value shouldBe "new draft"
        removeManagedChild(root, input, host)
        viewModel.close()
    }

    test("a changed viewmodel replaces the state subscription and input target") {
        val firstViewModel = TestViewModel()
        val secondViewModel = TestViewModel()
        secondViewModel.send(TestInput.SetValue("second source"))
        lateinit var root: Container<*>
        lateinit var input: TextInput
        var source = firstViewModel
        val host = mountApplication { root = this }
        awaitBrowserEventLoop()

        fun renderBinding() {
            root.renderBindingPass {
                input = root.textInput(id = "field") {}
                input.bindTo(source, { it.value }, { TestInput.SetValue(it) })
            }
        }

        renderBinding()
        awaitBrowserEventLoop()
        input.value shouldBe "initial"

        source = secondViewModel
        renderBinding()
        awaitBrowserEventLoop()
        input.value shouldBe "second source"

        firstViewModel.send(TestInput.SetValue("stale source"))
        awaitBrowserEventLoop()
        firstViewModel.handledInputs shouldContainExactly listOf(TestInput.SetValue("stale source"))
        input.value shouldBe "second source"

        input.value = "submitted to second"
        input.element.dispatchEvent(Event(changeEventType))
        awaitBrowserEventLoop()
        firstViewModel.handledInputs shouldContainExactly listOf(TestInput.SetValue("stale source"))
        secondViewModel.handledInputs shouldContainExactly listOf(
            TestInput.SetValue("second source"),
            TestInput.SetValue("submitted to second")
        )
        removeManagedChild(root, input, host)
    }

    test("select can omit the current state separately for each collector") {
        val viewModel = TestViewModel()
        val first = mutableListOf<String>()
        val second = mutableListOf<String>()
        lateinit var root: Container<*>
        lateinit var container: Div
        val host = mountApplication {
            root = this
            container = div {}
        }
        awaitBrowserEventLoop()

        container.bindValues(viewModel.select(emitInitialState = false) { it.value }) { first += it }
        awaitBrowserEventLoop()
        viewModel.send(TestInput.SetValue("first update"))
        awaitBrowserEventLoop()
        first shouldContainExactly listOf("first update")

        container.bindValues(viewModel.select(emitInitialState = false) { it.value }) { second += it }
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
        input.element.dispatchEvent(Event(changeEventType))
        input.value = "second"
        input.element.dispatchEvent(Event(changeEventType))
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

    test("sends committed changes only and captures rapid values from every value control") {
        val viewModel = TestViewModel()
        lateinit var root: Container<*>
        lateinit var input: TextInput
        lateinit var select: Select
        lateinit var textArea: TextArea
        val host = mountApplication {
            root = this
            input = textInput {}
            select = this.select {}
            listOf("one", "two").forEach { value ->
                val option = document.createElement("option").unsafeCast<HTMLOptionElement>()
                option.value = value
                option.textContent = value
                select.element.appendChild(option)
            }
            textArea = this.textArea {}
        }
        awaitBrowserEventLoop()

        input.bindTo(viewModel, emitInitialState = false, value = { it.value }, onChange = { TestInput.SetValue(it) })
        select.bindTo(viewModel, emitInitialState = false, value = { it.value }, onChange = { TestInput.SetValue(it) })
        textArea.bindTo(viewModel, emitInitialState = false, value = { it.value }, onChange = { TestInput.SetValue(it) })
        awaitBrowserEventLoop()

        input.value = "live input"
        input.element.dispatchEvent(Event(inputEventType))
        awaitBrowserEventLoop()
        viewModel.handledInputs shouldBe emptyList()

        input.value = "first"
        input.element.dispatchEvent(Event(changeEventType))
        input.value = "second"
        input.element.dispatchEvent(Event(changeEventType))
        select.value = "one"
        select.element.dispatchEvent(Event(changeEventType))
        select.value = "two"
        select.element.dispatchEvent(Event(changeEventType))
        textArea.value = "three"
        textArea.element.dispatchEvent(Event(changeEventType))
        textArea.value = "four"
        textArea.element.dispatchEvent(Event(changeEventType))
        awaitBrowserEventLoop()

        viewModel.handledInputs.toList() shouldContainExactly listOf(
            TestInput.SetValue("first"),
            TestInput.SetValue("second"),
            TestInput.SetValue("one"),
            TestInput.SetValue("two"),
            TestInput.SetValue("three"),
            TestInput.SetValue("four")
        )
        root.element.removeChild(input.element)
        root.element.removeChild(select.element)
        root.element.removeChild(textArea.element)
        awaitBrowserEventLoop()
        document.body.removeChild(host.element)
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
        input.element.dispatchEvent(Event(changeEventType))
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

    test("state wrapper fields can be reused across inputs and keep state authoritative") {
        val viewModel = TestViewModel()
        val fields = TestStateWrapper(viewModel)
        lateinit var root: Container<*>
        lateinit var first: TextInput
        lateinit var mirror: TextInput
        lateinit var second: TextInput
        val host = mountApplication {
            root = this
            first = textInput {}
            mirror = textInput {}
            second = textInput {}
        }
        awaitBrowserEventLoop()

        first.bindTo(fields.value)
        mirror.bindTo(fields.value)
        second.bindTo(fields.otherValue)
        awaitBrowserEventLoop()

        first.value shouldBe "initial"
        mirror.value shouldBe "initial"
        second.value shouldBe "other initial"

        first.value = "updated"
        first.element.dispatchEvent(Event(changeEventType))
        awaitBrowserEventLoop()

        first.value shouldBe "updated"
        mirror.value shouldBe "updated"
        second.value shouldBe "other initial"
        viewModel.handledInputs.toList() shouldContainExactly listOf(TestInput.SetValue("updated"))

        second.value = "other updated"
        second.element.dispatchEvent(Event(changeEventType))
        awaitBrowserEventLoop()

        first.value shouldBe "updated"
        mirror.value shouldBe "updated"
        second.value shouldBe "other updated"
        viewModel.handledInputs.toList() shouldContainExactly listOf(
            TestInput.SetValue("updated"),
            TestInput.SetOtherValue("other updated")
        )

        root.element.removeChild(first.element)
        awaitBrowserEventLoop()
        first.value = "ignored after removal"
        first.element.dispatchEvent(Event(changeEventType))
        awaitBrowserEventLoop()
        viewModel.handledInputs.size shouldBe 2
        removeManagedChild(root, mirror, host)
    }

    test("state wrapper field can skip initial state and receive later changes") {
        val viewModel = TestViewModel()
        val fields = TestStateWrapper(viewModel)
        lateinit var root: Container<*>
        lateinit var input: TextInput
        val host = mountApplication {
            root = this
            input = textInput {}
        }
        awaitBrowserEventLoop()
        input.value = "before binding"

        input.bindTo(fields.value, emitInitialState = false)
        awaitBrowserEventLoop()
        input.value shouldBe "before binding"

        viewModel.send(TestInput.SetValue("updated"))
        awaitBrowserEventLoop()
        input.value shouldBe "updated"
        removeManagedChild(root, input, host)
    }
})

private data class TestState(
    val value: String,
    val items: List<TestItem> = emptyList(),
    val otherValue: String = "other initial"
)
private data class TestItem(val id: Int, val name: String)

private sealed interface TestInput {
    data class SetValue(val value: String) : TestInput
    data class SetItems(val items: List<TestItem>) : TestInput
    data class SetOtherValue(val value: String) : TestInput
}

private sealed interface TestEvent {
    data class ValueChanged(val value: String) : TestEvent
    data object Ignored : TestEvent
}

private class TestViewModel : BallastViewModel<TestInput, TestEvent, TestState> {
    private val state = MutableStateFlow(TestState("initial"))
    private val unusedInputChannel = Channel<Unit>(Channel.UNLIMITED)
    val handledInputs = mutableListOf<TestInput>()
    var inputGate: CompletableDeferred<Unit>? = null

    override fun observeStates(): StateFlow<TestState> = state.asStateFlow()

    override fun trySend(element: TestInput) = unusedInputChannel.trySend(Unit)

    override suspend fun send(element: TestInput) {
        handledInputs += element
        when (element) {
            is TestInput.SetValue -> state.value = state.value.copy(value = element.value)
            is TestInput.SetItems -> state.value = state.value.copy(items = element.items)
            is TestInput.SetOtherValue -> state.value = state.value.copy(otherValue = element.value)
        }
    }

    override suspend fun sendAndAwaitCompletion(element: TestInput) {
        inputGate?.await()
        send(element)
    }

    override fun close() {
        unusedInputChannel.close()
    }
}

private class TestStateWrapper(
    override val viewModel: TestViewModel
) : StateWrapper<TestInput, TestEvent, TestState> {
    val value = field(
        value = { it.value },
        onChange = { TestInput.SetValue(it) }
    )
    val otherValue = field(
        value = { it.otherValue },
        onChange = { TestInput.SetOtherValue(it) }
    )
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