package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import svd.ui.html.containers.Navigation

fun <Key : Any, Inputs : Any, Events : Any, State : Any> Navigation<Key>.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    selectedKey: (State) -> Key?,
    input: (Key) -> Inputs,
    emitInitialState: Boolean = true,
) {
    onNavigate = { key, event ->
        event.preventDefault()
        viewModel.trySend(input(key))
    }
    bindValues(viewModel.select(emitInitialState, selectedKey)) { select(it) }
}