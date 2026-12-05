# SVD HTML

SVD HTML is a standalone Kotlin Multiplatform library for building browser interfaces with managed, typed HTML containers. Its APIs stay close to standard HTML, and its optional integrations keep the core independent of any state-management library or icon set.

The library has its own Gradle settings, dependency catalog, properties, and wrapper, so it can be built independently of the sample parent project.

## Modules

| Module | Role | Guide |
| --- | --- | --- |
| `svd-html-core` | The state-management-independent HTML DSL, container lifecycle and rendering, browser events and Flow bindings, semantic components, and shared UI types. The module targets JVM, JS, and Wasm; browser UI APIs are for JS/Wasm. | [Core user guide](guide.md) |
| `svd-html-ballast` | Optional adapter for Copperleaf Ballast ViewModels. It provides state, input, and navigation bindings and re-exports core for convenient integration. | [Ballast guide](ballast/README.md) |
| `svd-html-lucide` | Optional Lucide icon definitions and a managed inline-SVG helper for JS/Wasm applications. It depends on core and needs no startup initialization. | [Lucide guide](lucide/README.md) |

Use `svd-html-core` for the HTML API. Add `svd-html-ballast` only if the application uses Ballast, and add `svd-html-lucide` only if it wants the bundled icons. No module-level runtime initialization is required.

## Documentation

- [User guide](guide.md) — core API usage, managed components, navigation, layouts, forms, and tables.
- [Architecture and implementation notes](architecture.md) — design decisions and pointers for contributors.
- [Core module overview](core/README.md) — module boundaries and links to the user guide and architecture.

## Build

Run the Gradle wrapper from this directory to build all modules:

```powershell
.\gradlew.bat build
```

To compile the browser targets explicitly:

```powershell
.\gradlew.bat :svd-html-core:compileKotlinJs :svd-html-core:compileKotlinWasmJs
```

The Gradle project names are `:svd-html-core`, `:svd-html-ballast`, and `:svd-html-lucide`.