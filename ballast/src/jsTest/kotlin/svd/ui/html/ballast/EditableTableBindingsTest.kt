@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import svd.ui.html.Application
import svd.ui.html.containers.Container
import svd.ui.html.containers.Div
import svd.ui.html.containers.Table
import svd.ui.html.containers.TableRow
import svd.ui.html.containers.bindItems
import svd.ui.html.containers.body
import svd.ui.html.containers.cell
import svd.ui.html.containers.div
import svd.ui.html.containers.header
import svd.ui.html.containers.row
import svd.ui.html.containers.table
import svd.ui.html.containers.textInput
import web.dom.ElementId
import web.dom.document
import web.events.Event
import web.events.EventType
import web.html.HTMLInputElement
import kotlin.js.toJsString
import kotlin.js.unsafeCast

class EditableTableBindingsTest : FunSpec({
    val changeEventType = "change".toJsString().unsafeCast<EventType<Event>>()

    test("committed table edits update the selected item and reuse keyed controls") {
        val viewModel = EditableTableViewModel(
            EditableTableState(
                listOf(
                    EditableTableItem(1, "first", "blue"),
                    EditableTableItem(2, "second", "gray")
                )
            )
        )
        lateinit var root: Container<*>
        lateinit var table: Table
        lateinit var display: Div
        val host = mountEditableTableApplication {
            root = this
            table = table {
                header { row { cell { +"ID" }; cell { +"Name" }; cell { +"Color" } } }
            }
            table.body {}.bindItems(
                items = viewModel.select { it.items },
                key = { it.id },
                wrap = { EditableTableRow(it.id.toString()) }
            ) { item ->
                val itemId = item.id
                val row = this
                element.id = ElementId("editable-table-row-$itemId")
                cell(id = "id") { +itemId.toString() }
                cell(id = "name") {
                    val input = textInput(id = "input")
                    input.element.id = ElementId("editable-table-input-$itemId")
                    if (!row.nameBindingInstalled) {
                        input.bindTo(
                            viewModel = viewModel,
                            value = { state -> state.items.firstOrNull { it.id == itemId }?.name.orEmpty() },
                            onChange = { name -> EditableTableInput.SetName(itemId, name) }
                        )
                        row.nameBindingInstalled = true
                    }
                }
                cell(id = "color") { +item.color }
            }
            display = div {}
            display.bindValues(
                viewModel.select { it.items }.mapNotNull { it.firstOrNull() }
            ) { element.textContent = it.name }
        }
        awaitEditableTableBrowserEventLoop()

        display.element.textContent shouldBe "first"
        table.element.querySelectorAll("tbody tr").length shouldBe 2
        table.element.querySelectorAll("tbody td").length shouldBe 6
        table.element.querySelectorAll("input").length shouldBe 2

        val firstInput = document.getElementById(ElementId("editable-table-input-1"))!!
            .unsafeCast<HTMLInputElement>()
        val secondInput = document.getElementById(ElementId("editable-table-input-2"))!!
            .unsafeCast<HTMLInputElement>()
        val firstRow = document.getElementById(ElementId("editable-table-row-1"))
        val secondRow = document.getElementById(ElementId("editable-table-row-2"))

        firstInput.value = "first edit"
        firstInput.dispatchEvent(Event(changeEventType))
        awaitEditableTableName(viewModel, 1, "first edit")
        display.element.textContent shouldBe "first edit"

        secondInput.value = "second edit"
        secondInput.dispatchEvent(Event(changeEventType))
        awaitEditableTableName(viewModel, 2, "second edit")
        display.element.textContent shouldBe "first edit"

        firstInput.value = "first edit again"
        firstInput.dispatchEvent(Event(changeEventType))
        awaitEditableTableName(viewModel, 1, "first edit again")
        display.element.textContent shouldBe "first edit again"

        (document.getElementById(ElementId("editable-table-input-1")) === firstInput) shouldBe true
        (document.getElementById(ElementId("editable-table-input-2")) === secondInput) shouldBe true
        (document.getElementById(ElementId("editable-table-row-1")) === firstRow) shouldBe true
        (document.getElementById(ElementId("editable-table-row-2")) === secondRow) shouldBe true
        table.element.querySelectorAll("tbody tr").length shouldBe 2
        table.element.querySelectorAll("tbody td").length shouldBe 6
        table.element.querySelectorAll("input").length shouldBe 2

        root.element.removeChild(table.element)
        root.element.removeChild(display.element)
        awaitEditableTableBrowserEventLoop()
        document.body.removeChild(host.element)
        viewModel.close()
    }
})

private class EditableTableRow(id: String) : TableRow(id) {
    var nameBindingInstalled = false
}

private data class EditableTableItem(val id: Int, val name: String, val color: String)

private data class EditableTableState(val items: List<EditableTableItem>)

private sealed interface EditableTableInput {
    data class SetName(val id: Int, val name: String) : EditableTableInput
}

private sealed interface EditableTableEvent

private class EditableTableViewModel(initialState: EditableTableState) :
    BallastViewModel<EditableTableInput, EditableTableEvent, EditableTableState> {
    private val state = MutableStateFlow(initialState)
    private val unusedInputChannel = Channel<Unit>(Channel.UNLIMITED)

    override fun observeStates(): StateFlow<EditableTableState> = state

    override fun trySend(element: EditableTableInput) = unusedInputChannel.trySend(Unit)

    override suspend fun send(element: EditableTableInput) {
        when (element) {
            is EditableTableInput.SetName -> state.value = state.value.copy(
                items = state.value.items.map { item ->
                    if (item.id == element.id) item.copy(name = element.name) else item
                }
            )
        }
    }

    override suspend fun sendAndAwaitCompletion(element: EditableTableInput) = send(element)

    override fun close() {
        unusedInputChannel.close()
    }
}

private var nextEditableTableApplicationId = 0

private fun mountEditableTableApplication(init: suspend Container<*>.() -> Unit): Div {
    val host = Div()
    val id = "editable-table-bindings-test-${nextEditableTableApplicationId++}"
    host.element.id = ElementId(id)
    document.body.appendChild(host.element)
    Application(id, init)
    return host
}

private suspend fun awaitEditableTableBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}

private suspend fun awaitEditableTableName(viewModel: EditableTableViewModel, id: Int, expected: String) {
    withTimeout(5_000) {
        viewModel.select { state -> state.items.firstOrNull { it.id == id }?.name }
            .first { it == expected }
    }
    awaitEditableTableBrowserEventLoop()
}