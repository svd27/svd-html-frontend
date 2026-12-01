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

fun <C, Inputs : Any, Events : Any, State : Any> C.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    value: (State) -> String,
    onChange: (String) -> Inputs
) where C : Container<*>, C : ValueContainer<*> = bindTo(viewModel, true, value, onChange)

fun <C, Inputs : Any, Events : Any, State : Any> C.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    emitInitialState: Boolean,
    value: (State) -> String,
    onChange: (String) -> Inputs
) where C : Container<*>, C : ValueContainer<*> {
    val control = this
    control.bindValues(viewModel.states(emitInitialState)) { state ->
        val newValue = value(state)
        if (control.value != newValue) control.value = newValue
    }
    control.bindValues(control.valueChangesFlow().onEach { viewModel.send(onChange(it)) }) {}
}

fun <C, Inputs : Any, Events : Any, State : Any> C.bindTo(
    field: StateField<Inputs, Events, State>,
    emitInitialState: Boolean = true
) where C : Container<*>, C : ValueContainer<*> =
    bindTo(field.viewModel, emitInitialState, field.value, field.onChange)

fun <C, Inputs : Any, Events : Any, State : Any> C.bindTo(
    viewModel: BallastViewModel<Inputs, Events, State>,
    events: Flow<Events>,
    input: (String) -> Inputs,
    valueFromEvent: (Events) -> String?
) where C : Container<*>, C : ValueContainer<*> {
    val control = this
    control.bindValues(events.mapNotNull(valueFromEvent)) { newValue ->
        if (control.value != newValue) control.value = newValue
    }
    control.bindValues(control.valueChangesFlow().onEach { viewModel.send(input(it)) }) {}
}

private fun <Inputs : Any, Events : Any, State : Any> BallastViewModel<Inputs, Events, State>.states(
    emitInitialState: Boolean
): Flow<State> = observeStates().let { if (emitInitialState) it else it.drop(1) }