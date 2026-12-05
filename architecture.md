# Architecture and implementation notes

This is the developer-facing home for rendering, lifecycle, and API design decisions. User-facing core examples are in the [user guide](guide.md); adapter usage remains in the [Ballast guide](ballast/README.md) and [Lucide guide](lucide/README.md).

## Managed components

`Container` is the implementation base and has an internal constructor. `NodeWrapper` is its neutral DOM-node superclass. Applications extend `CustomComponent` for a component-owned structure, or `CustomContainer` when they also need an imperative dynamic-child API; both provide a protected constructor bridge to `Container` without exposing its internal constructor or reconciliation machinery.

`managedComponent` is the supported declarative extension point. It accepts a stable parent-local key, concrete component type, factory, and optional initializer, then delegates to the same managed-child machinery used by built-in DSL builders. `CustomContainer.addChild`, `getChild`, and `removeChild` use that lifecycle machinery for dynamic children; `getChild` deliberately exposes only children added through this API. These children are marked separately so render reconciliation preserves them and cannot accidentally claim or remove them. Removal and owner disposal both dispose the child and its resources. The internal `add` overloads remain implementation details: publishing them would make factory reuse, ownership checks, internal key namespaces, and reconciliation behavior a broad compatibility contract.

The public wrapper requires a nonblank key and validates newly created instances before attaching them. A factory is invoked only when the key/type pair is absent and must return a fresh detached instance of the declared type. The factory-only overload preserves the component's constructor-built tree and does not rerender it on reuse; this suits components that own their structure and use internal bindings for updates. The overload with an `init` callback reruns that declaration in a managed render pass when the component is reused, suitable when the caller owns the child-render declaration. A type change under an existing explicit key fails rather than silently replacing a component. Parent removal and disposal continue to cascade through the normal container lifecycle.

This keeps custom components composable with built-in builders without requiring callers to manage raw DOM insertion or disposal. The `ChatWindow` example in [the guide](guide.md#managed-containers-and-components) exercises the API as an application-defined typed DSL.

`DeckLayout` and `TabPanel` use a component-owned panel host to isolate dynamic views from their fixed layout structure. Views are keyed dynamic children of that host, so selection only toggles the native `hidden` attribute and does not recreate inactive views. `TabPanel` keeps tab buttons in a separate managed tab-list child and synchronizes their ARIA state with the selected panel; removing a tab removes and disposes its view through the same child lifecycle.

## Bindings, scopes, and regions

UI code is written as if it re-renders; the framework reconciles. A *render round* (`renderManagedChildren`) runs a block that declares children, text, and nested bindings; when the block finishes, the framework diffs the declaration against what exists and applies the minimal change: retained children are reused and re-initialized, omitted ones are disposed, new ones are created, and everything is ordered as declared.

Children are identified by a key. An explicit `id` is a key chosen by the author. An unkeyed child gets a *positional key*: a counter that resets at the start of every render round, so the first unkeyed child call in a block matches the first unkeyed child of the previous render, and so on. Position is identity by default; an explicit `id` is required for any child whose *presence* is conditional or whose order can change, because position then lies about identity (the same trade-off React makes with `key`).

Setup code is the degenerate case: a render that never re-runs. Children created outside any render round are permanent and never swept.

### Two ownership concepts

The design separates two kinds of ownership that are easy to conflate:

- **`BindingScope` — subscription ownership.** A ledger of live bindings keyed by `(control identity, role)`. It reconciles *bindings*: a re-declared binding is refreshed in place (its callbacks swap, its subscription keeps running), a new one is created, one that a render pass no longer declares is disposed. Scopes also parent the coroutines that collect flows, so cancellation cascades structurally.
- **`BindingRegion` — DOM ownership.** A wrapper-free range of nodes in a parent container, delimited by comment anchors, with region-prefixed child and text keys. A region reconciles *content*: it sweeps only nodes bearing its own key prefix, so sibling bindings in the same container can never destroy each other's DOM.

Every `bind`/`bindValuesInRegion` call owns one region, and each region has its own `BindingScope`. This is what makes independently updating sibling bindings safe by default: their DOM ranges are disjoint, their binding ledgers are separate, and their render passes cannot invalidate one another.

### Binding kinds

Three reconciliation strategies exist, chosen by how a binding identifies itself:

1. **Reconciled bindings** (`bindTo`, `onEvent`/`onClick`, `bind`, `bindValuesInRegion`) register through `registerBinding` under a *stable role* — the event type, the value-binding role, the view-model identity. Re-registration refreshes: handlers and selector lambdas are swapped, flows are re-subscribed only when their source actually changes. These are safe inside re-running render blocks.
2. **Pinned bindings** (plain `bindValues`) install once per `(control, flow)` and throw on duplicate installation or installation inside an active render pass. They exist for setup code and are deliberately strict: a silently duplicated collector is far worse than an exception.
3. **Collection regions** (`bindItems`) own an anchored range per binding and reconcile items by caller-supplied key: retained keys reuse their wrapper, removed keys dispose it, order follows each emission.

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
- Inside re-running blocks use only reconciled bindings (`bind`, `bindTo`, `onEvent`, `bindItems`, `bindValuesInRegion`); install-once APIs throw there by design.
- Reach for narrowed flows to reduce render work, not to fix rendering behavior — if narrowing changes *correctness*, that is a library bug.