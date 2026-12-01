package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.*

fun <T : HTMLElement> Container<*>.tag(tag: Tag<T>, id: String = "", init: Container<T>.() -> Unit = {}): Container<T> =
    add(Container(id = id, tag = tag), init)

class Div(id: String = "") : Container<HTMLDivElement>(Tag.Div, id)

fun <T : HTMLElement> Container<T>.div(id: String = "", init: Div.() -> Unit = {}): Div =
    add(id, Div::class, ::Div, init)

class Button(id: String = "") : Container<HTMLButtonElement>(Tag.Button, id)

fun <T : HTMLElement> Container<T>.button(id: String = "", init: Button.() -> Unit): Button =
    add(id, Button::class, ::Button, init)


class A(id: String = "") : Container<HTMLAnchorElement>(Tag.A, id) {
    var href: String
        get() = this.element.href
        set(value) {
            this.element.href = value
        }
}

fun <T : HTMLElement> Container<T>.a(id: String = "", init: A.() -> Unit): A =
    add(id, A::class, ::A, init)

class Span(id: String = "") : Container<HTMLSpanElement>(Tag.Span, id)

fun <T : HTMLElement> Container<T>.span(id: String = "", init: Span.() -> Unit): Span =
    add(id, Span::class, ::Span, init)

class Article(id: String = "") : Container<HTMLElement>(Tag.Article, id)

fun <T : HTMLElement> Container<T>.article(id: String = "", init: Article.() -> Unit): Article =
    add(id, Article::class, ::Article, init)

class Aside(id: String = "") : Container<HTMLElement>(Tag.Aside, id)

fun <T : HTMLElement> Container<T>.aside(id: String = "", init: Aside.() -> Unit): Aside =
    add(id, Aside::class, ::Aside, init)

class Header(id: String = "") : Container<HTMLElement>(Tag.Header, id)

fun <T : HTMLElement> Container<T>.header(id: String = "", init: Header.() -> Unit): Header =
    add(id, Header::class, ::Header, init)

class Footer(id: String = "") : Container<HTMLElement>(Tag.Footer, id)

fun <T : HTMLElement> Container<T>.footer(id: String = "", init: Footer.() -> Unit): Footer =
    add(id, Footer::class, ::Footer, init)

class Main(id: String = "") : Container<HTMLElement>(Tag.Main, id)

fun <T : HTMLElement> Container<T>.main(id: String = "", init: Main.() -> Unit): Main =
    add(id, Main::class, ::Main, init)

class Section(id: String = "") : Container<HTMLElement>(Tag.Section, id)

fun <T : HTMLElement> Container<T>.section(id: String = "", init: Section.() -> Unit = {}): Section =
    add(id, Section::class, ::Section, init)