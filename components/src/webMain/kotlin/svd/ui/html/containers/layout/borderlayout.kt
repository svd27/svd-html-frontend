package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLElement

/**
 * An independent article layout with header, sidebars, center content, and footer slots.
 *
 * With [fillViewport], the layout fills its parent's height with a bounded center track: header and
 * footer stay visible while the center section and side asides scroll independently. Setting
 * [startAsideMinimizable] or [endAsideMinimizable] lets that region collapse behind a floating toggle
 * button (and slide over content on narrow screens); non-minimizable regions render no toggle.
 */
class BorderLayout(
    id: String = "",
    fillViewport: Boolean = false,
    startAsideMinimizable: Boolean = false,
    endAsideMinimizable: Boolean = false,
    startAsideLabel: String = "Sidebar",
    endAsideLabel: String = "Panel",
    startAsideInitiallyMinimized: Boolean = false,
    endAsideInitiallyMinimized: Boolean = false,
    onMinimizedChange: ((LayoutRegion, Boolean) -> Unit)? = null,
) : CustomContainer<HTMLElement>(Tag.Article, id) {
    private val minimizer: MinimizableRegions? =
        if (startAsideMinimizable || endAsideMinimizable) {
            MinimizableRegions(
                host = this,
                minimizableRegions = buildSet {
                    if (startAsideMinimizable) add(LayoutRegion.START)
                    if (endAsideMinimizable) add(LayoutRegion.END)
                },
                startLabel = startAsideLabel,
                endLabel = endAsideLabel,
                onMinimizedChange = onMinimizedChange,
            )
        } else {
            null
        }

    private val startInitiallyMinimized = startAsideInitiallyMinimized
    private val endInitiallyMinimized = endAsideInitiallyMinimized

    init {
        addClass("borderlayout")
        if (fillViewport) addClass("borderlayout--viewport")
        if (minimizer != null) addClass("borderlayout--minimizable")
    }

    /** Sets whether the start aside is currently minimized; has no effect when it is not minimizable. */
    var startAsideMinimized: Boolean
        get() = minimizer?.isMinimized(LayoutRegion.START) == true
        set(value) = minimizer?.setMinimized(LayoutRegion.START, value) ?: Unit

    /** Sets whether the end aside is currently minimized; has no effect when it is not minimizable. */
    var endAsideMinimized: Boolean
        get() = minimizer?.isMinimized(LayoutRegion.END) == true
        set(value) = minimizer?.setMinimized(LayoutRegion.END, value) ?: Unit

    fun header(init: Header.() -> Unit = {}): Header = renderChild("header", Header::class, ::Header, init)

    fun startAside(init: Aside.() -> Unit = {}): Aside = renderChild("start", Aside::class, ::Aside) {
        addClass("start")
        minimizer?.register(LayoutRegion.START, this, startInitiallyMinimized)
        init()
    }

    fun center(init: Section.() -> Unit = {}): Section = renderChild("center", Section::class, ::Section) {
        addClass("center")
        init()
    }

    fun endAside(init: Aside.() -> Unit = {}): Aside = renderChild("end", Aside::class, ::Aside) {
        addClass("end")
        minimizer?.register(LayoutRegion.END, this, endInitiallyMinimized)
        init()
    }

    fun footer(init: Footer.() -> Unit = {}): Footer = renderChild("footer", Footer::class, ::Footer, init)
}

/** Adds a managed [BorderLayout] article with optional viewport sizing and minimizable side regions. */
fun Container<*>.borderLayout(
    id: String = "",
    fillViewport: Boolean = false,
    startAsideMinimizable: Boolean = false,
    endAsideMinimizable: Boolean = false,
    startAsideLabel: String = "Sidebar",
    endAsideLabel: String = "Panel",
    startAsideInitiallyMinimized: Boolean = false,
    endAsideInitiallyMinimized: Boolean = false,
    onMinimizedChange: ((LayoutRegion, Boolean) -> Unit)? = null,
    init: BorderLayout.() -> Unit = {},
): BorderLayout =
    if (id.isBlank()) {
        managedComponent(BorderLayout::class, {
            BorderLayout(
                id = id,
                fillViewport = fillViewport,
                startAsideMinimizable = startAsideMinimizable,
                endAsideMinimizable = endAsideMinimizable,
                startAsideLabel = startAsideLabel,
                endAsideLabel = endAsideLabel,
                startAsideInitiallyMinimized = startAsideInitiallyMinimized,
                endAsideInitiallyMinimized = endAsideInitiallyMinimized,
                onMinimizedChange = onMinimizedChange,
            )
        }, init)
    } else {
        managedComponent(id, BorderLayout::class, {
            BorderLayout(
                id = id,
                fillViewport = fillViewport,
                startAsideMinimizable = startAsideMinimizable,
                endAsideMinimizable = endAsideMinimizable,
                startAsideLabel = startAsideLabel,
                endAsideLabel = endAsideLabel,
                startAsideInitiallyMinimized = startAsideInitiallyMinimized,
                endAsideInitiallyMinimized = endAsideInitiallyMinimized,
                onMinimizedChange = onMinimizedChange,
            )
        }, init)
    }
