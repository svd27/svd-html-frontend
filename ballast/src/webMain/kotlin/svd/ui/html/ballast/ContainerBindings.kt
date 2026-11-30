package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import svd.ui.html.containers.Container
import svd.ui.html.containers.ValueContainer

fun <C : Container<*>, Inputs : Any, Events : Any, State : Any> C.bind(
    viewModel: BallastViewModel<Inputs, Events, State>,
    changes: C.(State) -> Unit
) = bind(viewModel, true, changes)

fun <C : Container<*>, Inputs : Any, Events : Any, State : Any> C.bind(
    viewModel: BallastViewModel<Inputs, Events, State>,
    emitInitialState: Boolean,
    changes: C.(State) -> Unit
) {
    bindValues(viewModel.states(emitInitialState)) { state ->
        render { changes(state) }
    }
}

fun <Inputs : Any, Events : Any, State : Any, Value> BallastViewModel<Inputs, Events, State>.select(
    lens: (State) -> Value
): Flow<Value> = select(true, lens)

fun <Inputs : Any, Events : Any, State : Any, Value> BallastViewModel<Inputs, Events, State>.select(
    emitInitialState: Boolean,
    lens: (State) -> Value
): Flow<Value> = states(emitInitialState).map(lens)

fun <C : ValueContainer<*>, Inputs : Any, Events : Any, State : Any> C.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    value: (State) -> String,
    onChange: (String) -> Inputs
) = bindTo(viewModel, true, value, onChange)

fun <C : ValueContainer<*>, Inputs : Any, Events : Any, State : Any> C.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    emitInitialState: Boolean,
    value: (State) -> String,
    onChange: (String) -> Inputs
) {
    bindValues(viewModel.states(emitInitialState)) { state ->
        val newValue = value(state)
        if (this.value != newValue) this.value = newValue
    }
    bindValues(valueChangesFlow().onEach { viewModel.send(onChange(it)) }) {}
}

fun <C : ValueContainer<*>, Inputs : Any, Events : Any, State : Any> C.bindTo(
    field: StateField<Inputs, Events, State>,
    emitInitialState: Boolean = true
) = bindTo(field.viewModel, emitInitialState, field.value, field.onChange)

fun <C : ValueContainer<*>, Inputs : Any, Events : Any, State : Any> C.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    events: Flow<Events>,
    input: (String) -> Inputs,
    valueFromEvent: (Events) -> String?
) {
    bindValues(events.mapNotNull(valueFromEvent)) { newValue ->
        if (value != newValue) value = newValue
    }
    bindValues(valueChangesFlow().onEach { viewModel.send(input(it)) }) {}
}

private fun <Inputs : Any, Events : Any, State : Any> BallastViewModel<Inputs, Events, State>.states(
    emitInitialState: Boolean
): Flow<State> = observeStates().let { if (emitInitialState) it else it.drop(1) }