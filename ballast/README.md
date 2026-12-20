# svd-html-ballast

`svd-html-ballast` is an optional adapter between SVD HTML containers and Copperleaf Ballast ViewModels. It re-exports `svd-html-core` and Ballast Core/ViewModel dependencies, and exposes `svd-html-components` to browser targets for its navigation and rich-table bindings. Use it when the application uses Ballast; core remains usable without it.

The module has JVM, JS, and Wasm targets. Its ViewModel/container integration is intended for browser applications on JS and Wasm. Ballast bindings do not own or cancel the ViewModel: they observe its state while the bound container exists, and their collectors are canceled when the container is disposed.

## Observe state and bind controls

`bind` renders a container from ViewModel state in its own comment-bounded region, so sibling ViewModel bindings update independently without adding wrapper elements. `bindTo` synchronizes a value control with a selected state value and maps committed edits to ViewModel inputs:

```kotlin
div {
    bind(viewModel) { state ->
        +state.title
    }

    textInput {
        bindTo(
            viewModel = viewModel,
            value = { state -> state.name },
            onChange = { name -> ProfileInputs.NameChanged(name) },
        )
    }
}
```

State bindings emit the current state by default. Pass `emitInitialState = false` to `bind`, `bindTo`, or `select` to skip the initial emission. Collection starts asynchronously for container bindings, so the initial value is the state available when collection begins. When working with plain `Flow` state instead of a Ballast ViewModel, core's two-way `bindValue` bindings provide the equivalent control synchronization (see the [core user guide](../guide.md#two-way-value-bindings)).

For value controls, committed changes are sent to the ViewModel in order. The selected ViewModel state remains authoritative and updates the control when the selected value changes. Text inputs and textareas preserve uncommitted edits while state emissions arrive; after a committed input is processed, the latest state is applied. These bindings do not take ownership of the ViewModel or of a parent coroutine scope.

## Reusable state fields

Implement `StateWrapper` to declare state selectors and input mappings once and reuse them across controls:

```kotlin
class ProfileFields(
    override val viewModel: ProfileViewModel,
) : StateWrapper<ProfileInputs, ProfileEvents, ProfileState> {
    val name = field(
        value = { state -> state.name },
        onChange = { name -> ProfileInputs.NameChanged(name) },
    )
}

textInput { bindTo(profileFields.name) }
```

A field holds its ViewModel and mapping functions, not a separate state copy. Each container binding follows that container's lifecycle. Field bindings also emit the initial state by default and accept `emitInitialState = false` when only later updates are wanted.

## Rendering, keys, and events

Within `bind`, `bindItems`, and `bindContent` render boundaries, state-based `bindTo` is reconciled by control identity and binding role. Each `bind(viewModel)` owns only its rendered content, so independently updating sibling bindings and surrounding static content do not invalidate one another. Re-rendering a retained control refreshes its selectors and input mapping rather than adding duplicate collectors. Use stable managed keys for controls that need to retain identity; removing a control, item, or render boundary disposes its own bindings without canceling the shared ViewModel.

Event handlers registered through `onEvent { ... }` or `onClick` are reconciled in render blocks: each pass refreshes the handler instead of stacking another listener. Flow-style event APIs such as `clickedFlow()` and `changedFlow()` remain cold; each collector owns a DOM listener until collection stops. If collecting those flows in a rerendered block, use a reconciled container binding rather than launching a new unmanaged collector on every render.

For values driven by one-shot Ballast events, forward the relevant events from the application's configured `EventHandler` and use the event-aware `bindTo` overload:

```kotlin
textInput {
    bindTo(
        viewModel = viewModel,
        events = forwardedEvents,
        input = { name -> ProfileInputs.NameChanged(name) },
        valueFromEvent = { event ->
            when (event) {
                is ProfileEvents.NameChanged -> event.name
                else -> null
            }
        },
    )
}
```

Every DOM input change is sent to the ViewModel. A non-null value from `valueFromEvent` updates the control without sending another input; `null` ignores unrelated events. Ballast does not expose a general event flow from its ViewModel, so the application is responsible for forwarding the events it wants to reflect into `forwardedEvents`.

## Bind navigation

The `Navigation` component from `svd-html-components` works without a state manager. This module adds `Navigation.bindTo` to synchronize its selected link with a ViewModel selector and convert navigation to a ViewModel input:

```kotlin
val nav = navigation(
    ariaLabel = "Primary",
    items = listOf(NavigationItem("home", "Home", "#home")),
    selectedKey = "home",
)

nav.bindTo(
    viewModel = viewModel,
    selectedKey = { state -> state.screen },
    input = { screen -> AppInputs.ChangeScreen(screen) },
)
```

The adapter prevents the link's default navigation and updates selection from ViewModel state. For ordinary links that should follow their `href`, use `Navigation` directly without this adapter. See the [user guide](../guide.md#navigation) for the navigation API and component lifecycle.

## Bind rich table selection

`RichTable.bindSelectionTo` synchronizes row selection with ViewModel state in both directions: user selection sends an input, and state changes highlight the selected row through `RichTable.select` without re-sending an input. The binding is reconciled, so it is safe inside re-running render blocks — and a re-mounted table (for example after navigating away and back) restores its selection from state alone:

```kotlin
providerTable.bindSelectionTo(
    viewModel = adminViewModel,
    selectedId = { state -> state.selectedProviderId },
    input = { provider -> AdminInputs.SelectProvider(provider?.id, provider?.name) },
)
```

To derive the link groups from ViewModel state as well, pass a `groups` selector to `bindTo`. Each state emission replaces the groups and synchronizes the selected link:

```kotlin
nav.bindTo(
    viewModel = viewModel,
    selectedKey = { state -> state.screen },
    input = { screen -> AppInputs.ChangeScreen(screen) },
    groups = { state -> navigationGroups(state) },
)
```