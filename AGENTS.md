# svd-html-frontend — agent guidance

Standalone Kotlin Multiplatform library for browser UIs with managed, typed
HTML containers (targets: JVM, JS, Wasm). The parent `svd-parent/AGENTS.md`
applies (Kotest, coding guidelines, build/verification rules); this file adds
library-specific direction.

## Documentation

[`README.md`](README.md) is the gentle introduction and documentation hub.
[`guide.md`](guide.md) contains core API usage, while [`architecture.md`](architecture.md)
is the developer-facing home for implementation decisions. The module READMEs
(`core/README.md`, `ballast/README.md`, `lucide/README.md`) describe module
boundaries and integrations. Keep public API documentation current when a
change alters a module's behavior.

[`goals.md`](goals.md) records the library's architectural direction and
suggested future integrations.

## Module boundaries

- `core` — the HTML DSL, container lifecycle/rendering, browser event and
  Flow bindings, semantic components. Must stay independent of any
  state-management library and icon set; new integrations go into their own
  module.
- `ballast` — optional adapter for Copperleaf Ballast; re-exports core.
- `lucide` — optional Lucide icons; depends on core, no startup init.
- `indexdb` (`svd-indexeddb`) — IndexedDB wrapper; no dependency on core,
  own coordinates (`svd.indexeddb`), designed for standalone publication.
  See [`indexdb/goals.md`](indexdb/goals.md).

APIs stay close to standard HTML. Add typed builders for commonly used
elements to the library; the generic `tag()` helper is for uncommon elements.
Browser-only APIs belong in JS/Wasm source sets, keeping `commonMain`
platform-neutral (JVM target must keep compiling).

## Layout and scrolling contract

- Prefer semantic HTML structure (`header`, `nav`, `main`, `aside`, `section`,
  `article`, `footer`, `form`) and the library's layout containers
  (`AppLayout`, `BorderLayout`, `StackLayout`, `DeckLayout`) over generic `div`
  scaffolding. Write CSS with semantic element and state selectors (`header`,
  `aside`, `section`, `[hidden]`, `[aria-expanded]`, `[data-minimized]`);
  introduce classes only where justified (for example the layout root or a
  floating toggle button), never as magic utility names.
- Layouts must handle sizing, scrolling, and desktop/mobile responsive
  behavior out of the box. A viewport-filling shell keeps header/footer visible
  while main and side regions scroll; split and center layouts must bound their
  content track (`minmax(0, 1fr)`, `min-height: 0`, `overflow: auto` on the
  scroll region) so consumers do not have to wire up `height: 100%` /
  `min-height: 0` chains or per-screen layout media queries themselves.
- When a consumer needs a layout behavior the library lacks (such as a
  bounded split view with a pinned footer/composer), extend the library
  component and its stylesheet instead of relying on consumer-side
  `position: fixed` or magic `100dvh` offset calculations.

## Consumers

`svd-ai-rp` consumes this library as `svd.html:svd-html-*:0.1.0-SNAPSHOT`
via Gradle composite-build substitution (`includeBuild` in its settings).
Do not invoke `publishToMavenLocal` to make checks pass (see parent
guidance); if substitution fails to resolve, report the check as blocked.
