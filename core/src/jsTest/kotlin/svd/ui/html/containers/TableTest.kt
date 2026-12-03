@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import svd.ui.html.BoundCollection
import web.events.Event
import web.events.EventType
import kotlin.time.Duration.Companion.milliseconds

class TableTest {
    private data class Person(val id: Int, val name: String, val age: Int)

    @Test
    fun populateBuildsHeadersAndRowsWithPerColumnFactories() = runTest {
        val table = Table()
        table.populate(
            listOf(Person(1, "Ada", 36), Person(2, "Grace", 85)),
            listOf(
                tableColumn(Person::name),
                tableColumn(Person::age) { age ->
                    element.textContent = "Age: $age".toJsString()
                }
            )
        )

        withContext(Dispatchers.Main) { delay(1.milliseconds) }
        val html = table.element.innerHTML.toString()
        assertContains(html, "name</th>")
        assertContains(html, "age</th>")
        assertContains(html, "Ada</td>")
        assertContains(html, "Age: 36</td>")
        assertContains(html, "Grace</td>")
        assertContains(html, "Age: 85</td>")

        table.dispose()
    }

    @Test
    fun collectionTableSupportsCrudWithStableRowIdsAndSelectedColumns() = runTest {
        val table = CollectionTable(
            Person::id,
            listOf(
                tableColumn("Person") { person ->
                    element.textContent = person.name.toJsString()
                },
                tableColumn(Person::age)
            )
        )
        table.setItems(listOf(Person(1, "Ada", 36), Person(2, "Grace", 85)))

        withContext(Dispatchers.Main) { delay(1) }
        var html = table.element.innerHTML.toString()
        assertContains(html, "Person</th>")
        assertContains(html, "age</th>")
        assertTrue(html.indexOf("Person</th>") < html.indexOf("age</th>"))
        assertFalse(html.contains("name</th>"))
        assertContains(html, "data-row-id=\"1\"")
        assertContains(html, "data-row-id=\"2\"")
        assertContains(html, "Ada</td>")

        assertTrue(table.update(Person(1, "Ada Lovelace", 37)))
        assertEquals("Ada Lovelace", table[1]?.name)
        withContext(Dispatchers.Main) { delay(1) }
        html = table.element.innerHTML.toString()
        assertContains(html, "data-row-id=\"1\"")
        assertContains(html, "Ada Lovelace</td>")
        assertFalse(html.contains("Ada</td>"))

        assertTrue(table.remove(2))
        assertFalse(table.remove(42))
        table.add(Person(3, "Katherine", 101))
        withContext(Dispatchers.Main) { delay(1) }
        html = table.element.innerHTML.toString()
        assertFalse(html.contains("data-row-id=\"2\""))
        assertContains(html, "data-row-id=\"3\"")
        assertEquals(listOf(1, 3), table.items().map(Person::id))

        table.dispose()
    }

    @Test
    fun collectionTableRejectsDuplicateRowIdsWithoutChangingCurrentRows() = runTest {
        val table = CollectionTable(Person::id, listOf(tableColumn(Person::name)))
        table.setItems(listOf(Person(1, "Ada", 36)))

        assertFailsWith<IllegalArgumentException> {
            table.setItems(listOf(Person(2, "Grace", 85), Person(2, "Katherine", 101)))
        }

        withContext(Dispatchers.Main) { delay(1) }
        val html = table.element.innerHTML.toString()
        assertContains(html, "Ada</td>")
        assertFalse(html.contains("Grace</td>"))
        assertEquals(listOf(1), table.items().map(Person::id))

        table.dispose()
    }

    @Test
    fun reorderingRowsKeepsNestedInputBindingsAndEventFlowsAlive() = runTest {
        val values = mapOf(
            1 to MutableStateFlow("Ada"),
            2 to MutableStateFlow("Grace")
        )
        val inputs = mutableMapOf<Int, TextInput>()
        val table = CollectionTable(
            Person::id,
            listOf(tableColumn("Name") { person ->
                textInput {
                    inputs[person.id] = this
                    bindValue(values.getValue(person.id))
                    bindValues(values.getValue(person.id), role = "bound-value") {
                        element.setAttribute("data-bound-value", it)
                    }
                }
            })
        )
        table.provideCoroutineScope(this)
        table.setItems(listOf(Person(1, "Ada", 36), Person(2, "Grace", 85)))
        withContext(Dispatchers.Main) { delay(1) }
        runCurrent()

        var html = table.element.innerHTML.toString()
        assertTrue(html.indexOf("data-row-id=\"1\"") < html.indexOf("data-row-id=\"2\""))
        assertContains(html, "data-collection-table-section=\"header\"")
        assertContains(html, "data-collection-table-section=\"body\"")
        assertContains(html, "data-column-index=\"0\"")
        assertEquals("Ada", inputs.getValue(1).value)
        assertEquals("Grace", inputs.getValue(2).value)

        assertFailsWith<IllegalArgumentException> { table.reorder(listOf(1, 1)) }
        table.reorder(listOf(2, 1))
        withContext(Dispatchers.Main) { delay(1) }
        runCurrent()
        html = table.element.innerHTML.toString()
        assertTrue(html.indexOf("data-row-id=\"2\"") < html.indexOf("data-row-id=\"1\""))
        assertEquals("Grace", inputs.getValue(2).value)

        values.getValue(1).value = "Ada Lovelace"
        runCurrent()
        assertEquals("Ada Lovelace", inputs.getValue(1).value)
        assertEquals("Ada Lovelace", inputs.getValue(1).element.getAttribute("data-bound-value"))

        var clickCount = 0
        val clickJob = launch(BoundCollection()) {
            inputs.getValue(1).clickedFlow().collect { clickCount++ }
        }
        runCurrent()
        val clickEventType = "click".toJsString().unsafeCast<EventType<Event>>()
        inputs.getValue(1).element.dispatchEvent(Event(clickEventType))
        runCurrent()
        assertEquals(1, clickCount)

        table.dispose()
        runCurrent()
        clickJob.join()
    }
}