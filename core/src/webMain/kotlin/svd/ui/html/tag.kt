@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html

import web.dom.document
import web.html.*

sealed interface Tag<T : HTMLElement> {
    @Suppress("UNCHECKED_CAST")
    fun create(): T = document.createElement(tag) as T

    val tag: String

    object A : Tag<HTMLAnchorElement> { override val tag = "a" }
    object Abbr : Tag<HTMLElement> { override val tag = "abbr" }
    object Address : Tag<HTMLElement> { override val tag = "address" }
    object Area : Tag<HTMLAreaElement> { override val tag = "area" }
    object Article : Tag<HTMLElement> { override val tag = "article" }
    object Aside : Tag<HTMLElement> { override val tag = "aside" }
    object Audio : Tag<HTMLAudioElement> { override val tag = "audio" }
    object B : Tag<HTMLElement> { override val tag = "b" }
    object Base : Tag<HTMLBaseElement> { override val tag = "base" }
    object Bdi : Tag<HTMLElement> { override val tag = "bdi" }
    object Bdo : Tag<HTMLElement> { override val tag = "bdo" }
    object Blockquote : Tag<HTMLQuoteElement> { override val tag = "blockquote" }
    object Body : Tag<HTMLBodyElement> { override val tag = "body" }
    object Br : Tag<HTMLBRElement> { override val tag = "br" }
    object Button : Tag<HTMLButtonElement> { override val tag = "button" }
    object Canvas : Tag<HTMLCanvasElement> { override val tag = "canvas" }
    object Caption : Tag<HTMLTableCaptionElement> { override val tag = "caption" }
    object Cite : Tag<HTMLElement> { override val tag = "cite" }
    object Code : Tag<HTMLElement> { override val tag = "code" }
    object Col : Tag<HTMLTableColElement> { override val tag = "col" }
    object Colgroup : Tag<HTMLTableColElement> { override val tag = "colgroup" }
    object Data : Tag<HTMLDataElement> { override val tag = "data" }
    object Datalist : Tag<HTMLDataListElement> { override val tag = "datalist" }
    object Dd : Tag<HTMLElement> { override val tag = "dd" }
    object Del : Tag<HTMLModElement> { override val tag = "del" }
    object Details : Tag<HTMLDetailsElement> { override val tag = "details" }
    object Dfn : Tag<HTMLElement> { override val tag = "dfn" }
    object Dialog : Tag<HTMLDialogElement> { override val tag = "dialog" }
    object Div : Tag<HTMLDivElement> { override val tag = "div" }
    object Dl : Tag<HTMLDListElement> { override val tag = "dl" }
    object Dt : Tag<HTMLElement> { override val tag = "dt" }
    object Em : Tag<HTMLElement> { override val tag = "em" }
    object Embed : Tag<HTMLEmbedElement> { override val tag = "embed" }
    object Fieldset : Tag<HTMLFieldSetElement> { override val tag = "fieldset" }
    object Figcaption : Tag<HTMLElement> { override val tag = "figcaption" }
    object Figure : Tag<HTMLElement> { override val tag = "figure" }
    object Footer : Tag<HTMLElement> { override val tag = "footer" }
    object Form : Tag<HTMLFormElement> { override val tag = "form" }
    object H1 : Tag<HTMLHeadingElement> { override val tag = "h1" }
    object H2 : Tag<HTMLHeadingElement> { override val tag = "h2" }
    object H3 : Tag<HTMLHeadingElement> { override val tag = "h3" }
    object H4 : Tag<HTMLHeadingElement> { override val tag = "h4" }
    object H5 : Tag<HTMLHeadingElement> { override val tag = "h5" }
    object H6 : Tag<HTMLHeadingElement> { override val tag = "h6" }
    object Head : Tag<HTMLHeadElement> { override val tag = "head" }
    object Header : Tag<HTMLElement> { override val tag = "header" }
    object Hgroup : Tag<HTMLElement> { override val tag = "hgroup" }
    object Hr : Tag<HTMLHRElement> { override val tag = "hr" }
    object Html : Tag<HTMLHtmlElement> { override val tag = "html" }
    object I : Tag<HTMLElement> { override val tag = "i" }
    object Iframe : Tag<HTMLIFrameElement> { override val tag = "iframe" }
    object Img : Tag<HTMLImageElement> { override val tag = "img" }
    object Input : Tag<HTMLInputElement> { override val tag = "input" }
    object Ins : Tag<HTMLModElement> { override val tag = "ins" }
    object Kbd : Tag<HTMLElement> { override val tag = "kbd" }
    object Label : Tag<HTMLLabelElement> { override val tag = "label" }
    object Legend : Tag<HTMLLegendElement> { override val tag = "legend" }
    object Li : Tag<HTMLLIElement> { override val tag = "li" }
    object Link : Tag<HTMLLinkElement> { override val tag = "link" }
    object Main : Tag<HTMLElement> { override val tag = "main" }
    object Map : Tag<HTMLMapElement> { override val tag = "map" }
    object Mark : Tag<HTMLElement> { override val tag = "mark" }
    object Menu : Tag<HTMLMenuElement> { override val tag = "menu" }
    object Meta : Tag<HTMLMetaElement> { override val tag = "meta" }
    object Meter : Tag<HTMLMeterElement> { override val tag = "meter" }
    object Nav : Tag<HTMLElement> { override val tag = "nav" }
    object Noscript : Tag<HTMLElement> { override val tag = "noscript" }
    object Object : Tag<HTMLObjectElement> { override val tag = "object" }
    object Ol : Tag<HTMLOListElement> { override val tag = "ol" }
    object Optgroup : Tag<HTMLOptGroupElement> { override val tag = "optgroup" }
    object Option : Tag<HTMLOptionElement> { override val tag = "option" }
    object Output : Tag<HTMLOutputElement> { override val tag = "output" }
    object P : Tag<HTMLParagraphElement> { override val tag = "p" }
    object Picture : Tag<HTMLPictureElement> { override val tag = "picture" }
    object Pre : Tag<HTMLPreElement> { override val tag = "pre" }
    object Progress : Tag<HTMLProgressElement> { override val tag = "progress" }
    object Q : Tag<HTMLQuoteElement> { override val tag = "q" }
    object Rp : Tag<HTMLElement> { override val tag = "rp" }
    object Rt : Tag<HTMLElement> { override val tag = "rt" }
    object Ruby : Tag<HTMLElement> { override val tag = "ruby" }
    object S : Tag<HTMLElement> { override val tag = "s" }
    object Samp : Tag<HTMLElement> { override val tag = "samp" }
    object Script : Tag<HTMLScriptElement> { override val tag = "script" }
    object Search : Tag<HTMLElement> { override val tag = "search" }
    object Section : Tag<HTMLElement> { override val tag = "section" }
    object Select : Tag<HTMLSelectElement> { override val tag = "select" }
    object Slot : Tag<HTMLElement> { override val tag = "slot" }
    object Small : Tag<HTMLElement> { override val tag = "small" }
    object Source : Tag<HTMLSourceElement> { override val tag = "source" }
    object Span : Tag<HTMLSpanElement> { override val tag = "span" }
    object Strong : Tag<HTMLElement> { override val tag = "strong" }
    object Style : Tag<HTMLStyleElement> { override val tag = "style" }
    object Sub : Tag<HTMLElement> { override val tag = "sub" }
    object Summary : Tag<HTMLElement> { override val tag = "summary" }
    object Sup : Tag<HTMLElement> { override val tag = "sup" }
    object Table : Tag<HTMLTableElement> { override val tag = "table" }
    object Tbody : Tag<HTMLTableSectionElement> { override val tag = "tbody" }
    object Td : Tag<HTMLTableCellElement> { override val tag = "td" }
    object Template : Tag<HTMLElement> { override val tag = "template" }
    object Textarea : Tag<HTMLTextAreaElement> { override val tag = "textarea" }
    object Tfoot : Tag<HTMLTableSectionElement> { override val tag = "tfoot" }
    object Th : Tag<HTMLTableCellElement> { override val tag = "th" }
    object Thead : Tag<HTMLTableSectionElement> { override val tag = "thead" }
    object Time : Tag<HTMLTimeElement> { override val tag = "time" }
    object Title : Tag<HTMLTitleElement> { override val tag = "title" }
    object Tr : Tag<HTMLTableRowElement> { override val tag = "tr" }
    object Track : Tag<HTMLTrackElement> { override val tag = "track" }
    object U : Tag<HTMLElement> { override val tag = "u" }
    object Ul : Tag<HTMLUListElement> { override val tag = "ul" }
    object Var : Tag<HTMLElement> { override val tag = "var" }
    object Video : Tag<HTMLVideoElement> { override val tag = "video" }
    object Wbr : Tag<HTMLElement> { override val tag = "wbr" }
}



