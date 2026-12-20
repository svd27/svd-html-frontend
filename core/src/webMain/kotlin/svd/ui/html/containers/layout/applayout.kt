package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLDivElement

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

fun Container<*>.appLayout(
    id: String = "",
    fillViewport: Boolean = false,
    init: AppLayout.() -> Unit = {},
): AppLayout = add(id, AppLayout::class, { AppLayout(fillViewport = fillViewport) }, init)