@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import web.html.HTMLElement

class BindingGuardTest : FunSpec({
    test("bindValues throws when the same flow is installed twice on one container") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val values = MutableStateFlow("a")

            root.bindValues(values) {}
            shouldThrow<IllegalStateException> { root.bindValues(values) {} }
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
            root.bindValues(values, role = "style") { element.style.color = it }
            shouldThrow<IllegalStateException> { root.bindValues(values, role = "b") {} }
            root.dispose()
        }
    }

    test("bindValues throws when installed inside a render pass") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(CoroutineScope(coroutineContext))
            val values = MutableStateFlow("a")

            shouldThrow<IllegalStateException> {
                root.renderBindingPass {
                    root.bindValues(values) {}
                }
            }
            root.dispose()
        }
    }

    test("bindValues throws when installed inside an item render block") {
        runTest {
            val errors = mutableListOf<Throwable>()
            val root = Div()
            root.provideCoroutineScope(
                CoroutineScope(coroutineContext + CoroutineExceptionHandler { _, error -> errors += error })
            )
            val items = MutableStateFlow(listOf("one"))

            root.bindItems(items, key = { it }, wrap = { Div() }) {
                bindValues(MutableStateFlow(it)) {}
            }
            runCurrent()

            (errors.single() is IllegalStateException) shouldBe true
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
})

private fun elementTexts(root: Div): List<String> =
    (0 until root.element.children.length).mapNotNull { index ->
        (root.element.children.item(index) as? HTMLElement)?.textContent
    }
