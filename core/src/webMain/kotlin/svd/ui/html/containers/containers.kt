@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlin.js.toJsString
import kotlin.js.unsafeCast
import svd.ui.html.Tag
import web.html.HtmlSource
import web.html.*

fun <T : HTMLElement> Container<*>.tag(tag: Tag<T>, id: String = "", init: Container<T>.() -> Unit = {}): Container<T> =
    add(Container(id = id, tag = tag), init)

class Div(id: String = "") : Container<HTMLDivElement>(Tag.Div, id)

fun <T : HTMLElement> Container<T>.div(id: String = "", init: Div.() -> Unit = {}): Div =
    add(id, Div::class, ::Div, init)

/** A managed HTML image with typed source and alternative-text properties. */
class Image(id: String = "") : Container<HTMLImageElement>(Tag.Img, id) {
    /** The image source URL. */
    var src: String
        get() = element.src
        set(value) {
            element.src = value
        }

    /** Text alternative for users who cannot see the image. */
    var alt: String
        get() = element.alt
        set(value) {
            element.alt = value
        }
}

/** Adds a managed HTML `<img>` element. */
fun <T : HTMLElement> Container<T>.image(id: String = "", init: Image.() -> Unit = {}): Image =
    add(id, Image::class, ::Image, init)

class Ul(id: String = "") : Container<HTMLUListElement>(Tag.Ul, id)

fun <T : HTMLElement> Container<T>.ul(id: String = "", init: Ul.() -> Unit = {}): Ul =
    add(id, Ul::class, ::Ul, init)

class Ol(id: String = "") : Container<HTMLOListElement>(Tag.Ol, id)

fun <T : HTMLElement> Container<T>.ol(id: String = "", init: Ol.() -> Unit = {}): Ol =
    add(id, Ol::class, ::Ol, init)

class Li(id: String = "") : Container<HTMLLIElement>(Tag.Li, id)

fun <T : HTMLElement> Container<T>.li(id: String = "", init: Li.() -> Unit = {}): Li =
    add(id, Li::class, ::Li, init)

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

class H1(id: String = "") : Container<HTMLHeadingElement>(Tag.H1, id)

fun <T : HTMLElement> Container<T>.h1(id: String = "", init: H1.() -> Unit = {}): H1 =
    add(id, H1::class, ::H1, init)

class H2(id: String = "") : Container<HTMLHeadingElement>(Tag.H2, id)

fun <T : HTMLElement> Container<T>.h2(id: String = "", init: H2.() -> Unit = {}): H2 =
    add(id, H2::class, ::H2, init)

class H3(id: String = "") : Container<HTMLHeadingElement>(Tag.H3, id)

fun <T : HTMLElement> Container<T>.h3(id: String = "", init: H3.() -> Unit = {}): H3 =
    add(id, H3::class, ::H3, init)

class P(id: String = "") : Container<HTMLParagraphElement>(Tag.P, id)

fun <T : HTMLElement> Container<T>.p(id: String = "", init: P.() -> Unit = {}): P =
    add(id, P::class, ::P, init)

/** A managed HTML `<pre>` element for preformatted text. */
class Pre(id: String = "") : Container<HTMLPreElement>(Tag.Pre, id)

/** Adds a managed HTML `<pre>` element. */
fun <T : HTMLElement> Container<T>.pre(id: String = "", init: Pre.() -> Unit = {}): Pre =
    add(id, Pre::class, ::Pre, init)

/** A managed HTML `<code>` element for inline or block code. */
class Code(id: String = "") : Container<HTMLElement>(Tag.Code, id)

/** Adds a managed HTML `<code>` element. */
fun <T : HTMLElement> Container<T>.code(id: String = "", init: Code.() -> Unit = {}): Code =
    add(id, Code::class, ::Code, init)

/**
 * Creates a managed [Span] and inserts [literalHtml] into it as raw HTML.
 *
 * The browser parses this string as markup, and the resulting descendants are not managed [Container]s.
 * Only pass trusted, developer-authored markup, such as a static SVG icon. Never pass user-controlled or
 * otherwise unsanitized content, because doing so can introduce cross-site scripting (XSS) vulnerabilities.
 */
fun <T : HTMLElement> Container<T>.inlineLiteralHTML(literalHtml: String, id: String = ""): Span {
    val inline = span(id) {}
    inline.element.innerHTML = literalHtml.toJsString().unsafeCast<HtmlSource>()
    return inline
}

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