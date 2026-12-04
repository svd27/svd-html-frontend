package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import svd.ui.html.containers.*

fun <C : Container<*>, Inputs : Any, Events : Any, State : Any> C.bind(
    viewModel: BallastViewModel<Inputs, Events, State>,
    changes: C.(State) -> Unit
) = bind(viewModel, true, changes)

fun <C : Container<*>, Inputs : Any, Events : Any, State : Any> C.bind(
    viewModel: BallastViewModel<Inputs, Events, State>,
    emitInitialState: Boolean,
    changes: C.(State) -> Unit
) {
    val values = viewModel.states(emitInitialState)
    val role = bindingRoleForRender(ViewModelBindingRole(viewModel, emitInitialState), values)
    bindValuesInRegion(values, role) { state ->
        changes(state)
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
    val eventControl: Container<*> = control
    control.registerBinding(
        role = ValueBindingRole,
        create = { scope ->
            StateValueBinding<Inputs, Events, State>(
                scope = scope,
                readValue = { control.value },
                writeValue = { control.value = it },
                committedChanges = control::valueChangesFlow,
                liveInput = if (control is InputContainer<*>) {
                    { onInput -> eventControl.mappedEventFlow("input") { onInput() } }
                } else null
            ).also { it.start(viewModel, emitInitialState, value, onChange) }
        },
        refresh = { binding ->
            @Suppress("UNCHECKED_CAST")
            (binding as StateValueBinding<Inputs, Events, State>).refresh(
                viewModel,
                emitInitialState,
                value,
                onChange
            )
        }
    )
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

private object ValueBindingRole

private class ViewModelBindingRole(
    private val viewModel: BallastViewModel<*, *, *>,
    private val emitInitialState: Boolean
) {
    override fun equals(other: Any?): Boolean =
        other is ViewModelBindingRole && viewModel === other.viewModel && emitInitialState == other.emitInitialState

    override fun hashCode(): Int = 31 * viewModel.hashCode() + emitInitialState.hashCode()
}

private class StateValueBinding<Inputs : Any, Events : Any, State : Any>(
    private val scope: CoroutineScope,
    private val readValue: () -> String,
    private val writeValue: (String) -> Unit,
    private val committedChanges: () -> Flow<String>,
    private val liveInput: ((() -> Unit) -> Flow<Unit>)?
) : BindingHandle {
    private lateinit var viewModel: BallastViewModel<Inputs, Events, State>
    private lateinit var value: (State) -> String
    private lateinit var onChange: (String) -> Inputs
    private var stateJob: Job? = null
    private var changesJob: Job? = null
    private var inputJob: Job? = null
    private var sourceGeneration = 0
    private var editGeneration = 0
    private var dirty = false
    private var disposed = false

    fun start(
        viewModel: BallastViewModel<Inputs, Events, State>,
        emitInitialState: Boolean,
        value: (State) -> String,
        onChange: (String) -> Inputs
    ) {
        this.value = value
        this.onChange = onChange
        this.viewModel = viewModel
        inputJob = liveInput?.let { inputFlow ->
            scope.launch {
                inputFlow {
                    editGeneration++
                    dirty = true
                }.collect()
            }
        }
        subscribe(viewModel, emitInitialState)
    }

    fun refresh(
        newViewModel: BallastViewModel<Inputs, Events, State>,
        emitInitialState: Boolean,
        value: (State) -> String,
        onChange: (String) -> Inputs
    ) {
        if (disposed) return
        this.value = value
        this.onChange = onChange
        if (viewModel !== newViewModel) {
            subscribe(newViewModel, emitInitialState)
        } else {
            synchronizeCurrentState()
        }
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        sourceGeneration++
        stateJob?.cancel()
        changesJob?.cancel()
        inputJob?.cancel()
        stateJob = null
        changesJob = null
        inputJob = null
    }

    private fun subscribe(
        newViewModel: BallastViewModel<Inputs, Events, State>,
        emitInitialState: Boolean
    ) {
        sourceGeneration++
        val generation = sourceGeneration
        stateJob?.cancel()
        changesJob?.cancel()
        viewModel = newViewModel
        stateJob = scope.launch {
            newViewModel.states(emitInitialState).collect { state ->
                if (generation == sourceGeneration && !dirty) applyValue(value(state))
            }
        }
        changesJob = scope.launch {
            committedChanges().collect { changedValue ->
                if (generation == sourceGeneration) {
                    val committedEdit = editGeneration
                    newViewModel.sendAndAwaitCompletion(onChange(changedValue))
                    if (generation == sourceGeneration && committedEdit == editGeneration && readValue() == changedValue) {
                        dirty = false
                        synchronizeCurrentState()
                    }
                }
            }
        }
    }

    private fun synchronizeCurrentState() {
        if (disposed || dirty) return
        applyValue(value(viewModel.observeStates().value))
    }

    private fun applyValue(newValue: String) {
        if (!dirty && readValue() != newValue) writeValue(newValue)
    }
}