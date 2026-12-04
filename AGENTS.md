# svd-html-frontend — agent guidance

Standalone Kotlin Multiplatform library for browser UIs with managed, typed
HTML containers (targets: JVM, JS, Wasm). The parent `svd-parent/AGENTS.md`
applies (Kotest, coding guidelines, build/verification rules); this file adds
library-specific direction.

## Documentation

[`README.md`](README.md) is the entry point and links the per-module guides
(`core/README.md`, `ballast/README.md`, `lucide/README.md`). These READMEs
are the public documentation of the library — when a change alters a module's
API or behavior, update the affected README in the same change.

[`goals.md`](goals.md) records the library's architectural direction and
suggested future integrations.

## Module boundaries

- `core` — the HTML DSL, container lifecycle/rendering, browser event and
  Flow bindings, semantic components. Must stay independent of any
  state-management library and icon set; new integrations go into their own
  module.
- `ballast` — optional adapter for Copperleaf Ballast; re-exports core.
- `lucide` — optional Lucide icons; depends on core, no startup init.

APIs stay close to standard HTML. Add typed builders for commonly used
elements to the library; the generic `tag()` helper is for uncommon elements.
Browser-only APIs belong in JS/Wasm source sets, keeping `commonMain`
platform-neutral (JVM target must keep compiling).

## Consumers

`svd-ai-rp` consumes this library as `svd.html:svd-html-*:0.1.0-SNAPSHOT`
via Gradle composite-build substitution (`includeBuild` in its settings).
Do not invoke `publishToMavenLocal` to make checks pass (see parent
guidance); if substitution fails to resolve, report the check as blocked.
