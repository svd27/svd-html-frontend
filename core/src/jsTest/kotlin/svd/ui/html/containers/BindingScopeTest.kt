@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import svd.ui.html.getManagedChildKey
import web.events.Event
import web.events.EventType
import kotlin.js.unsafeCast
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Suppress("DEPRECATION")
class BindingScopeTest : FunSpec({
    test("content bindings isolate equal child keys and preserve static siblings") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val firstValues = MutableStateFlow("first initial")
        val secondValues = MutableStateFlow("second initial")
        lateinit var firstRegion: Div
        lateinit var secondRegion: Div

        root.div(id = "static-before") { +"before" }
        root.bindContent(firstValues) { value ->
            firstRegion = div(id = "shared-child") { +value }
        }
        root.bindContent(secondValues) { value ->
            secondRegion = div(id = "shared-child") { +value }
        }
        root.div(id = "static-after") { +"after" }

        eventually(5.seconds) {
            root.element.textContent shouldBe "beforefirst initialsecond initialafter"
        }
        firstValues.value = "first updated"
        secondValues.value = "second updated"
        eventually(5.seconds) {
            root.element.textContent shouldBe "beforefirst updatedsecond updatedafter"
        }

        root.element.children.length shouldBe 4
        firstRegion.id shouldBe "shared-child"
        secondRegion.id shouldBe "shared-child"
        firstRegion.element.getManagedChildKey() shouldNotBe secondRegion.element.getManagedChildKey()
        firstRegion.element.textContent shouldBe "first updated"
        secondRegion.element.textContent shouldBe "second updated"
        root.element.textContent shouldBe "beforefirst updatedsecond updatedafter"

        root.dispose()
        root.element.textContent shouldBe "beforeafter"
    }

    test("bindContent reconciles content from empty to populated and back") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val messages = MutableStateFlow(emptyList<String>())

        root.div(id = "static-before") { +"before" }
        root.bindContent(messages) { currentMessages ->
            currentMessages.forEach { message ->
                div(id = "message-$message") { +message }
            }
        }
        root.div(id = "static-after") { +"after" }

        eventually(5.seconds) {
            root.element.textContent shouldBe "beforeafter"
        }
        messages.value = listOf("first", "second")
        eventually(5.seconds) {
            root.element.textContent shouldBe "beforefirstsecondafter"
        }
        root.element.children.length shouldBe 4

        messages.value = emptyList()
        eventually(5.seconds) {
            root.element.textContent shouldBe "beforeafter"
        }
        root.element.children.length shouldBe 2
        root.dispose()
    }

    test("deprecated bindValuesInRegion remains a content-rendering alias") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val values = MutableStateFlow("initial")

        root.bindValuesInRegion(values) { value ->
            div { +value }
        }

        eventually(5.seconds) { root.element.textContent shouldBe "initial" }
        values.value = "updated"
        eventually(5.seconds) { root.element.textContent shouldBe "updated" }
        root.dispose()
    }

    test("setText within content binding leaves sibling content intact") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val firstValues = MutableStateFlow("first initial")
        val secondValues = MutableStateFlow("second initial")
        root.div(id = "static-before") { +"before" }
        root.bindContent(firstValues) { setText(it) }
        root.bindContent(secondValues) { setText(it) }
        root.div(id = "static-after") { +"after" }

        eventually(5.seconds) {
            root.element.textContent shouldBe "beforefirst initialsecond initialafter"
        }
        firstValues.value = "first updated"
        eventually(5.seconds) {
            root.element.textContent shouldBe "beforefirst updatedsecond initialafter"
        }
        root.dispose()
    }

    test("clearing a parent region permits its nested binding to be reinstalled") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val parentValues = MutableStateFlow(0)
        val childValues = MutableStateFlow("child initial")
        root.div(id = "static-before") { +"before" }
        root.bindContent(parentValues, role = "parent") { value ->
            setText("parent $value")
            bindContent(childValues, role = "child") { childValue ->
                div(id = "child") { +childValue }
            }
        }
        root.div(id = "static-after") { +"after" }

        eventually(5.seconds) { root.element.textContent shouldBe "beforeparent 0child initialafter" }
        parentValues.value = 1
        eventually(5.seconds) { root.element.textContent shouldBe "beforeparent 1child initialafter" }
        childValues.value = "child updated"
        eventually(5.seconds) { root.element.textContent shouldBe "beforeparent 1child updatedafter" }
        root.dispose()
    }

    test("refreshing a parent region reapplies the latest nested value") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val parentValues = MutableStateFlow("parent initial")
        val childValues = MutableStateFlow("child initial")
        val renderedValues = mutableListOf<Pair<String, String>>()

        root.bindContent(parentValues, role = "parent") { parentValue ->
            bindContent(childValues, role = "child") { childValue ->
                renderedValues += parentValue to childValue
            }
        }

        eventually(5.seconds) {
            renderedValues shouldBe listOf("parent initial" to "child initial")
        }

        parentValues.value = "parent updated"

        eventually(5.seconds) {
            renderedValues shouldBe listOf(
                "parent initial" to "child initial",
                "parent updated" to "child initial",
            )
        }

        root.dispose()
    }

    test("collection bindings stay inside their value region") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val firstItems = MutableStateFlow(listOf("first initial"))
        val secondItems = MutableStateFlow(listOf("second initial"))
        lateinit var firstItem: Div
        lateinit var secondItem: Div

        root.div(id = "static-before") { +"before" }
        root.bindContent(MutableStateFlow(Unit), role = "first-region") {
            bindItems(
                items = firstItems,
                key = { it },
                wrap = { Div(id = "shared-item") },
                renderItem = { item ->
                    firstItem = this
                    +item
                }
            )
        }
        root.bindContent(MutableStateFlow(Unit), role = "second-region") {
            bindItems(
                items = secondItems,
                key = { it },
                wrap = { Div(id = "shared-item") },
                renderItem = { item ->
                    secondItem = this
                    +item
                }
            )
        }
        root.div(id = "static-after") { +"after" }

        eventually(5.seconds) {
            root.element.textContent shouldBe "beforefirst initialsecond initialafter"
        }
        firstItems.value = listOf("first updated")
        secondItems.value = listOf("second updated")
        eventually(5.seconds) {
            root.element.textContent shouldBe "beforefirst updatedsecond updatedafter"
        }

        root.element.children.length shouldBe 4
        firstItem.id shouldBe "shared-item"
        secondItem.id shouldBe "shared-item"
        firstItem.element.getManagedChildKey() shouldNotBe secondItem.element.getManagedChildKey()
        firstItem.element.textContent shouldBe "first updated"
        secondItem.element.textContent shouldBe "second updated"
        root.element.textContent shouldBe "beforefirst updatedsecond updatedafter"

        root.dispose()
    }

    test("value regions retain declaration order across rerenders and failed passes") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val values = MutableStateFlow("initial")

        fun render() {
            root.renderBindingPass {
                root.div(id = "before") { +"before" }
                root.bindContent(values, role = "dynamic") { value ->
                    div(id = "dynamic") { +value }
                }
                root.div(id = "after") { +"after" }
            }
        }

        render()
        eventually(5.seconds) {
            root.element.textContent shouldBe "beforeinitialafter"
        }

        render()
        eventually(5.seconds) {
            root.element.textContent shouldBe "beforeinitialafter"
        }

        shouldThrow<IllegalStateException> {
            root.renderBindingPass {
                root.bindContent(MutableStateFlow("failed"), role = "failed") { value ->
                    div(id = "failed") { +value }
                }
                error("render failed")
            }
        }
        root.element.textContent shouldBe "beforeinitialafter"
        root.element.childNodes.length shouldBe 6

        root.dispose()
    }

    test("omitting a value region disposes only its content and collector") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val values = MutableStateFlow("active")

        fun render(includeRegion: Boolean) {
            root.renderBindingPass {
                root.div(id = "before") { +"before" }
                if (includeRegion) {
                    root.bindContent(values, role = "removable") { value ->
                        div(id = "dynamic") { +value }
                    }
                }
                root.div(id = "after") { +"after" }
            }
        }

        render(includeRegion = true)
        eventually(5.seconds) { root.element.textContent shouldBe "beforeactiveafter" }
        render(includeRegion = false)
        eventually(5.seconds) { root.element.textContent shouldBe "beforeafter" }

        values.value = "after removal"
        repeat(10) {
            delay(10.milliseconds)
            root.element.textContent shouldBe "beforeafter"
        }
        root.dispose()
    }

    test("render passes reuse bindings, preserve failed passes, and dispose omitted controls") {
        val root = Div()
        val parentJob = currentCoroutineContext()[Job]
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val role = Any()
        var creations = 0
        var refreshes = 0
        var disposals = 0
        var bindingJob: Job? = null

        fun register(control: Div) = control.registerBinding(
            role = role,
            create = { scope ->
                creations++
                bindingJob = scope.coroutineContext[Job]
                object : BindingHandle {
                    override fun dispose() {
                        disposals++
                    }
                }
            },
            refresh = {
                refreshes++
            }
        )

        root.renderBindingPass {
            root.div(id = "input") { register(this) }
        }
        creations shouldBe 1
        refreshes shouldBe 0

        root.renderBindingPass {
            root.div(id = "input") { register(this) }
        }
        creations shouldBe 1
        refreshes shouldBe 1

        shouldThrow<IllegalStateException> {
            root.renderBindingPass {
                root.div(id = "input") { register(this) }
                error("render failed")
            }
        }
        creations shouldBe 1
        refreshes shouldBe 1
        disposals shouldBe 0

        shouldThrow<IllegalArgumentException> {
            root.renderBindingPass {
                root.div(id = "input") {
                    register(this)
                    register(this)
                }
            }
        }
        creations shouldBe 1
        refreshes shouldBe 1
        disposals shouldBe 0

        root.renderBindingPass {}
        disposals shouldBe 1
        root.dispose()
        bindingJob?.isCancelled shouldBe true
        parentJob?.isActive shouldBe true
    }

    test("nested render boundaries reconcile independently") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val rootRole = Any()
        val nestedRole = Any()
        var rootDisposals = 0
        var nestedDisposals = 0

        fun register(control: Div, role: Any, onDispose: () -> Unit) = control.registerBinding(
            role = role,
            create = {
                object : BindingHandle {
                    override fun dispose() = onDispose()
                }
            },
            refresh = {}
        )

        lateinit var nested: Div
        root.renderBindingPass {
            register(root, rootRole) { rootDisposals++ }
            nested = root.div(id = "nested") {}
            nested.renderBindingPass {
                register(nested, nestedRole) { nestedDisposals++ }
            }
        }

        root.renderBindingPass {
            register(root, rootRole) { rootDisposals++ }
            nested = root.div(id = "nested") {}
            nested.activeBindingPassForDescendants() shouldBe null
            nested.renderBindingPass {}
        }

        rootDisposals shouldBe 0
        nestedDisposals shouldBe 1
        root.dispose()
        rootDisposals shouldBe 1
        nestedDisposals shouldBe 1
    }

    test("a failed outer render does not prune bindings omitted in a nested render") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        var disposals = 0
        val role = Any()
        root.renderBindingPass {
            root.div(id = "outer") {
                div(id = "field") {
                    registerBinding(role, {
                        object : BindingHandle {
                            override fun dispose() {
                                disposals++
                            }
                        }
                    }, {})
                }
            }
        }
        shouldThrow<IllegalStateException> {
            root.renderBindingPass {
                root.div(id = "outer") {}
                error("failed after nested render")
            }
        }
        disposals shouldBe 0
        root.dispose()
        disposals shouldBe 1
    }

    test("a binding installed outside a render pass is not pruned by later renders") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val control = root.div {}
        var disposals = 0
        root.renderBindingPass {}
        control.registerBinding(Any(), {
            object : BindingHandle {
                override fun dispose() {
                    disposals++
                }
            }
        }, {})
        root.renderBindingPass {}
        disposals shouldBe 0
        root.dispose()
        disposals shouldBe 1
    }

    test("onClick on a reused control invokes the latest render handler") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val version = MutableStateFlow(1)
        val clicked = mutableListOf<Int>()

        root.bindContent(version) { current ->
            button(id = "action") { +"Run $current" }.onClick { clicked += current }
        }

        eventually(5.seconds) {
            root.element.textContent shouldBe "Run 1"
        }
        root.element.firstElementChild!!.unsafeCast<web.html.HTMLButtonElement>().click()
        version.value = 2
        eventually(5.seconds) {
            root.element.textContent shouldBe "Run 2"
        }
        root.element.firstElementChild!!.unsafeCast<web.html.HTMLButtonElement>().click()

        eventually(5.seconds) {
            clicked shouldBe listOf(1, 2)
        }
        root.dispose()
    }

    test("rebuilding a form region keeps change handlers, nested chips, and value bindings working") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val revision = MutableStateFlow(0)
        val sceneType = MutableStateFlow("opening")
        val clicked = mutableListOf<String>()
        val changeEventType = "change".toJsString().unsafeCast<EventType<Event>>()

        root.bindContent(revision) { currentRevision ->
            setText("")
            div(id = "editor") {
                div(id = "type-field") {
                    select(
                        id = "type-select",
                        convertFrom = { value -> value },
                        convertTo = { value: String -> value },
                    ) {
                        option("opening") {
                            value = "opening"
                            +"Opening"
                        }
                        option("dialogue") {
                            value = "dialogue"
                            +"Dialogue"
                        }
                        value = sceneType.value
                        onEvent {
                            change { sceneType.value = element.value }
                        }
                    }.bindValues(sceneType) { element.value = it }
                }
                div(id = "chips") {
                    bindContent(sceneType, role = "scene-type-chips") { selected ->
                        button(id = "chip-dialogue") {
                            if (selected == "dialogue") element.setAttribute("data-selected", "true")
                            +"Dialogue"
                        }.onClick {
                            clicked += "chip:$currentRevision"
                            sceneType.value = "dialogue"
                        }
                    }
                }
            }
        }

        eventually(5.seconds) { root.element.textContent shouldBe "OpeningDialogueDialogue" }
        root.element.querySelector("button")!!.unsafeCast<web.html.HTMLButtonElement>().click()
        eventually(5.seconds) { clicked shouldBe listOf("chip:0") }

        revision.value = 1
        eventually(5.seconds) {
            root.element.querySelector("button")!!.getAttribute("data-selected") shouldBe "true"
        }

        val select = root.element.querySelector("select")!!.unsafeCast<web.html.HTMLSelectElement>()
        select.value = "opening"
        select.dispatchEvent(Event(changeEventType))
        eventually(5.seconds) { sceneType.value shouldBe "opening" }

        root.element.querySelector("button")!!.unsafeCast<web.html.HTMLButtonElement>().click()
        eventually(5.seconds) { clicked shouldBe listOf("chip:0", "chip:1") }
        root.dispose()
    }
})