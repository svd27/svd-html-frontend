# Goals — svd-html-frontend

This document records architectural direction and suggested future
integrations for the standalone typed-HTML library.

## Suggested integrations

### Browser feature detection and frontend delivery (open point)

Consider a separate HTML module for browser capability detection and frontend
delivery helpers. A host application could attempt its WebAssembly frontend
first and fall back to JavaScript when startup is unsupported, while checking
individual browser APIs independently; avoid choosing builds by parsing the
User-Agent string. Define the module boundary and fallback contract before
implementation, since capability detection must cover the APIs used by the
application rather than only WebAssembly availability.

### IndexedDB wrapper module

The `svd-indexeddb` module (directory `indexdb/`) is an idiomatic Kotlin
Multiplatform wrapper over browser IndexedDB — thin and explicit, exposing
the full index model (compound and `multiEntry` indexes) that existing
wrappers hide. Design source of truth: [`indexdb/goals.md`](indexdb/goals.md).
No dependency on `core`; designed for later standalone publication.

### Optional command and trigger module

`svd-html-commands` (directory `commands/`) is an optional dependency on
`svd-html-core` for reusable caret-aware triggers, command registration and
submit interception, candidate providers, and platform-normalized keymaps.
Keep its pure engine in `commonMain` and its `Input`/`TextArea` popup adapter
in JS/Wasm `webMain`; do not move generic trigger logic into core or add
Ballast/application dependencies. Host applications own candidate data,
command context, and routing from typed events. The RP consumer is tracked in
[`svd-ai-rp#180`](https://github.com/svd27/svd-ai-rp/issues/180).

### Web Worker support (back-burner)

**Back-burnered — do not pick up.** A lifecycle-managed Worker binding (typed messages via kotlinx.serialization,
automatic termination on
container detach) would fit the library's philosophy, but there is no
CPU-bound workload to justify it — RP's long-running work is server-side or
async I/O (IndexedDB, kRPC flows), which never blocks the main thread — and
Kotlin/Wasm's experimental Worker support (separate Wasm instance per
worker, manual serialization across `postMessage`, second bundled entry
point leaking build complexity into consumers) makes it a poor trade.

Revisit only when **both** hold: Kotlin/Wasm reaches Stable with solid
Worker support (watch the
[Kotlin roadmap](https://kotlinlang.org/docs/roadmap.html) and
`#webassembly` on Kotlin Slack), and a real CPU-bound workload exists (e.g. client-side image preprocessing janking the
UI despite
`createImageBitmap`/`OffscreenCanvas`).

### Optional Lyricist adapter

Consider adding an optional `svd-html-lyricist` module to connect
[Lyricist](https://github.com/adrielcafe/lyricist) string resources to typed
HTML containers. Lyricist's guidance for supporting other UI toolkits uses
its state flow to refresh the UI; the adapter could provide the same behavior
through the library's lifecycle-managed container bindings, rerendering when
the strings or `languageTag` change.

Keep this integration separate from `core`, consistent with the existing
optional adapters. It should depend on Lyricist's runtime API rather than its
Compose APIs or code-generation processor; consumers can configure string
generation in their own modules. Confirm supported targets and dependency
compatibility with the library's Kotlin version when implementation is
considered.

## Engineering notes

- [Debugging browser test hangs](docs/debugging-browser-test-hangs.md) —
  playbook from the December 2026 `jsBrowserTest` infinite-loop incident
  (root cause: `String.lastIndexOf` startIndex semantics differing between
  Kotlin/JVM and JS in `CommandRegistry.triggerMatches`): symptom
  signatures, karma/socket.io timeline forensics, CDP pause-sampling
  technique, and why JVM tests cannot catch JS-only loops.