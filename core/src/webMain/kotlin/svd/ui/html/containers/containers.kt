package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.HTMLButtonElement
import web.html.HTMLDivElement
import web.html.HTMLElement

class Div(id: String = "") : Container<HTMLDivElement>(Tag.Div, id) {
    val special: String = "some"
}

fun <T : HTMLElement> Container<T>.div(id: String = "", init: Div.() -> Unit = {}): Div =
    add(id, Div::class, ::Div, init)

class Button(id: String = "") : Container<HTMLButtonElement>(Tag.Button, id)

fun <T : HTMLElement> Container<T>.button(id: String = "", init: Button.() -> Unit): Button =
    add(id, Button::class, ::Button, init)

fun <T : HTMLElement> Container<*>.tag(tag: Tag<T>, id: String="", init: Container<T>.() -> Unit = {}): Container<T> =
    add(Container(id = id, tag = tag), init)