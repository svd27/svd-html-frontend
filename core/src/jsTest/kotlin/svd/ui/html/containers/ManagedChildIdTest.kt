@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import svd.ui.html.addChildId
import svd.ui.html.getChildId
import web.dom.document
import web.html.HTMLElement

class ManagedChildIdTest : FunSpec({
    test("add reuses a keyed child and stores the key in its managed ID") {
        val parent = Div()
        var creations = 0

        val first = parent.add("value", Div::class, { creations++; Div() }) { +"first" }
        val reused = parent.div(id = "value") { +"updated" }
        val firstButton = parent.button(id = "button") { +"first" }
        val reusedButton = parent.button(id = "button") { +"updated" }
        val firstTable = parent.table(id = "table") {}
        val reusedTable = parent.table(id = "table") {}

        reused shouldBeSameInstanceAs first
        reusedButton shouldBeSameInstanceAs firstButton
        reusedTable shouldBeSameInstanceAs firstTable
        first.element.textContent shouldBe "updated"
        firstButton.element.textContent shouldBe "updated"
        first.element.getChildId() shouldBe "value"
        first.id shouldBe "value"
        firstButton.id shouldBe "button"
        firstTable.id shouldBe "table"
        parent.element.children.length shouldBe 3
        creations shouldBe 1
        parent.dispose()
    }

    test("container constructor IDs are used for instance insertion and reuse") {
        val parent = Div()
        val first = Div("value")

        first.id shouldBe "value"
        first.element.getChildId() shouldBe "value"
        parent.add(first) { +"first" }

        val duplicate = Div("value")
        val reused = parent.add(duplicate) { +"updated" }

        reused shouldBeSameInstanceAs first
        first.id shouldBe "value"
        first.element.textContent shouldBe "updated"
        duplicate.element.parentNode shouldBe null
        parent.element.children.length shouldBe 1
        parent.dispose()
    }

    test("container IDs are read dynamically and reject the generated ID prefix") {
        val container = Div()

        container.id shouldBe ""
        container.element.addChildId("assigned-later")
        container.id shouldBe "assigned-later"
        shouldThrow<IllegalArgumentException> { Div("\uE000reserved") }

        container.dispose()
    }

    test("table body row returns the reused keyed row") {
        val body = TableBody()

        val first = body.row(id = "row") { +"first" }
        val reused = body.row(id = "row") { +"updated" }

        reused shouldBeSameInstanceAs first
        reused.element.textContent shouldBe "updated"
        body.element.children.length shouldBe 1
        body.dispose()
    }

    test("collection wrapper IDs cannot collide with another managed child") {
        val root = Div()
        root.div(id = "shared") {}
        val anchor = document.createComment("bindItems")
        root.element.appendChild(anchor)
        val duplicate = Div("shared")

        shouldThrow<IllegalStateException> {
            root.addBefore(duplicate, anchor) {}
        }

        duplicate.element.parentNode shouldBe null
        root.dispose()
    }

    test("anonymous IDs cannot collide with numeric user IDs and reserved IDs are rejected") {
        val parent = Div()

        val anonymous = parent.div()
        val numeric = parent.div(id = "0")
        val whitespace = parent.div(id = " ")

        anonymous.id shouldBe "\uE0000"
        numeric.id shouldBe "0"
        whitespace.id shouldBe "\uE0001"
        shouldThrow<IllegalArgumentException> {
            parent.div(id = "\uE000user")
        }
        parent.dispose()
    }

    test("a key cannot be reused for a different container type without creating it") {
        val parent = Div()
        parent.div(id = "shared") {}
        var tableCreations = 0

        shouldThrow<IllegalStateException> {
            parent.add("shared", Table::class, { tableCreations++; Table() }) {}
        }

        tableCreations shouldBe 0
        parent.dispose()
    }

    test("render cleanup leaves flow-bound collection items managed") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val items = MutableStateFlow(listOf("one", "two"))
            val wrappers = mutableListOf<Div>()
            lateinit var marker: Div

            root.bindItems(items, key = { it }, wrap = { Div().also(wrappers::add) }) { +it }
            runCurrent()
            wrappers.map { it.element.textContent } shouldContainExactly listOf("one", "two")

            root.render {
                marker = root.div(id = "marker") { +"marker" }
            }
            wrappers.map { it.id.startsWith("\uE000") } shouldBe listOf(true, true)
            childElements(root).map { it.getChildId() } shouldContainExactly listOf(
                wrappers[0].id,
                wrappers[1].id,
                marker.id
            )

            items.value = listOf("two", "three")
            runCurrent()
            wrappers.map { it.element.textContent } shouldContainExactly listOf("one", "two", "three")
            childElements(root).map { it.getChildId() } shouldContainExactly listOf(
                wrappers[1].id,
                wrappers[2].id,
                marker.id
            )
            wrappers[0].element.parentNode shouldBe null
            root.dispose()
            runCurrent()
        }
    }

    test("collection wrappers keep constructor IDs through parent render cleanup") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val items = MutableStateFlow(listOf("one", "two"))
            val wrappers = linkedMapOf<String, Div>()

            root.bindItems(
                items,
                key = { it },
                wrap = { item -> Div("item-$item").also { wrappers[item] = it } }
            ) { +it }
            runCurrent()

            wrappers.values.map { it.id } shouldContainExactly listOf("item-one", "item-two")
            root.render { root.div(id = "marker") { +"marker" } }

            items.value = listOf("two", "three")
            runCurrent()

            wrappers.getValue("two").id shouldBe "item-two"
            wrappers.getValue("three").id shouldBe "item-three"
            wrappers.getValue("one").element.parentNode shouldBe null
            childElements(root).map { it.getChildId() } shouldContainExactly listOf(
                "item-two",
                "item-three",
                "marker"
            )
            root.dispose()
            runCurrent()
        }
    }

    test("rendering reorders keyed children and stale removals do not dispose a replacement") {
        runTest {
            val errors = mutableListOf<Throwable>()
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext + CoroutineExceptionHandler { _, error -> errors += error }))
            val secondDisposed = CompletableDeferred<Unit>()
            lateinit var first: Div
            lateinit var second: Div

            root.render {
                first = root.div(id = "first") { +"first" }
                second = root.div(id = "second") {
                    bindValues(flow<Unit> {
                        try {
                            awaitCancellation()
                        } finally {
                            secondDisposed.complete(Unit)
                        }
                    }) {}
                    +"second"
                }
            }
            runCurrent()
            withContext(Dispatchers.Main) { kotlinx.coroutines.delay(1) }
            runCurrent()
            val originalFirst = first
            val originalSecond = second

            root.render {
                second = root.div(id = "second") { +"updated second" }
                first = root.div(id = "first") { +"updated first" }
            }
            first shouldBeSameInstanceAs originalFirst
            second shouldBeSameInstanceAs originalSecond
            first.element.textContent shouldBe "updated first"
            second.element.textContent shouldBe "updated second"
            childElements(root) shouldContainExactly listOf(second.element, first.element)

            root.render {
                first = root.div(id = "first") { +"retained" }
            }
            second.element.parentNode shouldBe null
            runCurrent()
            secondDisposed.isCompleted shouldBe true

            val replacement = root.div(id = "second") { +"replacement" }
            withContext(Dispatchers.Main) { kotlinx.coroutines.delay(1) }
            runCurrent()
            val reusedReplacement = root.div(id = "second") { +"still present" }

            reusedReplacement shouldBeSameInstanceAs replacement
            replacement.element.parentNode shouldBe root.element
            replacement.element.textContent shouldBe "still present"
            errors shouldBe emptyList()
            root.dispose()
            runCurrent()
        }
    }
})

private fun childElements(root: Div): List<HTMLElement> =
    (0 until root.element.children.length).mapNotNull { index ->
        root.element.children.item(index) as? HTMLElement
    }