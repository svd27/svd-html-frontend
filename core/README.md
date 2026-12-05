# svd-html-core

`svd-html-core` is the state-management-independent foundation of SVD HTML. It provides typed HTML containers and DSL builders, managed child lifecycles and rendering, DOM event APIs, Flow-based bindings, and reusable browser components. It does not depend on Ballast or on an icon library.

The module has JVM, JS, and Wasm targets. Browser DOM and container APIs are available to the JS and Wasm browser applications; common types such as `SortKey` can also be shared by service contracts. Container extensions such as `addClass`, `className`, and `clickedFlow` are in `svd.ui.html.containers` and may need explicit imports outside that package.

Use `tooltip(text)` on a container to set its browser-native `title` tooltip. Pass `null` or a blank string to remove it; the tooltip presentation is controlled by the browser.

## Rendering and lifecycle

Managed children created during a render pass are reconciled with the previous pass. Unkeyed children match by call position; children whose presence or order can change should receive a stable managed key, for example `div(id = "profile")`. These managed keys are local to the parent and are distinct from an HTML `id` attribute. Children omitted in a later pass are removed and disposed, while retained children are reused.

The unary `+` text DSL appends a text node at that point in the content. During a managed render pass, text nodes are reconciled by render position, so changed text updates in place and omitted text is removed on the next pass. Use `setText(text)` when content should be replaced instead.

`bindValues` and related Flow bindings are lifecycle-bound to their container. Reinstalling a binding with the same role refreshes its applier rather than adding a second collector. Event handlers declared through `onEvent { ... }` or `onClick` are reconciled during renders, so rerendering a control refreshes its handler instead of stacking listeners. Flow-style event APIs such as `clickedFlow()` are cold flows; each collector adds a DOM listener that is removed when collection stops. Because an unowned collector would stack listeners on every collection, these flows check their collecting context and throw unless it is owned — a reconciled binding such as `bindValues` or `bindTo`, or a container's own component scope, qualifies; a bare `GlobalScope`, ViewModel scope, or ad-hoc scope does not.

Use `bindValuesInRegion` when a flow renders sibling content that should update independently of other content in the same container. It gives the binding a comment-bounded DOM range and its own reconciliation scope without adding an HTML wrapper; static siblings and other regions remain untouched.

`bindItems` renders a `Flow<Collection<T>>` into a managed region. It reuses item containers by unique key, updates and reorders retained rows, and disposes rows whose keys disappear. Install a collection binding once on a container, outside a render block that may run repeatedly; re-installing it is rejected. Its item render block can be rerun for retained items, so use the reconciled APIs there for handlers and value bindings.

## Navigation

`Navigation` renders a labeled `<nav>` landmark with ordinary links. Its `select` method updates `aria-current="page"`; `onNavigate` receives the original DOM event synchronously, allowing client-side routing to prevent native navigation:

```kotlin
val nav = navigation(
    ariaLabel = "Primary",
    items = listOf(
        NavigationItem("home", "Home", "#home"),
        NavigationItem("settings", "Settings", "#settings"),
    ),
    selectedKey = "home",
    onNavigate = { key, event ->
        event.preventDefault()
        showScreen(key)
    },
)
```

Use `NavigationGroup` for separate lists inside one navigation component. Each group is a `<ul>`; set `className` when a group needs a custom CSS selector. Groups can also include optional non-link content in a list item, for example a theme control alongside page links. Core navigation has no dependency on a ViewModel; the optional Ballast adapter is described in the [Ballast guide](../ballast/README.md).

Call `Navigation.update(groups, selectedKey)` to replace the groups after construction. Existing managed children are reconciled, removed links are disposed, and the optional selected key updates `aria-current`; this supports state-driven navigation such as provider-specific commands.

## Layouts and themes

`AppLayout` provides a page root with header, start/end aside, main, and footer regions. `BorderLayout` provides an article with header, start/end aside, center section, and footer. The optional `svd-layout.css` stylesheet supplies a responsive CSS Grid layout using the semantic `.applayout` and `.borderlayout` roots, native region elements, and `.start`, `.end`, and `.center` position classes. It is not injected automatically: serve and link it from the host page. Keep region builder order aligned with reading and keyboard order, and provide accessible names for complementary asides.

`Theme.mode` controls the document root theme. It defaults to `ThemeMode.SYSTEM`; `LIGHT` and `DARK` set the root `data-theme` and update `color-scheme` for stylesheets that use those conventions:

```kotlin
Theme.mode = ThemeMode.DARK
Theme.mode = ThemeMode.LIGHT
Theme.mode = ThemeMode.SYSTEM
```

Core does not create a selector or persist the selection. Applications choose the control and persistence policy. Link the CSS frameworks and application stylesheets from the host page as usual.

## Dialogs and forms

`dialog` creates a managed native `<dialog>`. `show()` opens it non-modally, `showModal()` uses the browser's modal top layer, and `close(returnValue)` closes it with an optional result:

```kotlin
val confirmation = root.dialog("confirmation") {
    h2 { +"Delete this item?" }
    p { +"This action cannot be undone." }
}

confirmation.showModal()
confirmation.close("confirmed")
```

Dialogs start closed and their contents follow the managed-container lifecycle; the browser provides native focus handling and Escape-key behavior.

Core forms are independent of Ballast and transport. Register controls with a stable field key, an error container, and an optional validator; validators receive the current field value and all registered values:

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
        onSuccess = { profile -> showProfile(profile) },
    )
}
```

Forms prevent default browser submission synchronously, check native and custom constraints, associate field errors accessibly, and show submission failures in the supplied error container. Submission is suspendable, duplicate submissions are ignored while one is active, and work is canceled when the form is disposed.

Use `enumSelect` for options whose values are an enum; its DSL receiver and selected values retain the enum type. It supports both a single selection (`typeValue`) and native multi-selection (`selectedValues`), with optional labels and disabled values:

```kotlin
enumSelect<UserRole>(multiple = true, optionDisabled = { it == UserRole.USER }) {
    selectedValues = user.roles
}
```

`selectedValuesChangesFlow()` emits the selected enum set when the user commits a change. The caller remains responsible for persisting those values and enforcing any domain rules, such as a required baseline role.

## Provider-driven rich tables

`RichTable` renders a semantic table with sortable headers, optional editable columns, optional row selection, and paged navigation. It keeps only the page returned by its `RichTableDataProvider`; it does not own or sort the collection. Paging and sorting are delegated to the provider, so a backend can execute the query. `SortKey` and `SortDirection` are serializable common types that a service contract can reuse.

```kotlin
@Serializable
data class Person(val id: Int, val name: String, val age: Int)

val peopleTableConfig = RichTableConfig.Builder<Person, Int>().apply {
    caption = "People"
    idOf = Person::id
    columns = listOf(
        richTableColumn(Person::name, rowHeader = true, selectable = true),
        richTableColumn(Person::age, edit = { person, age -> age.toIntOrNull()?.let { person.copy(age = it) } }),
    )
    dataProvider = RichTableDataProvider { request -> peopleRepository.getPage(request) }
    sortKeys = setOf(SortKey("name"), SortKey("age"))
    pageSize = 20
    onEdit = { person -> peopleRepository.update(person) }
    onSelectionChange = { selectedPerson -> showDetails(selectedPerson) }
}.build()

richTable(peopleTableConfig) {
    refresh()
}
```

Provider page indexes are zero-based; the visible page number is one-based. Mark at most one non-editable column `selectable = true` to make its cell content keyboard- and pointer-selectable. `onSelectionChange` receives the selected row or `null` when it is cleared, while the row exposes `aria-selected` for styling. Call `select(id)` to apply a selection programmatically — for example to restore state-driven selection when a screen re-mounts; it never invokes `onSelectionChange`, applies immediately to visible rows, and is re-applied whenever the selected row appears on a later page. Editable property columns enter edit mode on double-click or a 500 ms long press, then use a text input by default. Supply a custom `renderer` or `editor` when needed. Inline edits call `onEdit` and then request the current page again. Call the suspendable `updateRow(item)` for programmatic edits, such as a selected-row detail form: it uses the same `onEdit` persistence callback and rerenders only the matching row if it is visible, without fetching a page. It still invokes `onEdit` when the item is on another page. Custom sort and paging icons can be supplied with `sortIconRenderer` and `pageIconRenderer`; the optional `svd-html-lucide` module is one possible icon source.

Use the typed `checkbox` builder for controls that expose a Boolean `checked` property. It can be combined with `form.onSubmit` to submit role or preference selections.

The optional `richtable.css` provides table, sorting, editing, and paging styles. Link it from the host page; it is not injected automatically. The component uses a `.richtable` root and styles its direct child `<table>`. It uses Pico theme tokens when available and system colors otherwise, and exposes `--svd-rich-table-*` custom properties for application overrides.

The event DSL includes `doubleClick`, `pointerDown`, `pointerUp`, and `pointerCancel` handlers. The `Tag` API and generic `tag(Tag.X)` builder are available for HTML elements without a dedicated convenience function.