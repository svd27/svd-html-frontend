# svd-html-core

`svd-html-core` is the state-management-independent foundation of SVD HTML. It provides typed HTML containers and DSL builders, managed child lifecycles and rendering, DOM event APIs, Flow-based bindings, and reusable browser components. It does not depend on Ballast or on an icon library.

The web DSL includes typed `image` and `textArea` builders for accessible image content and multi-line input, `label` and `option` builders for form controls, `pre` and `code` builders for preformatted content, managed `dialog` and native `popover` components, accessible horizontal carousels, and navigation disclosures for whole menus or individual link groups. Optional component stylesheets such as `carousel.css` are linked by the host page and are not injected automatically.

For core API examples and usage guidance, see the [SVD HTML user guide](../guide.md). For rendering, lifecycle, and extension-point decisions, see [Architecture and implementation notes](../architecture.md).