package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLElement

/** An independent article layout with header, sidebars, center content, and footer slots. */
class BorderLayout(id: String = "") : CustomContainer<HTMLElement>(Tag.Article, id) {
    init {
        addClass("borderlayout")
    }

    fun header(init: Header.() -> Unit = {}): Header = renderChild("header", Header::class, ::Header, init)

    fun startAside(init: Aside.() -> Unit = {}): Aside = renderChild("start", Aside::class, ::Aside) {
        addClass("start")
        init()
    }

    fun center(init: Section.() -> Unit = {}): Section = renderChild("center", Section::class, ::Section) {
        addClass("center")
        init()
    }

    fun endAside(init: Aside.() -> Unit = {}): Aside = renderChild("end", Aside::class, ::Aside) {
        addClass("end")
        init()
    }

    fun footer(init: Footer.() -> Unit = {}): Footer = renderChild("footer", Footer::class, ::Footer, init)
}

/** Adds a managed [BorderLayout] article with dynamically managed region slots. */
fun Container<*>.borderLayout(id: String = "", init: BorderLayout.() -> Unit = {}): BorderLayout =
    if (id.isBlank()) {
        managedComponent(BorderLayout::class, { BorderLayout(id) }, init)
    } else {
        managedComponent(id, BorderLayout::class, { BorderLayout(id) }, init)
    }