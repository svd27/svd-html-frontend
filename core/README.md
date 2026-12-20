# svd-html-core

`svd-html-core` is the state-management-independent foundation of SVD HTML. It provides typed HTML containers and DSL builders, managed child lifecycles and rendering, DOM event APIs, Flow-based bindings, native/semantic elements, and typed HTML extensions such as `EnumSelect`. `AppLayout` is also retained in core. The core module targets JVM, JS, and Wasm and does not depend on Ballast or an icon library.

The web DSL includes typed `image` and `textArea` builders for accessible image content and multi-line input, `label` and `option` builders for form controls, `pre` and `code` builders for preformatted content, managed `dialog` and native `popover` components, and typed select controls. The optional `svd-html-components` module contains `Carousel`, `Navigation`, `RichTable`, and layouts other than `AppLayout`; it targets JS/Wasm. Its stylesheets are linked by the host page and are not injected automatically.

For core API examples and usage guidance, see the [SVD HTML user guide](../guide.md). For rendering, lifecycle, and extension-point decisions, see [Architecture and implementation notes](../architecture.md).