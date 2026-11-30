@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import web.html.HTMLElement

class BindItemsTest {
    @Test
    fun bindItemsReusesUpdatesRemovesAndOrdersItemsWithinItsOwnRegion() = runTest {
        val errors = mutableListOf<Throwable>()
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(coroutineContext + CoroutineExceptionHandler { _, error -> errors += error }))

        val before = staticDiv(root, "before")
        val firstItems = MutableStateFlow(listOf(Item(1, "one"), Item(2, "two")))
        val secondItems = MutableStateFlow(listOf(Item(10, "ten")))
        val firstWrappers = mutableListOf<Div>()
        val secondWrappers = mutableListOf<Div>()
        val wrappersById = mutableMapOf<Int, Div>()
        val renderedNames = mutableMapOf<Int, HTMLElement>()
        val initializedItems = mutableSetOf<Int>()
        val firstItemDisposed = CompletableDeferred<Unit>()

        root.bindItems(firstItems, key = { it.id }, wrap = { Div().also(firstWrappers::add) }) { item ->
            wrappersById[item.id] = this
            if (item.id == 1 && initializedItems.add(item.id)) {
                bindValues(flow<Unit> {
                    try {
                        awaitCancellation()
                    } finally {
                        firstItemDisposed.complete(Unit)
                    }
                }) {}
            }
            val name = div(id = "name") { +item.name }
            renderedNames[item.id] = name.element
        }
        val middle = staticDiv(root, "middle")
        root.bindItems(secondItems, key = { it.id }, wrap = { Div().also(secondWrappers::add) }) { item ->
            div(id = "name") { +item.name }
        }
        val after = staticDiv(root, "after")
        runCurrent()

        assertEquals("one", renderedNames[1]?.textContent)
        assertEquals("two", renderedNames[2]?.textContent)
        assertEquals("ten", secondWrappers.single().element.textContent)
        assertElementOrder(
            root,
            before.element,
            firstWrappers[0].element,
            firstWrappers[1].element,
            middle.element,
            secondWrappers.single().element,
            after.element
        )

        val retainedWrapper = firstWrappers[0]
        val retainedName = renderedNames.getValue(1)
        firstItems.value = listOf(Item(2, "two updated"), Item(1, "one updated"), Item(3, "three"))
        runCurrent()

        assertSame(retainedWrapper, wrappersById.getValue(1))
        assertSame(retainedName, renderedNames.getValue(1))
        assertEquals("one updated", retainedName.textContent)
        assertEquals("two updated", renderedNames.getValue(2).textContent)
        assertEquals(3, firstWrappers.size)
        assertElementOrder(
            root,
            before.element,
            firstWrappers[1].element,
            firstWrappers[0].element,
            firstWrappers[2].element,
            middle.element,
            secondWrappers.single().element,
            after.element
        )

        firstItems.value = emptyList()
        runCurrent()

        assertTrue(firstWrappers.all { it.element.parentNode == null })
        assertTrue(firstItemDisposed.isCompleted)
        assertFalse(secondWrappers.single().element.parentNode == null)
        assertElementOrder(root, before.element, middle.element, secondWrappers.single().element, after.element)
        assertTrue(errors.isEmpty())
        root.dispose()
        runCurrent()
        firstItems.value = listOf(Item(4, "after disposal"))
        secondItems.value = listOf(Item(11, "after disposal"))
        runCurrent()
        assertEquals(3, firstWrappers.size)
        assertEquals(1, secondWrappers.size)
    }

    @Test
    fun duplicateKeysFailBeforeChangingTheDom() = runTest {
        val errors = mutableListOf<Throwable>()
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(coroutineContext + CoroutineExceptionHandler { _, error -> errors += error }))
        val created = mutableListOf<Div>()
        val before = staticDiv(root, "before")

        root.bindItems(
            items = flowOf(listOf(Item(1, "one"), Item(1, "duplicate"))),
            key = { it.id },
            wrap = { Div().also(created::add) }
        ) { item ->
            +item.name
        }
        runCurrent()

        assertEquals(0, created.size)
        assertEquals(listOf(before.element), childElements(root))
        assertTrue(errors.single() is IllegalArgumentException)
        root.dispose()
        runCurrent()
    }

    @Test
    fun plusReplacesContentAndDisposesManagedChildren() {
        val root = Div()
        val child = root.div { +"child" }

        root.run { +"replacement" }

        assertEquals("replacement", root.element.textContent)
        assertTrue(child.element.parentNode == null)
    }

    private fun assertElementOrder(root: Div, vararg expected: HTMLElement) {
        assertEquals(expected.toList(), childElements(root))
    }

    private fun staticDiv(root: Div, text: String): Div = Div().also { child ->
        child.element.textContent = text
        root.add(child) {}
    }

    private fun childElements(root: Div): List<HTMLElement> =
        (0 until root.element.children.length).mapNotNull { index ->
            root.element.children.item(index) as? HTMLElement
        }

    private data class Item(val id: Int, val name: String)
}