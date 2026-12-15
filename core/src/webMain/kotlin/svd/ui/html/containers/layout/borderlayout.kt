package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLDivElement
import web.html.HTMLElement

class AppLayout(
    id: String = "",
    fillViewport: Boolean = false,
) : Container<HTMLDivElement>(Tag.Div, id) {
    init {
        addClass("applayout")
        if (fillViewport) addClass("applayout--viewport")
    }

    fun header(init: Header.() -> Unit = {}): Header =
        add("header", Header::class, ::Header) {
            init()
        }

    fun startAside(init: Aside.() -> Unit = {}): Aside =
        add("start", Aside::class, ::Aside) {
            addClass("start")
            init()
        }

    fun main(init: Main.() -> Unit = {}): Main =
        add("main", Main::class, ::Main) {
            init()
        }

    fun endAside(init: Aside.() -> Unit = {}): Aside =
        add("end", Aside::class, ::Aside) {
            addClass("end")
            init()
        }

    fun footer(init: Footer.() -> Unit = {}): Footer =
        add("footer", Footer::class, ::Footer) {
            init()
        }
}

class BorderLayout(id: String = "") : CustomContainer<HTMLElement>(Tag.Article, id) {
    init {
        addClass("borderlayout")
    }

    fun header(init: Header.() -> Unit = {}): Header = renderSlot("header", ::Header, init)

    fun startAside(init: Aside.() -> Unit = {}): Aside = renderSlot("start", ::Aside) {
        addClass("start")
        init()
    }

    fun center(init: Section.() -> Unit = {}): Section = renderSlot("center", ::Section) {
        addClass("center")
        init()
    }

    fun endAside(init: Aside.() -> Unit = {}): Aside = renderSlot("end", ::Aside) {
        addClass("end")
        init()
    }

    fun footer(init: Footer.() -> Unit = {}): Footer = renderSlot("footer", ::Footer, init)
}

fun Container<*>.appLayout(
    id: String = "",
    fillViewport: Boolean = false,
    init: AppLayout.() -> Unit = {},
): AppLayout = add(id, AppLayout::class, { AppLayout(fillViewport = fillViewport) }, init)

fun Container<*>.borderLayout(id: String = "", init: BorderLayout.() -> Unit = {}): BorderLayout =
    add(id, BorderLayout::class, ::BorderLayout, init)

private inline fun <reified C : Container<*>> CustomContainer<*>.renderSlot(
    id: String,
    create: () -> C,
    noinline init: C.() -> Unit,
): C {
    val child = getChild(id)?.let { existing ->
        check(existing is C) { "BorderLayout slot $id is already occupied by a different container type" }
        existing
    } ?: addImperativeChild(id, create(), allowDuringRender = true)
    child.renderBindingPass { init(child) }
    return child
}