# SVD HTML

A Kotlin Multiplatform HTML UI library split into two modules:

- `svd-html-core` contains the platform-neutral and browser-facing HTML APIs.
- `svd-html-ballast` exposes Ballast Core/ViewModel dependencies and re-exports core for integration code.

The library has its own Gradle settings, dependency catalog, properties, and wrapper, so it can be built independently of the sample parent project.

### Design goals

The goal is a reactive Kotlin frontend library inspired by KVision and fritz2, while staying close to standard HTML and its browser behavior. The API should make ordinary HTML composition feel natural and support type-safe components such as `Form<User>` and `Select<Platform>`.

The Kotlin wrappers should remain thin and keep per-container data to a minimum, avoiding unnecessary runtime state and memory use in the browser. Reactive behavior should build on lifecycle-bound flows and focused container APIs rather than requiring every value to be wrapped in a heavyweight abstraction. For example, a static class can be assigned with `className = "flex"`; flow-driven class updates can currently use `bindValues(classNames) { className = it }`. A convenience such as `className(classNames)` may be offered later, but is not part of the API yet.

Container convenience APIs such as `className`, `bindAttribute`, and `clickedFlow` are extensions in `svd.ui.html.containers`; import them explicitly or use a package wildcard import when calling them from another package.

The core module is intended to remain independent of state-management libraries. Ballast support is optional and provided by `svd-html-ballast`, so applications can choose it without making the core HTML API depend on Ballast.

The Ballast module provides lifecycle-bound container bindings in its browser source set:

```kotlin
div {
    bind(viewModel) { state ->
        +state.title
    }

    textInput {
        bindTo(
            viewModel = viewModel,
            value = { state -> state.name },
            onChange = { name -> ProfileInputs.NameChanged(name) }
        )
    }
}
```

`bind` observes the ViewModel's state, including its current value once when collection starts, and updates the
container until it is disposed. State-based `bindTo` and `select` also deliver the current state by default. Pass
`emitInitialState = false` to any of them to skip that first value for each subscription and receive only subsequent
state updates. Collection starts asynchronously for container bindings, so the current value is the one at subscription
time. State-based `bindTo` sends each committed value change to the ViewModel in order and waits for that input to
complete; ViewModel state is authoritative and updates the input when its selected value changes. The bindings are
canceled with the container, but they do not cancel or own the ViewModel.

Within `bind` and `bindItems` render boundaries, a retained control's state-based `bindTo` is reconciled by control
identity and binding role. Re-running a render refreshes the selector and input-mapping callbacks instead of installing
duplicate collectors; registering the same role twice for one control in one pass fails clearly. Give controls stable
managed keys so the same control instance is retained. Removing a control, item, or boundary disposes its bindings
without canceling the shared parent scope or ViewModel. Text inputs and textareas keep uncommitted edits while state
changes arrive; after a committed change finishes processing, the binding reapplies the latest state. Replacing the
ViewModel cancels the old subscription, though an input already accepted by the old ViewModel may still be processed.

For reusable field selectors and input mappings, implement `StateWrapper` and declare fields once:

```kotlin
class ProfileFields(
    override val viewModel: ProfileViewModel
) : StateWrapper<ProfileInputs, ProfileEvents, ProfileState> {
    val name = field(
        value = { state -> state.name },
        onChange = { name -> ProfileInputs.NameChanged(name) }
    )
}

textInput { bindTo(profileFields.name) }
```

Each field holds its ViewModel and mapping functions, so it can be reused by multiple containers. It does not own the ViewModel or its lifecycle; each container binding is disposed with that container. Field values come from state, so one-shot events are not needed to synchronize ordinary values. The `emitInitialState` option is also available on field bindings.

```kotlin
bind(viewModel, emitInitialState = false) { state -> +state.title }
```

Within a `bind` render pass, `div(id = "...")` reuses a child by its key, updates it in place, removes keyed children omitted from the next pass, and orders them as called. These keys are local to the parent and are separate from the element's HTML `id` attribute. `viewModel.select { ... }` exposes a state lens as a `Flow` for core bindings such as `bindItems`.

For values driven by one-shot ViewModel events, pass a `Flow` that the application's existing event handling forwards:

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
        }
    )
}
```

Every DOM input change is sent to the ViewModel in order. A non-null value returned by `valueFromEvent` updates the input without sending an input back; return `null` to ignore unrelated events. Ballast does not expose a general event flow from its ViewModel, and its one-shot event handling is owned by the configured `EventHandler`, so the application must forward the relevant events into `forwardedEvents`.

### Core forms

The core module provides a Ballast- and transport-independent form container. Register value controls with a stable key and an error container; custom validators receive the current field value and a map of all registered values, which supports cross-field checks:

```kotlin
form {
    val formError = div {}
    val email = textInput { element.required = true }
    val emailError = div {}

    field("email", email, emailError) { value, _ ->
        if ('@' !in value) "Enter a valid email address." else null
    }

    onSubmit(
        error = formError,
        submit = { profileService.save(email.value) },
        onSuccess = { profile -> showProfile(profile) }
    )
}
```

The form prevents the browser's default submission synchronously, validates native constraints on inputs, selects, and textareas plus custom validators, and shows field errors on blur or submit. Errors are associated with their controls using `aria-describedby` and `aria-invalid`; input changes clear stale field and submission errors. `submit` is a suspend callback returning `Result<T>`; failures are displayed in the supplied form-level container, while successes are passed to `onSuccess`. Thrown failures are also displayed, cancellation propagates, duplicate submissions are ignored while one is running, and removing a managed field unregisters it. Submission work is canceled when the form is disposed.

### Core collection bindings

The core module can bind any `Flow` of collections without depending on Ballast. Each item gets a caller-created wrapper that is reused by key, updated for retained keys, removed and disposed when its key disappears, and reordered to match each emission:

```kotlin
div {
    div { +"Items" }

    bindItems(
        items = viewModel.select { state -> state.items },
        key = { item -> item.id },
        wrap = { Div() }
    ) { item ->
        div(id = "name") { +item.name }
        div(id = "color") { +item.color.toString() }
    }
}
```

The `select` extension is provided by `svd-html-ballast`; `bindItems` itself lives in `svd-html-core` and accepts any `Flow<Collection<T>>`. Keys must be unique within each emission. The binding is canceled with its parent container, and its anchored region keeps unrelated siblings and other collection bindings in place. The item render block runs for every retained item on each emission, so install listeners or other one-time setup outside it.

Compile the browser targets from this directory with:

```powershell
.\gradlew.bat :svd-html-core:compileKotlinJs :svd-html-core:compileKotlinWasmJs
```