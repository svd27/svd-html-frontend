package svd.ui.html.ballast

import com.copperleaf.ballast.BallastViewModel

interface StateWrapper<Inputs : Any, Events : Any, State : Any> {
    val viewModel: BallastViewModel<Inputs, Events, State>

    fun field(
        value: (State) -> String,
        onChange: (String) -> Inputs
    ): StateField<Inputs, Events, State> = StateField(viewModel, value, onChange)
}

class StateField<Inputs : Any, Events : Any, State : Any> internal constructor(
    internal val viewModel: BallastViewModel<Inputs, Events, State>,
    internal val value: (State) -> String,
    internal val onChange: (String) -> Inputs
)