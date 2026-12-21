package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLDivElement

/**
 * A semantic page shell with header, start/end aside, main, and footer regions.
 *
 * With [fillViewport], the shell pins to the viewport height while header/footer stay visible and
 * main and side asides scroll independently. Setting [startAsideMinimizable] or [endAsideMinimizable]
 * lets that region collapse out of view behind a floating toggle button (and slide over content on
 * narrow screens); non-minimizable regions render no toggle.
 */
class AppLayout(
    id: String = "",
    fillViewport: Boolean = false,
    startAsideMinimizable: Boolean = false,
    endAsideMinimizable: Boolean = false,
    startAsideLabel: String = "Sidebar",
    endAsideLabel: String = "Panel",
    startAsideInitiallyMinimized: Boolean = false,
    endAsideInitiallyMinimized: Boolean = false,
    onMinimizedChange: ((LayoutRegion, Boolean) -> Unit)? = null,
) : Container<HTMLDivElement>(Tag.Div, id) {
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
        addClass("applayout")
        if (fillViewport) addClass("applayout--viewport")
        if (minimizer != null) addClass("applayout--minimizable")
    }

    /** Sets whether the start aside is currently minimized; has no effect when it is not minimizable. */
    var startAsideMinimized: Boolean
        get() = minimizer?.isMinimized(LayoutRegion.START) == true
        set(value) = minimizer?.setMinimized(LayoutRegion.START, value) ?: Unit

    /** Sets whether the end aside is currently minimized; has no effect when it is not minimizable. */
    var endAsideMinimized: Boolean
        get() = minimizer?.isMinimized(LayoutRegion.END) == true
        set(value) = minimizer?.setMinimized(LayoutRegion.END, value) ?: Unit

    fun header(init: Header.() -> Unit = {}): Header =
        add("header", Header::class, ::Header) {
            init()
        }

    fun startAside(init: Aside.() -> Unit = {}): Aside =
        add("start", Aside::class, ::Aside) {
            addClass("start")
            minimizer?.register(LayoutRegion.START, this, startInitiallyMinimized)
            init()
        }

    fun main(init: Main.() -> Unit = {}): Main =
        add("main", Main::class, ::Main) {
            init()
        }

    fun endAside(init: Aside.() -> Unit = {}): Aside =
        add("end", Aside::class, ::Aside) {
            addClass("end")
            minimizer?.register(LayoutRegion.END, this, endInitiallyMinimized)
            init()
        }

    fun footer(init: Footer.() -> Unit = {}): Footer =
        add("footer", Footer::class, ::Footer) {
            init()
        }
}

/** Adds a managed [AppLayout] page shell with optional viewport sizing and minimizable side regions. */
fun Container<*>.appLayout(
    id: String = "",
    fillViewport: Boolean = false,
    startAsideMinimizable: Boolean = false,
    endAsideMinimizable: Boolean = false,
    startAsideLabel: String = "Sidebar",
    endAsideLabel: String = "Panel",
    startAsideInitiallyMinimized: Boolean = false,
    endAsideInitiallyMinimized: Boolean = false,
    onMinimizedChange: ((LayoutRegion, Boolean) -> Unit)? = null,
    init: AppLayout.() -> Unit = {},
): AppLayout = add(
    id,
    AppLayout::class,
    {
        AppLayout(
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
    },
    init,
)
