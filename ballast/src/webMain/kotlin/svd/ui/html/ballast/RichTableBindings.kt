package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import svd.ui.html.containers.BindingHandle
import svd.ui.html.containers.RichTable
import svd.ui.html.containers.registerBinding

/**
 * Synchronizes rich table row selection with ViewModel state in both directions: user selection
 * sends [input], and state changes apply the selected row through [RichTable.select] without
 * re-sending an input. The binding is reconciled, so it is safe inside re-running render blocks,
 * and a re-mounted table restores its selection from state alone.
 */
fun <T, ID : Any, Inputs : Any, Events : Any, State : Any> RichTable<T, ID>.bindSelectionTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    selectedId: (State) -> ID?,
    input: (T?) -> Inputs,
    emitInitialState: Boolean = true,
) {
    onSelectionChange = { item -> viewModel.trySend(input(item)) }
    registerBinding(
        role = RichTableSelectionRole,
        create = { scope ->
            TableSelectionBinding(scope, this).also { it.collect(viewModel.select(emitInitialState, selectedId)) }
        },
        refresh = { binding ->
            @Suppress("UNCHECKED_CAST")
            (binding as TableSelectionBinding<T, ID>).collect(viewModel.select(emitInitialState, selectedId))
        },
    )
}

private object RichTableSelectionRole

private class TableSelectionBinding<T, ID : Any>(
    private val scope: CoroutineScope,
    private val table: RichTable<T, ID>,
) : BindingHandle {
    private var job: Job? = null

    fun collect(selectedIds: Flow<ID?>) {
        job?.cancel()
        job = scope.launch { selectedIds.collect { selected -> table.select(selected) } }
    }

    override fun dispose() {
        job?.cancel()
        job = null
    }
}
