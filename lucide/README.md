# svd-html-lucide

`svd-html-lucide` is an optional collection of static Lucide SVG icon definitions for Kotlin/JS and Kotlin/Wasm browser applications. It depends on `svd-html-core` and wraps each inline SVG in a managed core `Span`; the SVG descendants themselves are literal markup, not managed containers.

No JavaScript loader, network request, stylesheet, or application startup initialization is required. Add the module only if the application uses its icons. The upstream Lucide license is included in [`LICENSE`](LICENSE).

## Usage

Import `svd.ui.html.lucide.*` and call `lucideIcon` from a container:

```kotlin
div {
    lucideIcon(LucideIcons.Search, size = 20, className = "toolbar-icon")
    lucideIcon(LucideIcons.X, label = "Close")
}
```

Create an SVG element from structured icon-node data with `createElement`, following Lucide's vanilla JavaScript API:

```kotlin
val brandMark = createElement(
    iconNode = listOf(
        IconNodeElement("path", mapOf("d" to "M4 12h16")),
    ),
    customAttrs = mapOf("class" to "brand-mark", "width" to 20),
)

div {
    element.appendChild(brandMark)
}
```

The returned SVG is a DOM element, not a managed container. Its node data and attributes are applied directly, so only use trusted, developer-authored values; never pass user-controlled content. `customAttrs` overrides the default SVG attributes.

The `size` and `strokeWidth` arguments set the SVG dimensions and stroke width. The optional `className` is applied to the `<svg>` so CSS can adjust its dimensions or appearance; the stroke uses `currentColor`. Icons are decorative and hidden from assistive technology by default. Supply a nonblank `label` to expose the SVG as a named image. The size and stroke width must be positive.

The current initial icon selection, based on Lucide `1.86.0`, is `Search`, `Menu`, `X`, `ArrowUpDown`, `ArrowUp`,
`ArrowDown`, `ChevronLeft`, `ChevronRight`, `ChevronDown`, `Pencil`, `Monitor`, `Sun`, `Moon`, `LogIn`, `LogOut`,
`UserPlus`, `FileText`, `Trash2`, `Sparkles`, `Copy`, and `RotateCcw`.

For a `RichTable`, the arrow icons can be supplied to `sortIconRenderer` for unsorted, ascending, and descending states. The paging renderer can likewise use an icon for previous and next links. See the [core user guide](../guide.md#provider-driven-rich-tables) for the provider API and stylesheet details.