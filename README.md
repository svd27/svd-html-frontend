# SVD HTML

[![CI](https://github.com/svd27/svd-html-frontend/actions/workflows/ci.yml/badge.svg)](https://github.com/svd27/svd-html-frontend/actions/workflows/ci.yml)

SVD HTML is a standalone Kotlin Multiplatform library for building browser interfaces with managed, typed HTML containers. Its APIs stay close to standard HTML, and its optional integrations keep the core independent of any state-management library or icon set.

Personal note: I developed this library because i was unhappy with existing frameworks, they seemed confusing and often too deep into compose for my taste. I often spent more time figuring out why something was not rendering than building my app. I do not want to critisize frameworks like kilua or fritz2, I am a humble developer and not really good at figuring out what makes a good framework or API, so this is my own take at a browser framework.

The library has its own Gradle settings, dependency catalog, properties, and wrapper, so it can be built independently of the sample parent project.

## Modules

| Module | Role | Guide |
| --- | --- | --- |
| `svd-html-core` | The state-management-independent HTML DSL, container lifecycle and rendering, browser events and Flow bindings, semantic/native element wrappers, typed HTML extensions, pure completion narrowing, a managed JS/Wasm completion popup for `Input` and `TextArea`, and `AppLayout`. The module targets JVM, JS, and Wasm; browser APIs are for JS/Wasm. | [Core module overview](core/README.md) |
| `svd-html-components` | Optional browser UI components and layouts: `Carousel`, `Navigation`, `RichTable`, `BorderLayout`, `StackLayout`, `DeckLayout`, and `TabPanel`. It depends on core and targets JS/Wasm. | [Components module overview](components/README.md) |
| `svd-html-commands` | Optional trigger/completion registry, command submission interception, modifier keymaps, and JS/Wasm bindings for `Input` and `TextArea`. It depends on core, targets JVM/JS/Wasm, and has no Ballast or application dependency. | [Commands module overview](commands/README.md) |
| `svd-html-ballast` | Optional adapter for Copperleaf Ballast ViewModels. It provides state, input, and component navigation bindings, and re-exports core plus browser components for convenient integration. | [Ballast guide](ballast/README.md) |
| `svd-html-lucide` | Optional Lucide icon definitions and a managed inline-SVG helper for JS/Wasm applications. It depends on core and needs no startup initialization. | [Lucide guide](lucide/README.md) |
| `svd-indexeddb` | Standalone browser IndexedDB wrapper for JS/WasmJs, with schema migrations, transactions, indexes, key ranges, and cursor flows. It has no dependency on core. | [IndexedDB guide](indexdb/README.md) |

Use `svd-html-core` for the HTML DSL, typed controls such as `EnumSelect`, platform-independent completion narrowing, the browser completion popup, and `AppLayout`. Add `svd-html-components` for the reusable browser components and layouts, and `svd-html-commands` for optional text-triggered completions, command routing, and keymaps. Add `svd-html-ballast` only if the application uses Ballast, `svd-html-lucide` only if it wants the bundled icons, and `svd-indexeddb` only if it needs browser storage. No module-level runtime initialization is required.

## Documentation

- [User guide](guide.md) — core API and component-module usage, managed components, navigation, layouts, forms, and tables.
- [Architecture and implementation notes](architecture.md) — design decisions and pointers for contributors.
- [Core module overview](core/README.md) — module boundaries and links to the user guide and architecture.
- [Components module overview](components/README.md) — browser component and layout inventory.
- [Commands module overview](commands/README.md) — generic command, trigger, completion, keymap, and browser-binding APIs.
- [Interactive demo](demo/README.md) — standalone Kotlin/JS showcase, served and bundled with Vite.

## Build

Run the Gradle wrapper from this directory to build all modules:

```powershell
.\gradlew.bat build
```

To compile the core, component, and command browser targets, run their tests, and run IndexedDB browser regression tests:

```powershell
.\gradlew.bat `
    :svd-html-core:compileKotlinJs `
    :svd-html-core:compileKotlinWasmJs `
    :svd-html-core:jsTest `
    :svd-html-core:wasmJsTest `
    :svd-html-components:compileKotlinJs `
    :svd-html-components:compileKotlinWasmJs `
    :svd-html-components:jsTest `
    :svd-html-components:wasmJsTest `
    :svd-html-commands:compileKotlinJs `
    :svd-html-commands:compileKotlinWasmJs `
    :svd-html-commands:jvmTest `
    :svd-html-commands:jsTest `
    :svd-html-commands:wasmJsTest `
    :svd-indexeddb:jsTest `
    :svd-indexeddb:wasmJsTest `
    :svd-indexeddb:compileKotlinJvm
```

The Gradle project names are `:svd-html-core`, `:svd-html-components`, `:svd-html-commands`, `:svd-html-ballast`, `:svd-html-lucide`, `:svd-indexeddb`, and `:demo`. Importing this library build into an IDE makes the demo available as the `:demo` project.

## Demo

The demo is also a standalone Gradle project with its own settings and wrapper. Run it from `demo` to use its composite build and Vite tasks independently of the parent `svd-parent` project and without publishing library artifacts. See the [demo instructions](demo/README.md) to start Vite or create a production build.

NB: if you are new to kotlin I highly recommend reading the [Kotlin documentation](https://kotlinlang.org/docs/home.html) and using jetbrain's free intelliJ IDE to develop.