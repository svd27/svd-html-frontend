# SVD HTML

[![CI](https://github.com/svd27/svd-html-frontend/actions/workflows/ci.yml/badge.svg)](https://github.com/svd27/svd-html-frontend/actions/workflows/ci.yml)

SVD HTML is a standalone Kotlin Multiplatform library for building browser interfaces with managed, typed HTML containers. Its APIs stay close to standard HTML, and its optional integrations keep the core independent of any state-management library or icon set.

Personal note: I developed this library because i was unhappy with existing frameworks, they seemed confusing and often too deep into compose for my taste. I often spent more time figuring out why something was not rendering than building my app. I do not want to critisize frameworks like kilua or fritz2, I am a humble developer and not really good at figuring out what makes a good framework or API, so this is my own take at a browser framework.

The library has its own Gradle settings, dependency catalog, properties, and wrapper, so it can be built independently of the sample parent project.

## Modules

| Module | Role | Guide |
| --- | --- | --- |
| `svd-html-core` | The state-management-independent HTML DSL, container lifecycle and rendering, browser events and Flow bindings, semantic/native element wrappers, typed HTML extensions, and `AppLayout`. The module targets JVM, JS, and Wasm; browser APIs are for JS/Wasm. | [Core module overview](core/README.md) |
| `svd-html-components` | Optional browser UI components and layouts: `Carousel`, `Navigation`, `RichTable`, `BorderLayout`, `StackLayout`, `DeckLayout`, and `TabPanel`. It depends on core and targets JS/Wasm. | [Components module overview](components/README.md) |
| `svd-html-ballast` | Optional adapter for Copperleaf Ballast ViewModels. It provides state, input, and component navigation bindings, and re-exports core plus browser components for convenient integration. | [Ballast guide](ballast/README.md) |
| `svd-html-lucide` | Optional Lucide icon definitions and a managed inline-SVG helper for JS/Wasm applications. It depends on core and needs no startup initialization. | [Lucide guide](lucide/README.md) |
| `svd-indexeddb` | Standalone browser IndexedDB wrapper for JS/WasmJs, with schema migrations, transactions, indexes, key ranges, and cursor flows. It has no dependency on core. | [IndexedDB guide](indexdb/README.md) |

Use `svd-html-core` for the HTML DSL, typed controls such as `EnumSelect`, and `AppLayout`. Add `svd-html-components` for the reusable browser components and layouts; add `svd-html-ballast` only if the application uses Ballast, `svd-html-lucide` only if it wants the bundled icons, and `svd-indexeddb` only if it needs browser storage. No module-level runtime initialization is required.

## Documentation

- [User guide](guide.md) — core API and component-module usage, managed components, navigation, layouts, forms, and tables.
- [Architecture and implementation notes](architecture.md) — design decisions and pointers for contributors.
- [Core module overview](core/README.md) — module boundaries and links to the user guide and architecture.
- [Components module overview](components/README.md) — browser component and layout inventory.

## Build

Run the Gradle wrapper from this directory to build all modules:

```powershell
.\gradlew.bat build
```

To compile the core and component browser targets, run their tests, and run IndexedDB browser regression tests:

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
    :svd-indexeddb:jsTest `
    :svd-indexeddb:wasmJsTest `
    :svd-indexeddb:compileKotlinJvm
```

The Gradle project names are `:svd-html-core`, `:svd-html-components`, `:svd-html-ballast`, `:svd-html-lucide`, and `:svd-indexeddb`.

NB: if you are new to kotlin I highly recommend reading the [Kotlin documentation](https://kotlinlang.org/docs/home.html) and using jetbrain's free intelliJ IDE to develop.