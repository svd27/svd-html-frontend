# SVD HTML

A Kotlin Multiplatform HTML UI library split into optional modules:

- `svd-html-core` contains the platform-neutral and browser-facing HTML APIs.
- `svd-html-ballast` exposes Ballast Core/ViewModel dependencies and re-exports core for integration code.
- `svd-html-lucide` provides Lucide SVG icons for JS and Wasm browser applications.

The library has its own Gradle settings, dependency catalog, properties, and wrapper, so it can be built independently of the sample parent project.

### Design goals

The goal is a reactive Kotlin frontend library inspired by KVision and fritz2, while staying close to standard HTML and its browser behavior. The API should make ordinary HTML composition feel natural and support type-safe components such as `Form<User>` and `Select<Platform>`.

The Kotlin wrappers should remain thin and keep per-container data to a minimum, avoiding unnecessary runtime state and memory use in the browser. Reactive behavior should build on lifecycle-bound flows and focused container APIs rather than requiring every value to be wrapped in a heavyweight abstraction. For example, a static class can be assigned with `className = "flex"`; flow-driven class updates can currently use `bindValues(classNames) { className = it }`. A convenience such as `className(classNames)` may be offered later, but is not part of the API yet.

Container convenience APIs such as `className`, `addClass`, and `clickedFlow` are extensions in `svd.ui.html.containers`; import them explicitly or use a package wildcard import when calling them from another package.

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

Event handlers use the same reconciliation. `onEvent { click { ... } }` — and its convenience alias `onClick(handler)` — installs one handler per event type per control; inside `bind` and `bindItems` render blocks each re-render replaces the handler instead of stacking another listener, so handlers are safe on dynamically rendered controls. The flow-style event APIs (`clickedFlow`, `changedFlow`, ...) remain cold flows: each collector installs its own DOM listener, removed when collection stops. Creating them anywhere is harmless, and collecting one through a reconciled binding such as `bindValues` or `bindTo` is safe inside render blocks too; only ad-hoc collection without a reconciled owner would stack listeners on every render.

### Core navigation

`Navigation` is a state-manager-independent component that renders a labeled `<nav>` landmark containing a list of ordinary links. Its `select` method updates `aria-current="page"`; link clicks are delivered synchronously with the original DOM event so applications can call `preventDefault()` before browser navigation when implementing client-side screen changes:

```kotlin
val nav = navigation(
    ariaLabel = "Primary",
    items = listOf(
        NavigationItem("home", "Home", "#home"),
        NavigationItem("settings", "Settings", "#settings")
    ),
    selectedKey = "home",
    onNavigate = { key, event ->
        event.preventDefault()
        showScreen(key)
    }
)
```

The optional `svd-html-ballast` module adds `Navigation.bindTo(viewModel, selectedKey, input)`: it synchronizes the current link from ViewModel state and maps a link activation to an input, preventing the anchor's default navigation. Core remains independent of Ballast; omit the adapter when links should follow their native `href`.

For grouped navigation, pass `NavigationGroup` values instead of a single `items` list. Each group renders as a separate `<ul class="svd-navigation__group">`; a group's optional `className` can be styled independently, and its optional `content` block is placed in a list item for controls that are not links. For example, a header can put a theme selector in its own group and push that group to the inline end with `margin-inline-start: auto`. The original `items` overload remains available for a single group.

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

Within a `bind` render pass, children reconcile by key. A child with an explicit `div(id = "...")` key keeps its identity as long as the key is re-declared: it is reused and updated in place, keyed children omitted from the next pass are removed and disposed, and children are ordered as called. Unkeyed children reconcile **by position**: the first unkeyed child call in a render block matches the first unkeyed child of the previous render, and so on, so ordinary nested markup needs no ids at all. If the element type at a position changes, the old child is replaced. Give an explicit `id` to any child whose *presence* is conditional or whose order can change — otherwise its position shifts and the child after it inherits the wrong identity (losing focus, uncommitted input, and binding subscriptions). These keys are local to the parent and are separate from the element's HTML `id` attribute. Children created in setup code outside any render block keep their identity unconditionally and are never swept by later renders. `viewModel.select { ... }` exposes a state lens as a `Flow` for core bindings such as `bindItems`.

Flow-collecting installs are reconciled like every other binding. `bindValues` (and everything built on it, such as `bindValue`, `bind`, and the event-based `bindTo`) binds a flow to a container under a `role` (the flow instance by default): installing again with the same role refreshes the applier instead of adding a second collector, and installing with a fresh flow instance per render pass disposes the previous collector and replaces it. That makes these calls safe both in setup code and inside re-running `bind` render blocks and `bindItems` item render blocks — a nested `bind` re-subscribes when its enclosing block re-renders. `bindItems` follows the same reconciliation for its items flow, except that re-installing the *same* items flow instance on one container throws, since a collection region cannot refresh in place; re-running with a fresh items flow per render pass disposes the previous region and replaces it rather than duplicating it. Components composed from these primitives inherit the same behavior. One-way styling conveniences (`bindAttribute`, `bindStyle`, `bindBackgroundColor`) have been removed for now and will return in a bind-safe, reconciled form.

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

### Core layouts

The core module provides semantic page and article layouts without requiring Ballast or inline layout styles. `AppLayout` is a `div` page root with optional `header`, start/end `aside`, a single `main`, and `footer`. `BorderLayout` is an `article` with optional `header`, start/end `aside`, a `section` center, and `footer`:

```kotlin
Application("app", ::AppLayout) {
    header { +"Application" }
    startAside {
        element.setAttribute("aria-label", "Primary navigation")
        +"Navigation"
    }
    main {
        borderLayout {
            header { +"Article heading" }
            center { +"Article content" }
        }
    }
    footer { +"Application footer" }
}
```

Both layouts use stable `svd-app-layout*` or `svd-border-layout*` CSS classes and fixed local managed keys for their regions. Omitted regions are removed on the next successful managed render, and retained regions are reused. The `Application(id, rootFactory) { ... }` overload keeps the root type in the initializer; the existing `Application(id) { ... }` overload still creates a `Div` root.

The optional `svd-layout.css` stylesheet supplies a CSS Grid arrangement and stacks the regions below `48rem`. Serve and link the stylesheet from the host page; it is not injected into the document, so application stylesheets can override it. The default visual mobile order is header, start aside, main/center, end aside, footer; call region builders in that same order to keep reading and keyboard order aligned. `AppLayout` should contain the page's only visible `main`; give each `aside` an accessible name when it represents a complementary landmark, for example with `aria-label`.

### Core themes

`Theme.mode` controls the page theme on the document root. It defaults to `ThemeMode.SYSTEM`; system mode removes the root `data-theme` override and allows the browser and stylesheets to follow the user's system preference. `LIGHT` and `DARK` set `<html data-theme="light">` or `<html data-theme="dark">` and update `color-scheme`, which works with frameworks such as Pico CSS and Blades that use `data-theme`:

```kotlin
Theme.mode = ThemeMode.DARK
Theme.mode = ThemeMode.LIGHT
Theme.mode = ThemeMode.SYSTEM
```

Use the ordinary `select` and `onEvent { change { ... } }` APIs to expose these modes in an application selector. For example, option values can use `ThemeMode.value`, and `ThemeMode.fromValue(select.value)` maps a selection back to a mode. The framework does not inject a selector or persist the user's choice; applications can choose their own control and persistence policy.

### Core dialogs

`dialog` creates a managed native `<dialog>`. Use `show()` for a non-modal dialog, or `showModal()` to put it in the browser's modal top layer; `close(returnValue)` closes it and optionally provides a result string:

```kotlin
val confirmation = root.dialog("confirmation") {
    h2 { +"Delete this item?" }
    p { +"This action cannot be undone." }
}

confirmation.showModal()
confirmation.close("confirmed")
```

The dialog starts closed, and its content participates in the normal managed-container lifecycle. The browser handles native dialog behavior such as modal focus management and Escape-key dismissal.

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

The form prevents the browser's default submission synchronously, validates native constraints on inputs, selects, and textareas plus custom validators, and shows field errors on blur or submit. Errors are associated with their controls using `aria-describedby` and `aria-invalid`; input changes clear stale field and submission errors. `submit` is a suspend callback returning `Result<T>`; failures are displayed in the supplied form-level container, while successes are passed to `onSuccess`. Thrown failures are also displayed, cancellation propagates, duplicate submissions are ignored while one is running, re-registering a field key replaces the previous registration (so forms are safe inside re-running render blocks), and removing a managed field unregisters it. Submission work is canceled when the form is disposed.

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

The `select` extension is provided by `svd-html-ballast`; `bindItems` itself lives in `svd-html-core` and accepts any `Flow<Collection<T>>`. Keys must be unique within each emission. The binding is canceled with its parent container, and its anchored region keeps unrelated siblings and other collection bindings in place. The item render block runs for every retained item on each emission; event handlers and other reconciled bindings installed there are refreshed on each run, while non-reconciled one-time setup still belongs outside it. Installing `bindItems` twice with the same flow on one container throws; do not call it from a re-running `bind` block (see the install-once rule above).

### Core rich tables

`RichTable` renders a captioned HTML table with scoped column headers, optional row headers, editable property columns, span-based sortable headers, and link-based pagination. Sort spans are keyboard-operable with Enter and Space; paging links prevent browser navigation and expose disabled state accessibly. The navigation also includes a positive-integer page-size input that resets to the first page when changed. The table keeps only the current returned page: sorting and paging are sent to a `RichTableDataProvider`, which returns a `RichTablePage` in the order chosen by the backend. `SortKey` and `SortDirection` are serializable common types, so a service contract can use the same sort-key representation without coupling the table to RPC:

```kotlin
@Serializable
data class Person(val id: Int, val name: String, val age: Int)

val peopleTableConfig = RichTableConfig.Builder<Person, Int>().apply {
    caption = "People"
    idOf = Person::id
    columns = listOf(
        richTableColumn(
            Person::name,
            rowHeader = true,
            edit = { person, name -> person.copy(name = name) }
        ),
        richTableColumn(Person::age)
    )
    dataProvider = RichTableDataProvider { request -> peopleRepository.getPage(request) }
    sortKeys = setOf(SortKey("name"), SortKey("age"))
    pageSize = 20
    onEdit = { person -> peopleRepository.update(person) }
}.build()

richTable(peopleTableConfig) {
    refresh()
}
```

`peopleRepository.getPage` should translate the request into its own service contract and return the resulting rows and page metadata in a `RichTablePage`; the table never reorders them. Page indexes in provider requests are zero-based, while the visible page number is one-based. A property column with `edit` is display-only until double-clicked or long-pressed (500 ms); it then shows a default text input. Supply `renderer = { value -> ... }` to render custom display content, or `editor = { person, onUpdate -> ... }` to build a custom editor component and send updated rows through `onUpdate`. Edits are committed on the input's `change` event; return `null` from `edit` to reject a value. The `onEdit` suspend callback completes before the table requests the current page again. Custom keyed columns can use `richTableColumn(key, header) { item, onUpdate -> ... }`; an optional `editor` builder enables the same double-click/long-press transition, and calling `onUpdate` submits the edited row through the same update-and-refresh path.

The optional `sortIconRenderer` in `RichTableConfig.Builder` renders inside a managed span for each sortable header. It is called with `null` when the column is not currently sorted, or with the active `SortDirection`; use that state to render an unsorted, ascending, or descending indicator. `pageIconRenderer` optionally renders an icon in each paging link and receives `RichTablePageControl.PREVIOUS` or `RichTablePageControl.NEXT`. Core does not depend on an icon library, so applications can provide text, custom markup, or an optional module such as `svd-html-lucide`.

The optional `richtable.css` stylesheet provides default table, sorting, editing, and paging styles. Its colors use Pico tokens when available and system colors otherwise, so it follows the selected theme. Link it from the host page; it is not injected automatically, and its `--svd-rich-table-*` custom properties can be overridden by application CSS.

The event-handler DSL includes `doubleClick`, `pointerDown`, `pointerUp`, and `pointerCancel` handlers for gesture-driven components. Existing `Tag` values cover the elements needed by the table/editor API, and `tag(Tag.X)` can create any tag without a dedicated convenience builder.

### Lucide icons

The optional `svd-html-lucide` module currently includes a small initial icon selection from Lucide `1.86.0` and depends on core. Import `svd.ui.html.lucide.*` to use the managed `lucideIcon` extension. Its `ArrowUpDown`, `ArrowUp`, and `ArrowDown` icons can be supplied to `sortIconRenderer` for unsorted, ascending, and descending states:

```kotlin
div {
    lucideIcon(LucideIcons.Search, size = 20, className = "toolbar-icon")
    lucideIcon(LucideIcons.X, label = "Close")
}
```

Icons are static SVG markup, so no script, stylesheet, network request, or application startup initialization is needed. Icons are hidden from assistive technology by default; provide a nonblank `label` to render a named image. Each helper call creates a managed `Span`; the SVG descendants are inserted as trusted literal markup and are not managed containers. The included definitions and license notices are in `lucide/`.

Compile the browser targets from this directory with:

```powershell
.\gradlew.bat :svd-html-core:compileKotlinJs :svd-html-core:compileKotlinWasmJs
```