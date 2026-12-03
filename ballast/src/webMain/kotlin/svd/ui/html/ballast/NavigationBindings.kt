package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import svd.ui.html.containers.Navigation
import svd.ui.html.containers.NavigationGroup

fun <Key : Any, Inputs : Any, Events : Any, State : Any> Navigation<Key>.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    selectedKey: (State) -> Key?,
    input: (Key) -> Inputs,
    emitInitialState: Boolean = true,
    groups: ((State) -> Collection<NavigationGroup<Key>>)? = null,
) {
    onNavigate = { key, event ->
        event.preventDefault()
        viewModel.trySend(input(key))
    }
    if (groups == null) {
        bindValues(viewModel.select(emitInitialState, selectedKey)) { select(it) }
    } else {
        val navigationState = viewModel.select(emitInitialState) { state ->
            groups(state).toList() to selectedKey(state)
        }
        bindValues(navigationState) { (navigationGroups, selected) -> update(navigationGroups, selected) }
    }
}