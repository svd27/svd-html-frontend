# SVD HTML user guide

This guide covers the `svd-html-core` API and optional browser modules: `svd-html-components` and `svd-html-commands`. The [Ballast guide](ballast/README.md) and [Lucide guide](lucide/README.md) describe those integrations.

The core and commands modules target JVM, JS, and Wasm; `svd-html-components` targets JS and Wasm. Browser DOM and container APIs are available to JS and Wasm applications. Container extensions such as `addClass`, `className`, and `clickedFlow` are in `svd.ui.html.containers` and may need explicit imports outside that package.

## Module and API classification

Use `svd-html-core` for the HTML DSL, container lifecycle and bindings, semantic/native HTML elements, typed HTML extensions such as `Select` and `EnumSelect`, pure completion narrowing, the JS/Wasm `completionPopup` for `Input` and `TextArea`, and `AppLayout`. Use the optional `svd-html-components` dependency for `Carousel`, `Navigation`, `RichTable`, `BorderLayout`, `StackLayout`, `DeckLayout`, and `TabPanel`. Use `svd-html-commands` for generic trigger matching, command registration and submit interception, completion providers, keymaps, and the JS/Wasm `commandInput` adapter. Both optional modules depend on core; neither adds its APIs to core. Existing Kotlin packages are unchanged; add browser-module dependencies to the JS/Wasm source set when using their APIs. Component stylesheets remain separate resources and must be linked by the host page.

## Command and trigger bindings

The optional `svd-html-commands` module keeps trigger detection, command parsing, host context, and keymap registration outside core. Register multiple triggers and commands with `CommandRegistry`; each trigger can use a different anchor and completion provider. The common registry is testable on JVM, JS, and Wasm, while its `commandInput` adapter composes with the accessible core popup for browser `Input` and `TextArea` controls. See the [commands module guide](commands/README.md) for a complete example and submission semantics.

Use `tooltip(text)` on a container to set its browser-native `title` tooltip. Pass `null` or a blank string to remove it; the tooltip presentation is controlled by the browser.

## Managed containers and components

Managed children created during a render pass are reconciled with the previous pass. Unkeyed children match by call position; children whose presence or order can change should receive a stable managed key, for example `div(id = "profile")`. These managed keys are local to the parent and distinct from an HTML `id` attribute. Children omitted in a later pass are removed and disposed, while retained children are reused.

Use `CustomComponent` for a component-owned structure, then `managedComponent` to compose it with the same lifecycle and reconciliation as built-in builders. The component can receive dependencies in its constructor and build its own internal structure, while its caller supplies only the stable key and component-specific content:

```kotlin
import com.copperleaf.ballast.BallastViewModel
import svd.ui.html.Tag
import svd.ui.html.ballast.bind
import svd.ui.html.containers.Container
import svd.ui.html.containers.CustomComponent
import svd.ui.html.containers.Div
import svd.ui.html.containers.div
import svd.ui.html.containers.form
import svd.ui.html.containers.h2
import svd.ui.html.containers.managedComponent
import web.html.HTMLDivElement

typealias ChatViewModel = BallastViewModel<ChatInputs, ChatEvents, ChatState>

class ChatWindow(
    viewModel: ChatViewModel,
    clientInit: ChatWindow.() -> Unit,
) : CustomComponent<HTMLDivElement>(Tag.Div) {
    private lateinit var bodyContainer: Div

    init {
        div("header") {}.bind(viewModel) { state ->
            h2 { +state.modelLabel }
        }
        bodyContainer = div("body")
        clientInit()
    }

    fun body(init: Div.() -> Unit) {
        bodyContainer.init()
    }
}

fun Container<*>.chatWindow(
    id: String,
    viewModel: ChatViewModel,
    clientInit: ChatWindow.() -> Unit,
): ChatWindow = managedComponent(
    id = id,
    componentType = ChatWindow::class,
    create = { ChatWindow(viewModel, clientInit) },
)

root.chatWindow("chat", chatViewModel) {
    body {
        div("messages") { +"Ready when you are." }
        form("composer") { /* compose the input and send button */ }
    }
}
```

`ChatInputs`, `ChatEvents`, and `ChatState` are the application's Ballast contract types. The key is stable and unique among the parent's managed children; declaring it more than once in a single render pass is an error. The factory must return a fresh, detached component and runs only when that key and type are not already present. This factory-only overload preserves the tree built by the component's constructor; bindings created there keep it up to date. Use the overload with an `init` callback when the parent owns a child-render declaration that should rerun on each declaration. Reusing the key with a different component type is an error. Parent removal and disposal own the component's lifecycle. See [architecture notes](architecture.md#managed-components) for the design contract.

For imperative dynamic children, extend `CustomContainer`. Its `addChild(key, child)` accepts a fresh, detached container, `getChild(key)` looks up only children added through this API, and `removeChild(key)` removes and disposes that child. These children survive render reconciliation and cannot share a key with render-declared children; call the dynamic-child methods outside the container's render pass.

```kotlin
val stack = StackLayout()
val summaryContainer = Div()
stack.addChild("summary", summaryContainer)
stack.getChild("summary") // the same managed container, or null when absent
stack.removeChild("summary") // detaches and disposes the child
```

`StackLayout` from `svd-html-components` is a `CustomContainer` styled as a vertical flex stack with a `1rem` gap. Use its inherited `addChild`, `getChild`, and `removeChild` methods for dynamic content, or use ordinary DSL builders for content declared in a render block. `BorderLayout` is also in the components module; its named region methods reuse dynamic child slots, so a region omitted from a later render remains until explicitly removed with `removeChild("header")`, `removeChild("center")`, or another slot key. The `CustomContainer` base and its lifecycle API remain in core.

`DeckLayout` and `TabPanel` from `svd-html-components` display one keyed view at a time. Views are added as fresh containers, retained when inactive, and disposed when removed or when the deck is disposed. `TabPanel` specializes the deck with accessible tabs; clicking a tab activates its view, Left/Right Arrow moves and activates tabs with wrapping, and Home/End moves to the first/last tab. The selected tab is the only one in the tab sequence, while Enter and Space use the native button activation behavior.

```kotlin
val deck = DeckLayout()
deck.addView("overview", Div().apply { +"Overview" })
deck.addView("activity", Div().apply { +"Recent activity" })
deck.selectView("activity")

val tabs = root.tabPanel("account-tabs", ariaLabel = "Account settings")
tabs.addTab("profile", "Profile", Div().apply { +"Profile settings" })
tabs.addTab("security", "Security", Div().apply { +"Security settings" })
```

Use the stable parent-local keys to select or remove views. `TabPanel.addView` uses the key as its tab label; use `addTab` when the visible label should differ.

The unary `+` text DSL appends a text node at that point in the content. During a managed render pass, text nodes are reconciled by render position, so changed text updates in place and omitted text is removed on the next pass. Use `setText(text)` when the entire content of a container or region should be replaced by plain text.

> **Warning: `setText` is destructive.** Calling `setText` immediately disposes all managed child containers, nested `bindContent` regions, and event/value bindings in the current container or region. Do **not** call `setText("")` at the start of a render block to "clear before rebuilding": managed render passes already remove children omitted from the new pass, and clearing first defeats keyed child reuse (destroying focus, text selection, and nested bindings). Use `setText` for plain-text targets such as `bindContent(status) { setText(it) }`, and use two-way `bindValue` bindings for editable form fields.

`bindValues` and related Flow bindings are lifecycle-bound to their container. Reinstalling a binding with the same role refreshes its applier rather than adding a second collector. Event handlers declared through `onEvent { ... }` or `onClick` are reconciled during renders, so rerendering a control refreshes its handler instead of stacking listeners. The event DSL covers click, double-click, change, input, focus, blur, submit, keyboard, and pointer events. An event handler starts synchronously and continues in its container scope after its first suspension, so calling `preventDefault()` in the handler takes effect before the browser's default action. For example, use `form.onEvent { submit { event -> event.preventDefault(); save() } }` for custom form submission, or `textarea.onEvent { keyDown { event -> ... } }` for keyboard handling. Flow-style event APIs such as `clickedFlow()` are cold flows; each collector adds a DOM listener that is removed when collection stops. Because an unowned collector would stack listeners on every collection, these flows check their collecting context and throw unless it is owned — a reconciled binding such as `bindValues` or `bindTo`, or a container's own component scope, qualifies; a bare `GlobalScope`, ViewModel scope, or ad-hoc scope does not.

Use `bindContent` when a flow renders sibling content that should update independently of other content in the same container. It gives the binding a comment-bounded DOM range and its own reconciliation scope without adding an HTML wrapper; static siblings and other regions remain untouched.

`bindItems` renders a `Flow<Collection<T>>` into a managed region. It reuses item containers by unique key, updates and reorders retained rows, and disposes rows whose keys disappear. Install a collection binding once on a container, outside a render block that may run repeatedly; re-installing it is rejected. Its item render block can be rerun for retained items, so use the reconciled APIs there for handlers and value bindings.

## Two-way value bindings

Editable controls implement `ValueContainer`, which provides two-way bindings between a `Flow` of state and the DOM control without manual `onEvent` wiring:

- `bindValue(values, onValueChange)` on `TextInput`, `PasswordInput`, and `TextArea` (`InputContainer`) reports edits on every `input` event as the user types. On `Select`, it reports edits on `change`.
- `bindInputValue(values, onValueChange, immediate = false)` on `TextInput` or `TextArea` reports edits only on committed `change` events instead of every keystroke.
- `bindTypedValue(values, onValueChange)` on `TypedContainer` (`TypedSelect`, `EnumSelect`) converts between the control's string value and the typed value; unparseable intermediate input is ignored.
- `bindChecked(values, onCheckedChange)` on `Checkbox` synchronizes its Boolean `checked` property.
- `bindSelectedValues(values, onSelectionChange)` on `EnumSelect` synchronizes its `Set<E>` selection in multi-select mode.

Incoming state updates the DOM property only when it differs from the current value, so a state echo of what the user just typed does not move the cursor. If older state arrives while an edit is still being processed by an asynchronous state holder, the control keeps the user's in-flight text; a genuine external state change (such as resetting a form or applying an AI-generated amendment) updates the DOM normally.

Declare two-way bindings once on a stable control and keep the control's DOM alive instead of re-rendering the whole form on every state change:

```kotlin
data class Draft(val title: String, val description: String, val pinned: Boolean)

val draftFlow = MutableStateFlow(Draft("Opening", "A rainy evening.", pinned = false))

div("editor") {
    val title = textInput(id = "title") {
        element.setAttribute("aria-label", "Title")
        bindValue(draftFlow) { title ->
            draftFlow.update { draft -> draft.copy(title = title) }
        }
    }
    textArea(id = "description") {
        element.setAttribute("aria-label", "Description")
        bindValue(draftFlow.map { it.description }.distinctUntilChanged()) { description ->
            draftFlow.update { draft -> draft.copy(description = description) }
        }
    }
    checkbox(id = "pinned") {
        element.setAttribute("aria-label", "Pinned")
        bindChecked(draftFlow.map { it.pinned }.distinctUntilChanged()) { pinned ->
            draftFlow.update { draft -> draft.copy(pinned = pinned) }
        }
    }
    button(id = "reset") {
        element.setAttribute("type", "button")
        +"Reset"
    }.onClick {
        draftFlow.value = Draft("Opening", "A rainy evening.", pinned = false)
    }
}
```

When the same control is re-declared in a managed render pass, its two-way binding refreshes the `onValueChange` callback and flow without stacking DOM listeners or collectors. For Ballast ViewModels, the [Ballast adapter](ballast/README.md) offers the same pattern through `bindTo(viewModel, value, onChange)`.

## Summary sections and semantic classes

`summarySection` from `svd-html-components` creates a managed native `<details>` section with a keyboard-operable `<summary>`, a concise preview, and a content region. The browser owns its expanded state, which is retained when the section is rerendered with the same managed key:

```kotlin
root.summarySection("appearance", label = "Appearance", summaryText = "Silver hair · travel-worn coat") {
    textArea("description") { /* editor content */ }
}
```

Reusable UI exposes semantic multi-class hooks that pair a component type with its role, such as `card character`, `card world`, `carousel image`, `editor section`, and `tag summary`. Use additional classes for modifiers or states (for example, `is-expanded` and `is-active`); prefer native state attributes such as `[open]` when available. Keep component styles in stylesheets rather than inline styles. Link `summary-section.css` from the host page to apply the optional responsive layout and disclosure styling.

## Carousel

`carousel` from `svd-html-components` adds a named `<section>` containing a focusable, horizontally scrollable list of cards and compact previous/next buttons. Supply a stable managed `id`, a non-blank accessible name, and card content; use stable card keys when their presence or order can change:

```kotlin
root.carousel("featured-characters", ariaLabel = "Featured characters") {
    card("alice") {
        article {
            h3 { +"Alice" }
            p { +"A character card." }
        }
    }
    card("bob") {
        article {
            h3 { +"Bob" }
            p { +"Another character card." }
        }
    }
}
```

The cards remain ordinary list items and can contain any HTML DSL content. The optional `carousel.css` stylesheet provides a compact control row, horizontal scrolling, scroll snapping, and reduced-motion behavior; link it from the host page to apply the layout. Native horizontal scrolling remains available when the stylesheet is not linked.

## Navigation

`Navigation` from `svd-html-components` renders a labeled `<nav>` landmark with ordinary links. Its `select` method updates `aria-current="page"`; `onNavigate` receives the original DOM event synchronously, allowing client-side routing to prevent native navigation:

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

Use `NavigationGroup` for separate lists inside one navigation component. Each group is a `<ul>`; set `className` when a group needs a custom CSS selector. Groups can also include optional non-link content in a list item, for example a theme control alongside page links. Navigation has no dependency on a ViewModel; the optional Ballast adapter is described in the [Ballast guide](ballast/README.md).

Call `Navigation.update(groups, selectedKey)` to replace the groups after construction. Existing managed children are reconciled, removed links are disposed, and the optional selected key updates `aria-current`; this supports state-driven navigation such as provider-specific commands.

Set `expandable = true` to place the navigation groups behind a disclosure button. The button uses `expansionLabel` as its visible and accessible label, starts in the state specified by `initiallyExpanded`, and updates `aria-expanded` as it is toggled. Call `setExpanded(Boolean)` to control it programmatically; `isExpanded` reports the current state. Expansion is disabled by default, so existing navigation markup and behavior are unchanged.

```kotlin
val chatMenu = navigation(
    ariaLabel = "Chat actions",
    groups = listOf(
        NavigationGroup<String>(
            content = {
                button(id = "new-chat") {
                    element.setAttribute("type", "button")
                    +"New"
                }
                button(id = "load-chat") {
                    element.setAttribute("type", "button")
                    +"Load"
                }
                button(id = "save-chat") {
                    element.setAttribute("type", "button")
                    +"Save"
                }
            },
        ),
    ),
    expandable = true,
    initiallyExpanded = false,
    expansionLabel = "Chat actions",
)

chatMenu.setExpanded(true)
```

The disclosure button has the `svd-navigation__toggle` class, and the grouped links are in `svd-navigation__submenu`; applications can style these hooks to fit their menu layout. Use `NavigationGroup.content` when submenu entries should be action controls rather than links.

To keep a normal navigation link clickable while placing its actions in an expandable subline, make its group contain exactly one `NavigationItem` and provide `content` for the actions. Give the group a unique `expansionKey`; `isGroupExpanded(key)` and `setGroupExpanded(key, expanded)` expose its state. An optional `expansionHandle` renders inside a keyboard-operable span with `role="button"` before the link; its `data-expanded` attribute reflects the state:

```kotlin
val chatGroup = NavigationGroup(
    items = listOf(NavigationItem("chat", "Chat", "#chat")),
    content = { button { element.setAttribute("type", "button"); +"New chat" } },
    expansionKey = "chat-actions",
    expandable = true,
    initiallyExpanded = false,
    expansionLabel = "Chat actions",
)

val nav = navigation(groups = listOf(chatGroup))
nav.setGroupExpanded("chat-actions", true)
```

## Layouts and themes

`AppLayout` is the core layout and provides a page root with header, start/end aside, main, and footer regions. Its optional `applayout.css` stylesheet supplies a responsive CSS Grid layout for `.applayout`; serve and link it from the host page. `BorderLayout` from `svd-html-components` provides an article with header, start/end aside, center section, and footer; `svd-layout.css` styles it along with `StackLayout`, `DeckLayout`, and `TabPanel`. Styles are not injected automatically. Keep region builder order aligned with reading and keyboard order, and provide accessible names for complementary asides.

Pass `fillViewport = true` to `AppLayout` or `appLayout()` to pin the shell to `100dvh` with `overflow: hidden` (`.applayout--viewport`). `BorderLayout(fillViewport = true)` (`borderlayout--viewport`) fills its parent's height with the same bounded track sizing (`minmax(0, 1fr)`, `min-height: 0`). Header and footer stay visible while `main` (in `AppLayout`), `section.center`, and the start/end asides (in `BorderLayout`) scroll independently: long forms scroll inside the center region, and chat windows with `height: 100%` can bound their own transcript scroll area. Below `48rem`, both layouts return to normal document flow so stacked single-column content is never clipped.

Side asides can opt in to minimization with `startAsideMinimizable = true` or `endAsideMinimizable = true` (both default to `false`, rendering no toggle):

```kotlin
appLayout("shell", fillViewport = true) {
    header { /* primary navigation */ }
    main {
        borderLayout(
            "workspace",
            fillViewport = true,
            endAsideMinimizable = true,
            endAsideLabel = "Inspector",
            endAsideInitiallyMinimized = false,
            onMinimizedChange = { region, minimized -> /* persist if desired */ },
        ) {
            center { /* scrollable form or chat surface */ }
            endAside(ariaLabel = "Inspector") { /* scene, history, details */ }
        }
    }
}
```

Each attached minimizable aside gets a floating `.region-toggle` button wired with `aria-expanded` and `aria-controls`. Collapsing sets `data-minimized`, `inert`, and `aria-hidden` on the aside and `data-minimized-start` / `data-minimized-end` on the root so the track collapses to `0`. On narrow screens (`max-width: 48rem`) a minimizable aside slides in as a drawer with a backdrop; tapping the backdrop or pressing `Escape` collapses it. `startAsideMinimized` / `endAsideMinimized` expose the current state programmatically.

`Theme.mode` controls the document root theme. It defaults to `ThemeMode.SYSTEM`; `LIGHT` and `DARK` set the root `data-theme` and update `color-scheme` for stylesheets that use those conventions:

```kotlin
Theme.mode = ThemeMode.DARK
Theme.mode = ThemeMode.LIGHT
Theme.mode = ThemeMode.SYSTEM
```

Core does not create a selector. Persistence is opt-in: call `Theme.enablePersistence()` during startup to restore and persist the selected mode. Light and dark selections are saved in local storage; choosing system mode removes the saved preference. Pass a `LocalStorageKey<ThemeMode>` to use an application-specific key, and call `Theme.disablePersistence()` to stop future writes without deleting the last saved preference. Link the CSS frameworks and application stylesheets from the host page as usual.

## Browser local storage

`LocalStorage` stores typed values as JSON. Create a key for a serializable type, then use `get`, `put`, and `remove`:

```kotlin
@Serializable
data class Preferences(val compactView: Boolean, val pageSize: Int)

val preferencesKey = localStorageKey<Preferences>("my-app.preferences")
LocalStorage.put(preferencesKey, Preferences(compactView = true, pageSize = 25))
val preferences = LocalStorage.get(preferencesKey)
LocalStorage.remove(preferencesKey)
```

`get` returns `null` when no value exists. Invalid JSON, serialization failures, and browser storage errors are propagated to the caller. Use unique key names per application and avoid storing sensitive data in browser local storage.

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

### Non-modal popovers

`popover` creates a managed native HTML popover, using automatic light dismissal by default. Automatic popovers close on outside interaction or Escape; choose `PopoverMode.MANUAL` when the caller should control dismissal. The browser displays the popover in its top layer, but does not choose its position or size, so provide application-specific CSS. The component requires a modern browser with the HTML Popover API; capability detection and a frontend fallback remain an open library direction in [`goals.md`](goals.md).

```kotlin
val editor = root.popover("prompt-editor") {
    h2 { +"Prompt editor" }
    p { +"Edit this prompt without leaving the conversation." }
}

editor.show()
editor.isOpen // true while the browser displays it
editor.hide()
```

Use a regular button's click handler or a native `popovertarget` attribute to connect a trigger. The popover remains non-modal, so the surrounding page is not made inert; focus management and positioning are the host application's responsibility.

### Type-ahead completion

`narrowCompletionItems` and `moveCompletionActiveIndex` are pure `commonMain` APIs, so candidate matching and keyboard movement can be used and tested on JVM, JS, and Wasm. Matching is case-insensitive and ranks prefix, word-start, substring, then fuzzy-subsequence matches; equal-ranked candidates preserve input order. Candidates have caller-defined unique keys and labels, with optional groups and keywords, and `maxResults` bounds the total visible items.

For browser inputs, `completionPopup` attaches a managed native popover to an existing `Input` or `TextArea`. The caller decides when a trigger is active and which part of the text it spans; the popup supplies that query to the item provider and passes the selected item and span to `onSelect`. It does not write the control value or replace its existing value binding:

```kotlin
data class CommandChoice(
    val name: String,
    val description: String,
    val group: String,
    val keywords: List<String>,
)

val commands = listOf(
    CommandChoice("help", "Show help", "General", listOf("usage", "guide")),
    CommandChoice("retry", "Retry the last response", "Conversation", listOf("again")),
)
val draft = MutableStateFlow("")
val commandInput = root.textInput("command-input") {
    bindValue(draft) { draft.value = it }
}

root.completionPopup(
    id = "command-completion",
    input = commandInput,
    activeSpan = { text, selectionStart, selectionEnd ->
        val beforeCaret = text.substring(0, selectionEnd)
        val triggerStart = beforeCaret.lastIndexOf('/')
        if (selectionStart == selectionEnd && triggerStart >= 0 &&
            beforeCaret.substring(triggerStart).none { it.isWhitespace() }
        ) {
            CompletionSpan(triggerStart, selectionEnd, beforeCaret.substring(triggerStart + 1))
        } else {
            null
        }
    },
    items = { commands },
    keyOf = CommandChoice::name,
    labelOf = CommandChoice::name,
    groupOf = CommandChoice::group,
    keywordsOf = CommandChoice::keywords,
    onSelect = { command, span ->
        val insertion = "/${command.name}"
        val updatedDraft = commandInput.value.replaceRange(span.start, span.endExclusive, insertion)
        commandInput.value = updatedDraft
        draft.value = updatedDraft
        val caret = span.start + insertion.length
        commandInput.element.setSelectionRange(caret, caret)
    },
)
```

The `activeSpan` callback receives the full value and current selection bounds; return `null` when completion is inactive. `CompletionSpan` uses a half-open range and carries the query passed to `items`. Redeclaring the popup with the same managed key updates its providers and callbacks while retaining the popup; keep that key attached to the same input element. The popup listens for input, caret, and composition changes; arrows change the active option, Enter/Tab accept it, and Escape dismisses it without bubbling to a parent dialog. Typing more in the same dismissed span does not reopen it until the callback reports that the span ended. Pointer and touch selection keep focus and caret in the input. The listbox is in the browser's popover top layer, with live result counts, 44px option rows, safe-area padding, and visual-viewport-constrained placement that prefers the space above the control. Call `refresh()` on the returned `CompletionPopup` when the external candidate source changes without an input or caret event.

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

`RichTable` from `svd-html-components` renders a semantic table with sortable headers, optional editable columns, optional row selection, and paged navigation. It keeps only the page returned by its `RichTableDataProvider`; it does not own or sort the collection. Paging and sorting are delegated to the provider, so a backend can execute the query. `SortKey` and `SortDirection` remain serializable common types in core for service contracts.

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

The optional `richtable.css` resource in `svd-html-components` provides table, sorting, editing, and paging styles. Link it from the host page; it is not injected automatically. The component uses a `.richtable` root and styles its direct child `<table>`. It uses Pico theme tokens when available and system colors otherwise, and exposes `--svd-rich-table-*` custom properties for application overrides.

The event DSL includes `doubleClick`, `pointerDown`, `pointerUp`, and `pointerCancel` handlers. The `Tag` API and generic `tag(Tag.X)` builder are available for HTML elements without a dedicated convenience function.