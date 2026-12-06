@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import svd.ui.html.nearestCoroutineScope
import web.events.Event
import web.html.HTMLElement

class BindingGuardTest : FunSpec({
    test("bindValues refreshes the applier when the same flow is installed twice on one container") {
        runTest {
            val root = Div(id = "binding-root")
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val values = MutableStateFlow("a")
            val first = mutableListOf<String>()
            val second = mutableListOf<String>()

            root.bindValues(values) { first += it }
            root.bindValues(values) { second += it }
            runCurrent()
            values.value = "b"
            runCurrent()

            first shouldBe emptyList()
            second shouldContainExactly listOf("a", "b")
            root.dispose()
        }
    }

    test("bindValues allows the same flow on different containers and distinct flows on one container") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val first = root.div {}
            val second = root.div {}
            val values = MutableStateFlow("a")

            first.bindValues(values) {}
            second.bindValues(values) {}
            first.bindValues(values.map { it }) {}
            root.dispose()
        }
    }

    test("one flow can drive several aspects of one control through distinct roles") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val values = MutableStateFlow("a")

            root.bindValues(values) { element.setAttribute("data-a", it) }
            root.bindValues(values, role = "b") { element.setAttribute("data-b", it) }
            root.bindValues(values, role = "c") { element.setAttribute("data-c", it) }
            runCurrent()

            root.element.getAttribute("data-a") shouldBe "a"
            root.element.getAttribute("data-b") shouldBe "a"
            root.element.getAttribute("data-c") shouldBe "a"
            root.dispose()
        }
    }

    test("bindValues installed inside a render pass is refreshed by a later pass instead of stacking collectors") {
        runTest {
            val root = Div(id = "render-root")
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val values = MutableStateFlow("a")
            val seen = mutableListOf<String>()

            root.renderBindingPass { root.bindValues(values) { seen += "first:$it" } }
            runCurrent()
            root.renderBindingPass { root.bindValues(values) { seen += "second:$it" } }
            runCurrent()
            values.value = "b"
            runCurrent()

            seen shouldContainExactly listOf("first:a", "second:b")
            root.dispose()
        }
    }

    test("bindValues installed inside an item render block binds each item") {
        runTest {
            val errors = mutableListOf<Throwable>()
            val root = Div()
            root.provideCoroutineScope(
                CoroutineScope(coroutineContext + CoroutineExceptionHandler { _, error -> errors += error })
            )
            val items = MutableStateFlow(listOf("one"))

            root.bindItems(items, key = { it }, wrap = { Div() }) { item ->
                bindValues(MutableStateFlow(item)) { element.textContent = it }
            }
            runCurrent()

            errors shouldBe emptyList()
            elementTexts(root) shouldContainExactly listOf("one")

            items.value = listOf("one", "two")
            runCurrent()

            errors shouldBe emptyList()
            elementTexts(root) shouldContainExactly listOf("one", "two")
            root.dispose()
        }
    }

    test("bindItems throws when the same flow is installed twice on one container") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val items = MutableStateFlow(listOf("one"))

            root.bindItems(items, key = { it }, wrap = { Div() }) { +it }
            shouldThrow<IllegalStateException> {
                root.bindItems(items, key = { it }, wrap = { Div() }) { +it }
            }
            root.dispose()
        }
    }

    test("re-installing bindItems with the same flow inside a render pass throws") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val items = MutableStateFlow(listOf("one"))

            root.renderBindingPass {
                root.bindItems(items, key = { it }, wrap = { Div() }) { +it }
            }
            runCurrent()
            elementTexts(root) shouldContainExactly listOf("one")

            shouldThrow<IllegalStateException> {
                root.renderBindingPass {
                    root.bindItems(items, key = { it }, wrap = { Div() }) { +it }
                }
            }
            root.dispose()
        }
    }

    test("re-running bindItems with a fresh flow inside a render pass replaces the region instead of duplicating it") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val items = MutableStateFlow(listOf("one", "two"))

            root.renderBindingPass {
                root.bindItems(items.map { it }, key = { it }, wrap = { Div() }) { +it }
            }
            runCurrent()
            elementTexts(root) shouldContainExactly listOf("one", "two")

            root.renderBindingPass {
                root.bindItems(items.map { it }, key = { it }, wrap = { Div() }) { +it }
            }
            runCurrent()
            elementTexts(root) shouldContainExactly listOf("one", "two")
            root.element.childNodes.length shouldBe 3
            root.dispose()
        }
    }

    test("unkeyed children in a render pass are reused by position and swept when omitted") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            lateinit var first: Div
            lateinit var second: Div

            root.renderBindingPass {
                first = root.div { +"a" }
                second = root.div { +"b" }
            }
            root.renderBindingPass {
                root.div { +"a2" } shouldBeSameInstanceAs first
                root.div { +"b2" } shouldBeSameInstanceAs second
            }
            first.element.textContent shouldBe "a2"

            root.renderBindingPass {
                root.div { +"only" } shouldBeSameInstanceAs first
            }
            second.element.parentNode shouldBe null
            (first.element.parentNode != null) shouldBe true
            root.dispose()
        }
    }

    test("a type change at an unkeyed position replaces the child") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            lateinit var divChild: Div
            lateinit var buttonChild: Container<*>

            root.renderBindingPass { divChild = root.div { +"a" } }
            root.renderBindingPass { buttonChild = root.button { +"b" } }

            divChild.element.parentNode shouldBe null
            (buttonChild.element.parentNode != null) shouldBe true
            root.element.children.length shouldBe 1
            root.dispose()
        }
    }

    test("setup children keep their identity across later render passes") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val setupChild = root.div { +"setup" }

            lateinit var rendered: Div
            root.renderBindingPass { rendered = root.div { +"rendered" } }
            val firstRendered = rendered
            root.renderBindingPass { rendered = root.div { +"rendered2" } }

            rendered shouldBeSameInstanceAs firstRendered
            setupChild.element.textContent shouldBe "setup"
            (setupChild.element.parentNode != null) shouldBe true
            root.element.children.length shouldBe 2
            root.dispose()
        }
    }

    test("unkeyed children in item render blocks are reused by position") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val items = MutableStateFlow(listOf(1 to "one"))
            val cells = mutableListOf<Div>()

            root.bindItems(items, key = { it.first }, wrap = { Div() }) { item ->
                cells += div { +item.second }
            }
            runCurrent()
            items.value = listOf(1 to "uno")
            runCurrent()

            cells.size shouldBe 2
            (cells[1] === cells[0]) shouldBe true
            cells[1].element.textContent shouldBe "uno"
            root.dispose()
        }
    }

    test("event handlers inside a render pass refresh instead of stacking listeners") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            var first = 0
            var second = 0
            lateinit var button: Div

            root.renderBindingPass {
                button = root.div(id = "button") {}
                button.onEvent { click { first++ } }
            }
            button.element.dispatchEvent(Event(clickEventType))
            runCurrent()
            first shouldBe 1

            root.renderBindingPass {
                root.div(id = "button") {}
                button.onClick { second++ }
            }
            button.element.dispatchEvent(Event(clickEventType))
            runCurrent()
            first shouldBe 1
            second shouldBe 1

            root.dispose()
            button.element.dispatchEvent(Event(clickEventType))
            runCurrent()
            second shouldBe 1
        }
    }

    test("submit and keyDown handlers prevent default synchronously and refresh without stacking") {
        runTest {
            val root = Div(id = "event-handler-root")
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            var firstSubmitCalls = 0
            var refreshedSubmitCalls = 0
            var keyDownCalls = 0
            lateinit var form: Div
            lateinit var prompt: Div

            root.renderBindingPass {
                form = root.div(id = "form") {}
                prompt = root.div(id = "prompt") {}
                form.onEvent { submit { event -> event.preventDefault(); firstSubmitCalls++ } }
                prompt.onEvent { keyDown { event -> event.preventDefault(); keyDownCalls++ } }
            }

            form.element.dispatchEvent(submitEvent()) shouldBe false
            firstSubmitCalls shouldBe 1

            root.renderBindingPass {
                root.div(id = "form") {}.onEvent { submit { event -> event.preventDefault(); refreshedSubmitCalls++ } }
                root.div(id = "prompt") {}.onEvent { keyDown { event -> event.preventDefault(); keyDownCalls++ } }
            }

            form.element.dispatchEvent(submitEvent()) shouldBe false
            firstSubmitCalls shouldBe 1
            refreshedSubmitCalls shouldBe 1
            prompt.element.dispatchEvent(keyDownEvent()) shouldBe false
            keyDownCalls shouldBe 1

            root.dispose()
            form.element.dispatchEvent(submitEvent()) shouldBe true
            prompt.element.dispatchEvent(keyDownEvent()) shouldBe true
            refreshedSubmitCalls shouldBe 1
            keyDownCalls shouldBe 1
        }
    }

    test("input, focus, blur and keyUp handlers refresh and dispose with their container") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val firstCalls = mutableListOf<String>()
            val refreshedCalls = mutableListOf<String>()
            lateinit var control: Div

            root.renderBindingPass {
                control = root.div(id = "control") {}
                control.onEvent {
                    input { firstCalls += "input" }
                    focus { firstCalls += "focus" }
                    blur { firstCalls += "blur" }
                    keyUp { firstCalls += "keyUp" }
                }
            }

            control.element.dispatchEvent(Event(inputEventType))
            control.element.dispatchEvent(Event(focusEventType))
            control.element.dispatchEvent(Event(blurEventType))
            control.element.dispatchEvent(Event(keyUpEventType))
            firstCalls shouldContainExactly listOf("input", "focus", "blur", "keyUp")

            root.renderBindingPass {
                root.div(id = "control") {}.onEvent {
                    input { refreshedCalls += "input" }
                    focus { refreshedCalls += "focus" }
                    blur { refreshedCalls += "blur" }
                    keyUp { refreshedCalls += "keyUp" }
                }
            }

            control.element.dispatchEvent(Event(inputEventType))
            control.element.dispatchEvent(Event(focusEventType))
            control.element.dispatchEvent(Event(blurEventType))
            control.element.dispatchEvent(Event(keyUpEventType))
            firstCalls shouldContainExactly listOf("input", "focus", "blur", "keyUp")
            refreshedCalls shouldContainExactly listOf("input", "focus", "blur", "keyUp")

            root.dispose()
            control.element.dispatchEvent(Event(inputEventType))
            control.element.dispatchEvent(Event(focusEventType))
            control.element.dispatchEvent(Event(blurEventType))
            control.element.dispatchEvent(Event(keyUpEventType))
            refreshedCalls shouldContainExactly listOf("input", "focus", "blur", "keyUp")
        }
    }

    test("collecting an event flow without an owning scope fails") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))

            val error = shouldThrow<IllegalStateException> {
                root.clickedFlow().collect {}
            }
            error.message shouldContain "reconciled binding"
            root.dispose()
        }
    }

    test("collecting an event flow in a container-owned scope works and stops on cancellation") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            var clicks = 0

            val job = root.element.nearestCoroutineScope().launch {
                root.clickedFlow().collect { clicks++ }
            }
            runCurrent()
            root.element.dispatchEvent(Event(clickEventType))
            runCurrent()
            clicks shouldBe 1

            job.cancel()
            runCurrent()
            root.element.dispatchEvent(Event(clickEventType))
            runCurrent()
            clicks shouldBe 1
            root.dispose()
        }
    }

    test("direct listener installation inside a render pass refreshes instead of stacking") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            var first = 0
            var second = 0
            lateinit var field: Div

            root.renderBindingPass {
                field = root.div(id = "field") {}
                field.addEventListener(clickEventType) { first++ }
            }
            field.element.dispatchEvent(Event(clickEventType))
            first shouldBe 1

            root.renderBindingPass {
                root.div(id = "field") {}
                field.addEventListener(clickEventType) { second++ }
            }
            field.element.dispatchEvent(Event(clickEventType))
            first shouldBe 1
            second shouldBe 1

            root.dispose()
            field.element.dispatchEvent(Event(clickEventType))
            second shouldBe 1
        }
    }
})

private fun submitEvent(): Event = js("new Event('submit', { cancelable: true })").unsafeCast<Event>()

private fun keyDownEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'Enter', cancelable: true })").unsafeCast<Event>()

private fun elementTexts(root: Div): List<String> =
    (0 until root.element.children.length).mapNotNull { index ->
        (root.element.children.item(index) as? HTMLElement)?.textContent
    }
