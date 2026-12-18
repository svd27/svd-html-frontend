@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import web.events.Event
import web.events.EventType
import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlin.time.Duration.Companion.seconds

class TwoWayValueBindingTest : FunSpec({
    val inputEvent = "input".toJsString().unsafeCast<EventType<Event>>()
    val changeEvent = "change".toJsString().unsafeCast<EventType<Event>>()

    test("TextInput.bindValue reports live input and ignores stale state echoes without moving the cursor") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val state = MutableStateFlow("initial")
            val edits = mutableListOf<String>()
            val input = root.textInput(id = "name") {
                bindValue(state) { edits += it }
            }
            runCurrent()

            input.element.value shouldBe "initial"
            input.element.value = "initial a"
            input.element.dispatchEvent(Event(inputEvent))
            input.element.value = "initial ab"
            input.element.dispatchEvent(Event(inputEvent))
            runCurrent()

            edits shouldContainExactly listOf("initial a", "initial ab")

            state.value = "initial a"
            runCurrent()
            input.element.value shouldBe "initial ab"

            state.value = "initial ab"
            runCurrent()
            state.value = "Amended externally"
            runCurrent()
            input.element.value shouldBe "Amended externally"
            root.dispose()
        }
    }

    test("bindValue refreshes its callback on re-render without stacking listeners or collectors") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val state = MutableStateFlow("a")
            val first = mutableListOf<String>()
            val second = mutableListOf<String>()

            root.renderBindingPass {
                root.textInput(id = "name") { bindValue(state) { first += it } }
            }
            root.renderBindingPass {
                root.textInput(id = "name") { bindValue(state) { second += it } }
            }
            runCurrent()

            val input = root.element.firstElementChild!!.unsafeCast<web.html.HTMLInputElement>()
            input.value = "b"
            input.dispatchEvent(Event(inputEvent))
            runCurrent()

            first shouldBe emptyList()
            second shouldContainExactly listOf("b")
            root.dispose()
        }
    }

    test("bindInputValue with immediate = false waits for change") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val state = MutableStateFlow("")
            val edits = mutableListOf<String>()
            val area = root.textArea(id = "notes") {
                bindInputValue(state, { edits += it }, immediate = false)
            }
            runCurrent()

            area.element.value = "draft"
            area.element.dispatchEvent(Event(inputEvent))
            runCurrent()
            edits shouldBe emptyList()

            area.element.dispatchEvent(Event(changeEvent))
            runCurrent()
            edits shouldContainExactly listOf("draft")
            root.dispose()
        }
    }

    test("Select.bindValue synchronizes string selection in both directions") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val state = MutableStateFlow("arrival")
        val edits = mutableListOf<String>()

        root.select(id = "scene-type") {
            option("arrival") {
                value = "arrival"
                +"Arrival"
            }
            option("dialogue") {
                value = "dialogue"
                +"Dialogue"
            }
            bindValue(state) { edits += it }
        }

        eventually(5.seconds) {
            root.element.firstElementChild!!.unsafeCast<web.html.HTMLSelectElement>().value shouldBe "arrival"
        }
        val select = root.element.firstElementChild!!.unsafeCast<web.html.HTMLSelectElement>()
        select.value = "dialogue"
        select.dispatchEvent(Event(changeEvent))
        eventually(5.seconds) { edits shouldContainExactly listOf("dialogue") }

        state.value = "arrival"
        eventually(5.seconds) { select.value shouldBe "arrival" }
        root.dispose()
    }

    test("TypedSelect.bindTypedValue converts values and ignores unparseable input") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val state = MutableStateFlow(1)
            val edits = mutableListOf<Int>()

            val countSelect = root.select(
                id = "count",
                convertFrom = { it.toIntOrNull() },
                convertTo = { it.toString() },
            ) {
                option("1") {
                    value = "1"
                    +"One"
                }
                option("2") {
                    value = "2"
                    +"Two"
                }
            }
            countSelect.bindTypedValue(state) { edits += it }
            runCurrent()

            val select = root.element.firstElementChild!!.unsafeCast<web.html.HTMLSelectElement>()
            select.value shouldBe "1"
            select.value = "not-a-number"
            select.dispatchEvent(Event(changeEvent))
            runCurrent()
            edits shouldBe emptyList()

            select.value = "2"
            select.dispatchEvent(Event(changeEvent))
            runCurrent()
            edits shouldContainExactly listOf(2)

            state.value = 1
            runCurrent()
            select.value shouldBe "1"
            root.dispose()
        }
    }

    test("Checkbox.bindChecked and EnumSelect.bindSelectedValues synchronize in both directions") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val checkedState = MutableStateFlow(false)
            val rolesState = MutableStateFlow(setOf(UserRole.USER))
            val checkedEdits = mutableListOf<Boolean>()
            val roleEdits = mutableListOf<Set<UserRole>>()

            val checkbox = root.checkbox(id = "enabled") {
                bindChecked(checkedState) { checkedEdits += it }
            }
            val roles = root.enumSelect<UserRole>(id = "roles", multiple = true) {
                bindSelectedValues(rolesState) { roleEdits += it }
            }
            runCurrent()

            checkbox.element.checked shouldBe false
            roles.selectedValues shouldBe setOf(UserRole.USER)

            checkbox.element.checked = true
            checkbox.element.dispatchEvent(Event(changeEvent))
            roles.element.value = "ADMIN"
            roles.element.dispatchEvent(Event(changeEvent))
            runCurrent()

            checkedEdits shouldContainExactly listOf(true)
            roleEdits shouldContainExactly listOf(setOf(UserRole.ADMIN))

            checkedState.value = false
            rolesState.value = setOf(UserRole.USER, UserRole.ADMIN)
            runCurrent()
            checkbox.element.checked shouldBe false
            roles.selectedValues shouldBe setOf(UserRole.USER, UserRole.ADMIN)
            root.dispose()
        }
    }

    test("two-way binding stops updating the DOM and reporting edits after disposal") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val state = MutableStateFlow("before")
            val edits = mutableListOf<String>()
            val input = root.textInput(id = "name") {
                bindValue(state) { edits += it }
            }
            runCurrent()

            root.dispose()
            runCurrent()
            state.value = "after"
            input.element.value = "edit"
            input.element.dispatchEvent(Event(inputEvent))
            runCurrent()

            input.element.value shouldBe "edit"
            edits shouldBe emptyList()
        }
    }
})

private enum class UserRole { USER, ADMIN }
