package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.Container
import svd.ui.html.containers.CustomContainer
import svd.ui.html.containers.addClass
import svd.ui.html.containers.managedComponent
import web.html.HTMLDivElement

/** A vertical flex layout whose children are separated by a consistent gap. */
class StackLayout(id: String = "") : CustomContainer<HTMLDivElement>(Tag.Div, id) {
    init {
        addClass("stacklayout")
    }
}

/** Creates a managed [StackLayout] with a vertical flow and a default gap between children. */
fun Container<*>.stackLayout(id: String = "", init: StackLayout.() -> Unit = {}): StackLayout =
    if (id.isBlank()) {
        managedComponent(StackLayout::class, { StackLayout(id) }, init)
    } else {
        managedComponent(id, StackLayout::class, { StackLayout(id) }, init)
    }