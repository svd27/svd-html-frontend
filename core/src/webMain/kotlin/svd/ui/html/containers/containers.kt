package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.HTMLButtonElement
import web.html.HTMLDivElement
import web.html.HTMLElement

class Div() : Container<HTMLDivElement>(Tag.Div) {
    val special: String = "some"
}

fun <T : HTMLElement> Container<T>.div(id: String = "", init: Div.() -> Unit={}): Div = if (id.isBlank()) {
    Div().also { child -> add(child, init) }
} else {
    keyedChild(id, ::Div, init)
}

class Button() : Container<HTMLButtonElement>(Tag.Button)

fun<T: HTMLElement> Container<T>.button(init: Button.() -> Unit): Button = Button().let { child ->
    this.add(child, init)
    child
}

fun<T: HTMLElement> Container<*>.tag(tag: Tag<T>, init: Container<T>.()->Unit = {})  : Container<T> = Container(tag).let { child ->
    add(child, init)
    child
}