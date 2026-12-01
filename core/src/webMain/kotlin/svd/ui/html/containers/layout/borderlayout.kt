package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLDivElement
import web.html.HTMLElement

class AppLayout(id: String = "") : Container<HTMLDivElement>(Tag.Div, id) {
    init {
        addClass("svd-app-layout")
    }

    fun header(init: Header.() -> Unit = {}): Header =
        add("header", Header::class, ::Header) {
            addClass("svd-app-layout__header")
            init()
        }

    fun startAside(init: Aside.() -> Unit = {}): Aside =
        add("start", Aside::class, ::Aside) {
            addClass("svd-app-layout__start")
            init()
        }

    fun main(init: Main.() -> Unit = {}): Main =
        add("main", Main::class, ::Main) {
            addClass("svd-app-layout__main")
            init()
        }

    fun endAside(init: Aside.() -> Unit = {}): Aside =
        add("end", Aside::class, ::Aside) {
            addClass("svd-app-layout__end")
            init()
        }

    fun footer(init: Footer.() -> Unit = {}): Footer =
        add("footer", Footer::class, ::Footer) {
            addClass("svd-app-layout__footer")
            init()
        }
}

class BorderLayout(id: String = "") : Container<HTMLElement>(Tag.Article, id) {
    init {
        addClass("svd-border-layout")
    }

    fun header(init: Header.() -> Unit = {}): Header =
        add("header", Header::class, ::Header) {
            addClass("svd-border-layout__header")
            init()
        }

    fun startAside(init: Aside.() -> Unit = {}): Aside =
        add("start", Aside::class, ::Aside) {
            addClass("svd-border-layout__start")
            init()
        }

    fun center(init: Section.() -> Unit = {}): Section =
        add("center", Section::class, ::Section) {
            addClass("svd-border-layout__center")
            init()
        }

    fun endAside(init: Aside.() -> Unit = {}): Aside =
        add("end", Aside::class, ::Aside) {
            addClass("svd-border-layout__end")
            init()
        }

    fun footer(init: Footer.() -> Unit = {}): Footer =
        add("footer", Footer::class, ::Footer) {
            addClass("svd-border-layout__footer")
            init()
        }
}

fun Container<*>.appLayout(id: String = "", init: AppLayout.() -> Unit = {}): AppLayout =
    add(id, AppLayout::class, ::AppLayout, init)

fun Container<*>.borderLayout(id: String = "", init: BorderLayout.() -> Unit = {}): BorderLayout =
    add(id, BorderLayout::class, ::BorderLayout, init)