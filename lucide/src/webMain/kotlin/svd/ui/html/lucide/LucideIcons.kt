@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.lucide

import kotlin.js.unsafeCast
import svd.ui.html.containers.Container
import svd.ui.html.containers.Span
import svd.ui.html.containers.inlineLiteralHTML
import web.dom.document
import web.html.HTMLElement
import web.svg.SVGSVGElement

/** Lucide release used for the icon definitions in this module. */
const val LUCIDE_VERSION = "1.86.0"

/** A static Lucide icon definition. */
class LucideIcon internal constructor(
    val name: String,
    internal val elements: String,
)

/** The initial, tree-shakeable selection of Lucide icons provided by this module. */
object LucideIcons {
    val FileText = LucideIcon(
        name = "file-text",
        elements = """
            <path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7z"></path>
            <path d="M14 2v6h6"></path>
            <path d="M10 9H8"></path>
            <path d="M16 13H8"></path>
            <path d="M16 17H8"></path>
        """.trimIndent(),
    )

    val Trash2 = LucideIcon(
        name = "trash-2",
        elements = """
            <path d="M10 11v6"></path>
            <path d="M14 11v6"></path>
            <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6"></path>
            <path d="M3 6h18"></path>
            <path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"></path>
        """.trimIndent(),
    )

    val Sparkles = LucideIcon(
        name = "sparkles",
        elements = """
            <path d="M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z"></path>
            <path d="M20 2v4m2-2h-4"></path>
            <circle cx="4" cy="20" r="2"></circle>
        """.trimIndent(),
    )

    val Search = LucideIcon(
        name = "search",
        elements = """
            <path d="m21 21-4.34-4.34"></path>
            <circle cx="11" cy="11" r="8"></circle>
        """.trimIndent(),
    )

    val Menu = LucideIcon(
        name = "menu",
        elements = """
            <path d="M4 5h16"></path>
            <path d="M4 12h16"></path>
            <path d="M4 19h16"></path>
        """.trimIndent(),
    )

    val X = LucideIcon(
        name = "x",
        elements = """
            <path d="m18 6-12 12"></path>
            <path d="m6 6 12 12"></path>
        """.trimIndent(),
    )

    val ArrowUp = LucideIcon(
        name = "arrow-up",
        elements = """
            <path d="m5 12 7-7 7 7"></path>
            <path d="M12 19V5"></path>
        """.trimIndent(),
    )

    val ArrowDown = LucideIcon(
        name = "arrow-down",
        elements = """
            <path d="M12 5v14"></path>
            <path d="m19 12-7 7-7-7"></path>
        """.trimIndent(),
    )

    val ChevronLeft = LucideIcon(
        name = "chevron-left",
        elements = """
            <path d="m15 18-6-6 6-6"></path>
        """.trimIndent(),
    )

    val ChevronRight = LucideIcon(
        name = "chevron-right",
        elements = """
            <path d="m9 18 6-6-6-6"></path>
        """.trimIndent(),
    )

    val Pencil = LucideIcon(
        name = "pencil",
        elements = """
            <path d="M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.358-1.323a2 2 0 0 0 .83-.497z"></path>
            <path d="m15 5 4 4"></path>
        """.trimIndent(),
    )

    val Play = LucideIcon(
        name = "play",
        elements = """
            <polygon points="6 3 20 12 6 21 6 3"></polygon>
        """.trimIndent(),
    )

    val PencilLine = LucideIcon(
        name = "pencil-line",
        elements = """
            <path d="M13 21h8"></path>
            <path d="m15 5 4 4"></path>
            <path d="M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.358-1.323a2 2 0 0 0 .83-.497z"></path>
        """.trimIndent(),
    )

    val ChevronDown = LucideIcon(
        name = "chevron-down",
        elements = """
            <path d="m6 9 6 6 6-6"></path>
        """.trimIndent(),
    )

    val ArrowUpDown = LucideIcon(
        name = "arrow-up-down",
        elements = """
            <path d="m21 16-4 4-4-4"></path>
            <path d="M17 20V4"></path>
            <path d="m3 8 4-4 4 4"></path>
            <path d="M7 4v16"></path>
        """.trimIndent(),
    )

    val Monitor = LucideIcon(
        name = "monitor",
        elements = """
            <rect width="20" height="14" x="2" y="3" rx="2"></rect>
            <line x1="8" x2="16" y1="21" y2="21"></line>
            <line x1="12" x2="12" y1="17" y2="21"></line>
        """.trimIndent(),
    )

    val Sun = LucideIcon(
        name = "sun",
        elements = """
            <circle cx="12" cy="12" r="4"></circle>
            <path d="M12 2v2"></path>
            <path d="M12 20v2"></path>
            <path d="m4.93 4.93 1.42 1.42"></path>
            <path d="m17.65 17.65 1.42 1.42"></path>
            <path d="M2 12h2"></path>
            <path d="M20 12h2"></path>
            <path d="m6.35 17.65-1.42 1.42"></path>
            <path d="m19.07 4.93-1.42 1.42"></path>
        """.trimIndent(),
    )

    val Moon = LucideIcon(
        name = "moon",
        elements = """
            <path d="M20.985 12.486a9 9 0 1 1-9.473-9.472c.405-.022.617.46.402.803a6.5 6.5 0 0 0 8.268 8.268c.344-.215.825-.003.803.401"></path>
        """.trimIndent(),
    )

    val ArrowBigRight = LucideIcon(
        name = "arrow-big-right",
        elements = """
            <path d="M11 9a1 1 0 0 0 1-1V5.061a1 1 0 0 1 1.811-.75l6.836 6.836a1.207 1.207 0 0 1 0 1.707l-6.836 6.835a1 1 0 0 1-1.811-.75V16a1 1 0 0 0-1-1H5a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1z"></path>
        """.trimIndent(),
    )

    val LogIn = LucideIcon(
        name = "log-in",
        elements = """
            <path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4"></path>
            <polyline points="10 17 15 12 10 7"></polyline>
            <line x1="15" x2="3" y1="12" y2="12"></line>
        """.trimIndent(),
    )

    val LogOut = LucideIcon(
        name = "log-out",
        elements = """
            <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"></path>
            <polyline points="16 17 21 12 16 7"></polyline>
            <line x1="21" x2="9" y1="12" y2="12"></line>
        """.trimIndent(),
    )

    val UserPlus = LucideIcon(
        name = "user-plus",
        elements = """
            <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"></path>
            <circle cx="9" cy="7" r="4"></circle>
            <line x1="19" x2="19" y1="8" y2="14"></line>
            <line x1="22" x2="16" y1="11" y2="11"></line>
        """.trimIndent(),
    )

    val Copy = LucideIcon(
        name = "copy",
        elements = """
            <rect width="14" height="14" x="8" y="8" rx="2" ry="2"></rect>
            <path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"></path>
        """.trimIndent(),
    )

    val RotateCcw = LucideIcon(
        name = "rotate-ccw",
        elements = """
            <path d="M3 2v6h6"></path>
            <path d="M3.05 11a9 9 0 1 0 .5-2.9L3 8"></path>
        """.trimIndent(),
    )
}

/** A single SVG element in a [LucideIconNode]. */
data class IconNodeElement(
    val tag: String,
    val attributes: Map<String, Any>,
)

/** Structured child elements for a Lucide SVG icon. */
typealias LucideIconNode = List<IconNodeElement>

/**
 * Creates an SVG DOM element from structured icon-node data, following Lucide's vanilla JavaScript API.
 *
 * Icon-node tags and attributes are applied directly to the DOM without sanitization. Only pass trusted,
 * developer-authored data; never pass user-controlled values.
 *
 * @param iconNode SVG child tags and their attributes.
 * @param customAttrs SVG attributes that override the default Lucide attributes.
 */
fun createElement(iconNode: LucideIconNode, customAttrs: Map<String, Any> = emptyMap()): SVGSVGElement {
    val svg = createSvgElement("svg", defaultSvgAttributes + customAttrs).unsafeCast<SVGSVGElement>()
    iconNode.forEach { node ->
        svg.appendChild(createSvgElement(node.tag, node.attributes))
    }
    return svg
}

private const val svgNamespace = "http://www.w3.org/2000/svg"

private val defaultSvgAttributes = mapOf(
    "xmlns" to svgNamespace,
    "width" to 24,
    "height" to 24,
    "viewBox" to "0 0 24 24",
    "fill" to "none",
    "stroke" to "currentColor",
    "stroke-width" to 2,
    "stroke-linecap" to "round",
    "stroke-linejoin" to "round",
)

private fun createSvgElement(tag: String, attributes: Map<String, Any>) =
    document.createElementNS(svgNamespace, tag).also { element ->
        attributes.forEach { (name, value) ->
            require(name.isNotBlank()) { "SVG attribute name must not be blank" }
            require(value is String || value is Number) { "SVG attribute values must be strings or numbers" }
            element.setAttribute(name, value.toString())
        }
    }

/**
 * Adds a managed span containing a static Lucide SVG. The SVG is decorative by default; set [label]
 * to expose it as a named image. The generated SVG descendants are raw markup, not managed containers.
 */
fun <T : HTMLElement> Container<T>.lucideIcon(
    icon: LucideIcon,
    size: Int = 24,
    strokeWidth: Int = 2,
    className: String? = null,
    label: String? = null,
    id: String = "",
): Span {
    require(size > 0) { "Lucide icon size must be greater than zero" }
    require(strokeWidth > 0) { "Lucide icon stroke width must be greater than zero" }
    require(label == null || label.isNotBlank()) { "A Lucide icon label must not be blank" }

    val svg = buildString {
        append("<svg xmlns=\"http://www.w3.org/2000/svg\"")
        append(" width=\"$size\" height=\"$size\" viewBox=\"0 0 24 24\"")
        append(" fill=\"none\" stroke=\"currentColor\" stroke-width=\"$strokeWidth\"")
        append(" stroke-linecap=\"round\" stroke-linejoin=\"round\" focusable=\"false\"")
        className?.takeIf(String::isNotBlank)?.let {
            append(" class=\"${it.escapeHtmlAttribute()}\"")
        }
        if (label == null) {
            append(" aria-hidden=\"true\"")
        } else {
            append(" role=\"img\" aria-label=\"${label.escapeHtmlAttribute()}\"")
        }
        append(">")
        append(icon.elements)
        append("</svg>")
    }

    return inlineLiteralHTML(svg, id)
}

private fun String.escapeHtmlAttribute(): String = buildString(length) {
    for (character in this@escapeHtmlAttribute) {
        when (character) {
            '&' -> append("&amp;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            else -> append(character)
        }
    }
}