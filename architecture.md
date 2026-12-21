# Architecture and implementation notes

This is the developer-facing home for rendering, lifecycle, and API design decisions. User-facing core examples are in the [user guide](guide.md); adapter usage remains in the [Ballast guide](ballast/README.md) and [Lucide guide](lucide/README.md).

`svd-html-core` owns the cross-platform HTML DSL, lifecycle, bindings, typed controls and extensions, and the `AppLayout` exception. The dependent `svd-html-components` module targets JS/Wasm and owns reusable browser components and layouts, including `Carousel`, `Navigation`, `RichTable`, `BorderLayout`, `StackLayout`, `DeckLayout`, and `TabPanel`.

## Managed components

`Container` is the implementation base and has an internal constructor. `NodeWrapper` is its neutral DOM-node superclass. Applications extend `CustomComponent` for a component-owned structure, or `CustomContainer` when they also need an imperative dynamic-child API; both provide a protected constructor bridge to `Container` without exposing its internal constructor or reconciliation machinery.

`managedComponent` is the supported declarative extension point. It accepts a concrete component type, factory, optional initializer, and optional stable parent-local key, then delegates to the same managed-child machinery used by built-in DSL builders. Keyed declarations support conditional presence and reordering; unkeyed declarations use render position. `CustomContainer.addChild`, `getChild`, and `removeChild` use that lifecycle machinery for dynamic children; `getChild` deliberately exposes only children added through this API. `renderChild` lets a custom container update a persistent dynamic slot during its render pass. These children are marked separately so render reconciliation preserves them and cannot accidentally claim or remove them. Removal and owner disposal both dispose the child and its resources. The internal `add` overloads remain implementation details: publishing them would make factory reuse, ownership checks, internal key namespaces, and reconciliation behavior a broad compatibility contract.

The keyed overload requires a nonblank key; all factory overloads validate newly created instances before attaching them. A factory is invoked only when the requested identity/type pair is absent and must return a fresh detached instance of the declared type. The factory-only overload preserves the component's constructor-built tree and does not rerender it on reuse; this suits components that own their structure and use internal bindings for updates. The overload with an `init` callback reruns that declaration in a managed render pass when the component is reused, suitable when the caller owns the child-render declaration. A type change under an existing explicit key fails rather than silently replacing a component. Parent removal and disposal continue to cascade through the normal container lifecycle.

This keeps custom components composable with built-in builders without requiring callers to manage raw DOM insertion or disposal. The `ChatWindow` example in [the guide](guide.md#managed-containers-and-components) exercises the API as an application-defined typed DSL.

`DeckLayout` and `TabPanel` in `svd-html-components` use a component-owned panel host to isolate dynamic views from their fixed layout structure. Views are keyed dynamic children of that host, so selection only toggles the native `hidden` attribute and does not recreate inactive views. `TabPanel` keeps tab buttons in a separate managed tab-list child and synchronizes their ARIA state with the selected panel; removing a tab removes and disposes its view through the same child lifecycle.

`AppLayout` and `BorderLayout` share `MinimizableRegions` from core for opt-in collapsible side asides. The controller attaches unkeyed, permanent toggle buttons and a backdrop to the layout root so render passes over the layout's keyed regions never sweep them, and observes direct children so toggles hide when an optional aside is omitted. Collapsed state is expressed with `data-minimized` / `data-minimized-*` attributes plus `inert` and `aria-hidden`, keeping stylesheets focused on semantic element and state selectors without icon-library dependencies.

## Type-ahead completion

`narrowCompletionItems`, `CompletionGroup`, `NarrowedCompletion`, `CompletionMatchKind`, `CompletionSpan`, and `moveCompletionActiveIndex` live in `commonMain`. They provide deterministic case-insensitive prefix/word-start/substring/subsequence ranking, stable tie ordering, optional grouping and keywords, a result cap, and pure movement with wrapping or clamping. Keeping this logic independent of the DOM lets applications test and reuse candidate behavior on JVM as well as browser targets.

The JS/Wasm `completionPopup` builder in `webMain` attaches a `CompletionPopup<T>` through `managedComponent` beside an existing `Input` or `TextArea`; it never owns the control's value or binding. Redeclaring the popup with the same managed key updates its provider and callbacks while retaining the component instance; that key must continue to refer to the same input element. The consumer supplies active-span detection, item retrieval, unique keys, labels, optional group/keyword selectors, and a selection callback that receives the matched item and half-open replacement span. The component listens for input, caret, composition, keyboard, pointer, window resize, and scroll events, and disposes those listeners with its managed lifecycle. Native automatic popover behavior provides top-layer rendering and light dismissal; the component adds combobox/listbox ARIA state, a separate polite status region, escape suppression for the current span, and viewport/safe-area constrained positioning.

Option nodes are declared as managed children of the listbox. Their synchronous pointer handlers are attached directly and explicitly removed when option content is reconciled, avoiding a requirement for an application coroutine scope merely to hover or select a result. Input and window listeners are also owned by the completion component and removed on disposal. The component intentionally leaves trigger parsing and replacement text to its caller; the optional commands module composes it with a generic trigger engine and dispatches input events so existing value bindings observe accepted completions.

## Optional command module

`svd-html-commands` depends on core and keeps generic trigger and command logic out of `svd-html-core`. Its `commonMain` registry owns anchored trigger matching, completion sessions, argument parsing, command registration, and platform-normalized keymaps. Providers can supply synchronous values, suspending queries, or a `Flow`; the browser adapter reads the first candidate list for each input/caret refresh so asynchronous sources do not outlive a superseded query.

The JS/Wasm `commandInput` builder composes the existing managed `CompletionPopup` with an `Input` or `TextArea`; it does not introduce another popup or ARIA implementation. On selection it replaces the active span, restores the caret, and dispatches a typed `input` event so core two-way value bindings observe the edit. The host receives sealed `CommandEvent`s and supplies context to command handlers. Known commands are intercepted only when the submitted text is a command (or only blank lines precede it); unknown commands and drafts with preceding prose pass through unchanged. Keymap IDs remain host actions rather than introducing application-specific ViewModel or Ballast dependencies.

## Bindings, scopes, and regions

UI code is written as if it re-renders; the framework reconciles. A *render round* (`renderManagedChildren`) runs a block that declares children, text, and nested bindings; when the block finishes, the framework diffs the declaration against what exists and applies the minimal change: retained children are reused and re-initialized, omitted ones are disposed, new ones are created, and everything is ordered as declared.

Children are identified by a key. An explicit `id` is a key chosen by the author. An unkeyed child gets a *positional key*: a counter that resets at the start of every render round, so the first unkeyed child call in a block matches the first unkeyed child of the previous render, and so on. Position is identity by default; an explicit `id` is required for any child whose *presence* is conditional or whose order can change, because position then lies about identity (the same trade-off React makes with `key`).

Setup code is the degenerate case: a render that never re-runs. Children created outside any render round are permanent and never swept.

### Two ownership concepts

The design separates two kinds of ownership that are easy to conflate:

- **`BindingScope` — subscription ownership.** A ledger of live bindings keyed by `(control identity, role)`. It reconciles *bindings*: a re-declared binding is refreshed in place (its callbacks swap, its subscription keeps running), a new one is created, one that a render pass no longer declares is disposed. Scopes also parent the coroutines that collect flows, so cancellation cascades structurally.
- **`BindingRegion` — DOM ownership.** A wrapper-free range of nodes in a parent container, delimited by comment anchors, with region-prefixed child and text keys. A region reconciles *content*: it sweeps only nodes bearing its own key prefix, so sibling bindings in the same container can never destroy each other's DOM.

Every `bind`/`bindContent` call owns one region, and each region has its own `BindingScope`. This is what makes independently updating sibling bindings safe by default: their DOM ranges are disjoint, their binding ledgers are separate, and their render passes cannot invalidate one another.

### Binding kinds

Two binding categories are relevant here:

1. **Reconciled bindings** (`bindTo`, `bindValues`, `onEvent`/`onClick`, `bind`, `bindContent`) register through `registerBinding` under a *stable role* — the event type, the value-binding role, or the view-model identity. Re-registration refreshes callbacks and only re-subscribes when the flow source changes. These are safe inside re-running render blocks.
2. **Collection bindings** (`bindItems`) install once per container and flow, and reject duplicate installation. Each owns an anchored range and reconciles items by caller-supplied key: retained keys reuse their wrapper, removed keys dispose it, and order follows each emission.

### Value updates and content rendering

`bindValues` updates an existing container from each flow value, typically changing its text, attributes, or properties. `bindContent` is for callbacks that declare dynamic child content; it reconciles each emission in an independently managed, wrapper-free range so static siblings and other content bindings remain untouched. The old `bindValuesInRegion` name exposed the region implementation detail rather than the user's intent, so it is deprecated as an alias for `bindContent`.

The intended choice is based on what the callback does: update an existing element, or render child content. The library should remove complexity from HTML programming without adding too much mental ballast through library-specific concepts; names should express that user intent, while regions and scopes stay implementation details.

There is no heuristic for deciding whether a region is needed. A callback can start with empty content and later declare children, so inferring ownership from its effects would make behavior depend on emissions. The explicit `bindValues`/`bindContent` distinction keeps the contract stable and avoids paying region bookkeeping for value-only updates.

Examples and focused test scenarios for this distinction are planned in [`user-guide-plans.md`](user-guide-plans.md); update the user guide there after the API settles further.

Two-way value bindings (`ValueContainer.bindValue`/`bindInputValue`, `TypedContainer.bindTypedValue`, `Checkbox.bindChecked`, and `EnumSelect.bindSelectedValues`) combine a state collector and a DOM listener under one reconciled binding role. They write to the DOM only when the state value differs from the control's current value, and track the last locally reported edit so pre-edit state echoes do not clobber in-flight typing while external state updates still apply. This lets forms keep a stable control tree instead of calling the destructive `setText("")` before rebuilding; `setText` remains a plain-text replacement that disposes the region's children and bindings.

### Nested bindings and refresh semantics

A binding declared inside another binding's render block (a detail view inside a screen binding) is re-declared on every parent emission. Its role is positional (`bindingRoleForRender`), so the same declaration site always maps to the same ledger entry. On re-declaration the binding is *refreshed*: the new lambdas — which close over the parent's new state — replace the old ones, the region moves to its declaration position, and the latest value is re-rendered. The subscription itself is not restarted.

This means a parent emission re-runs nested render code. That is a performance consideration, never a correctness one: with the stability invariant below, re-rendering unchanged structure produces no DOM mutations. Narrowing the parent's flow (`select` + `distinctUntilChanged`, or a lens overload) is an optimization users may reach for — it must never be required to avoid flicker, duplication, or lost focus.

### The stability invariant

**Reconciliation must be mutation-minimal.** Moving an attached DOM node — even "back to the same place" — removes and reinserts it: focus and text selection die, CSS transitions restart, and mutation observers fire. Because bound regions re-render on every emission, any unconditional `insertBefore` turns every state change into visible churn (the classic symptom: a selection that "only appears after another click" because the click's re-render destroyed focus).

Therefore:

- Reordering walks the declared entries in reverse with a `next` cursor and calls `insertBefore(node, next)` only when `node.nextSibling !== next`. When the order is already correct — the common case — zero nodes move.
- Rendered text nodes are written only when their content changed.
- Region moves (`moveBefore`) are skipped when the region is already immediately before the target.

Any new reconciliation path must preserve this invariant. A render of identical output must be a DOM no-op.

### Lifecycle and cleanup

Disposal cascades structurally, and each binding cleans up only its own resources: disposing a region cancels its collection jobs, disposes its binding ledger, removes its managed children, text nodes, and nested regions, and detaches its anchors — siblings are untouched. Removing a managed child from the DOM disposes it (via the container's mutation observer), which cascades into its regions and bindings. A conditionally rendered nested binding therefore appears and disappears cleanly as its declaration site enters and leaves the parent's render block.

### Rules of thumb for application code

- Write components as plain nested factories; they work at setup, inside `bind`, and inside `bindItems` unchanged.
- Give an explicit `id` to children whose presence is conditional or whose order changes; leave everything else unkeyed.
- Inside re-running blocks use reconciled bindings (`bind`, `bindTo`, `bindValues`, `bindContent`, `onEvent`). Install `bindItems` outside re-running blocks; it rejects duplicate installation by design.
- Reach for narrowed flows to reduce render work, not to fix rendering behavior — if narrowing changes *correctness*, that is a library bug.