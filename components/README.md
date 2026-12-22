# svd-html-components

`svd-html-components` contains reusable browser UI components and layouts built on top of [`svd-html-core`](../core/README.md). It targets Kotlin/JS and Wasm; core remains independent of this module.

The module includes `Carousel`, `Navigation`, `RichTable`, and `SummarySection`, along with `BorderLayout` (including bounded `fillViewport` sizing and opt-in minimizable side regions), `StackLayout`, `DeckLayout`, and `TabPanel`. Their existing Kotlin packages remain unchanged, so consumers only need to add the `svd-html-components` dependency; `AppLayout`, native element wrappers, and typed HTML extensions such as `EnumSelect` remain in core.

Optional stylesheets are provided in `src/webMain/resources`: `carousel.css`, `richtable.css`, `summary-section.css`, and `svd-layout.css`. Link them from the host page when needed; styles are not injected automatically. The core-only `AppLayout` styles are provided by `applayout.css` in core.

See the [user guide](../guide.md) for examples and the [architecture notes](../architecture.md) for module boundaries and lifecycle decisions.