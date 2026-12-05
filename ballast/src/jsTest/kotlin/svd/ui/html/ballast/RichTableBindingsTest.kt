@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import svd.ui.html.Application
import svd.ui.html.containers.Container
import svd.ui.html.containers.Div
import svd.ui.html.containers.RichTable
import svd.ui.html.containers.RichTableDataProvider
import svd.ui.html.containers.RichTablePage
import svd.ui.html.containers.div
import svd.ui.html.containers.richTable
import svd.ui.html.containers.richTableColumn
import web.dom.ElementId
import web.dom.document
import web.events.Event
import web.html.HTMLElement
import kotlin.js.unsafeCast

class RichTableBindingsTest : FunSpec({
    test("selection follows state in both directions and is restored when the table is re-mounted") {
        val viewModel = FakeSelectionViewModel()
        lateinit var root: Container<*>
        lateinit var firstHost: Div
        val host = mountApplication {
            root = this
            firstHost = div("first-host") { selectionTable(viewModel) }
        }
        awaitBrowserEventLoop()

        // The user selects a row by clicking it; the input reaches the ViewModel.
        root.element.querySelector("tr[data-row-id='1'] [data-select-row]")!!
            .unsafeCast<HTMLElement>().dispatchEvent(clickEvent())
        awaitBrowserEventLoop()

        viewModel.state.value.selectedId shouldBe 1
        root.element.querySelector("tr[data-row-id='1']")!!
            .getAttribute("aria-selected") shouldBe "true"

        // Navigating away unmounts the table; a freshly mounted table bound to the
        // same ViewModel restores the highlight from state alone, without any click.
        root.element.removeChild(firstHost.element)
        awaitBrowserEventLoop()

        lateinit var secondHost: Div
        root.div("second-host") {
            secondHost = this
            selectionTable(viewModel)
        }
        awaitBrowserEventLoop()

        root.element.querySelector("tr[data-row-id='1']")!!
            .getAttribute("aria-selected") shouldBe "true"

        // State-driven deselection clears the restored highlight.
        viewModel.trySend(SelectionInput.Select(null))
        awaitBrowserEventLoop()

        root.element.querySelector("tr[data-row-id='1']")!!
            .getAttribute("aria-selected") shouldBe "false"

        root.element.removeChild(secondHost.element)
        awaitBrowserEventLoop()
        document.body.removeChild(host.element)
    }
})

private data class Row(val id: Int, val name: String)

private val rows = listOf(Row(1, "Ada"), Row(2, "Grace"))

private fun Container<*>.selectionTable(viewModel: FakeSelectionViewModel): RichTable<Row, Int> =
    richTable(
        caption = "Rows",
        idOf = Row::id,
        columns = listOf(
            richTableColumn(key = "name", header = "Name", selectable = true) { row, _ ->
                element.textContent = row.name
            },
        ),
        dataProvider = RichTableDataProvider {
            RichTablePage(rows, pageIndex = 0, pageSize = 10, totalItems = rows.size, totalPages = 1)
        },
    ).also { table ->
        table.bindSelectionTo(
            viewModel = viewModel,
            selectedId = { it.selectedId },
            input = { row -> SelectionInput.Select(row?.id) },
        )
        table.refresh()
    }

private data class SelectionState(val selectedId: Int? = null)

private sealed interface SelectionInput {
    data class Select(val id: Int?) : SelectionInput
}

private class FakeSelectionViewModel : BallastViewModel<SelectionInput, Unit, SelectionState> {
    val state = MutableStateFlow(SelectionState())
    private val inputChannel = Channel<Unit>(Channel.UNLIMITED)

    override fun observeStates(): StateFlow<SelectionState> = state

    override fun trySend(element: SelectionInput) = inputChannel.trySend(Unit).also {
        state.value = when (element) {
            is SelectionInput.Select -> state.value.copy(selectedId = element.id)
        }
    }

    override suspend fun send(element: SelectionInput) {
        state.value = when (element) {
            is SelectionInput.Select -> state.value.copy(selectedId = element.id)
        }
    }

    override suspend fun sendAndAwaitCompletion(element: SelectionInput) = send(element)

    override fun close() {
        inputChannel.close()
    }
}

private var nextHostId = 0

private fun mountApplication(init: suspend Container<*>.() -> Unit): Div {
    val id = "rich-table-bindings-test-${nextHostId++}"
    val host = Div()
    host.element.id = ElementId(id)
    document.body.appendChild(host.element)
    Application(id, init)
    return host
}

private suspend fun awaitBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}

private fun clickEvent(): Event = js("new Event('click', { bubbles: true })")
