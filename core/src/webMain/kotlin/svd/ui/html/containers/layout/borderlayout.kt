package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLDivElement
import web.html.HTMLElement

class AppLayout(id: String = "") : Container<HTMLDivElement>(Tag.Div, id) {
    init {
        addClass("applayout")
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

class BorderLayout(id: String = "") : Container<HTMLElement>(Tag.Article, id) {
    init {
        addClass("borderlayout")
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

    fun center(init: Section.() -> Unit = {}): Section =
        add("center", Section::class, ::Section) {
            addClass("center")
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

fun Container<*>.appLayout(id: String = "", init: AppLayout.() -> Unit = {}): AppLayout =
    add(id, AppLayout::class, ::AppLayout, init)

fun Container<*>.borderLayout(id: String = "", init: BorderLayout.() -> Unit = {}): BorderLayout =
    add(id, BorderLayout::class, ::BorderLayout, init)