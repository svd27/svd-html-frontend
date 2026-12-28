@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers.layout

import svd.ui.html.Tag
import svd.ui.html.containers.*
import web.html.HTMLElement
import web.keyboard.KeyboardEvent
import kotlin.js.JsAny
import kotlin.js.unsafeCast
import kotlin.math.roundToInt

private external interface PointerEventInterop : JsAny {
    val pointerId: Int
    val isPrimary: Boolean
    val button: Int
    val clientX: Double
}

/**
 * An independent article layout with header, sidebars, center content, and footer slots.
 *
 * With [fillViewport], the layout fills its parent's height with a bounded center track: header and
 * footer stay visible while the center section and side asides scroll independently. Setting
 * [startAsideMinimizable] or [endAsideMinimizable] lets that region collapse behind a floating toggle
 * button (and slide over content on narrow screens); non-minimizable regions render no toggle. The end aside can
 * optionally be resized with a keyboard-accessible separator. Its width limits are fractions of the layout width
 * (for example, `0.4f` is 40%).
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
    endAsideResizable: Boolean = false,
    endAsideInitialWidth: Float = 0.3f,
    endAsideMinWidth: Float = 0.2f,
    endAsideMaxWidth: Float = 0.4f,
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
    private var endAsideResizer: ResizableEndAside? = null

    init {
        addClass("borderlayout")
        if (fillViewport) addClass("borderlayout--viewport")
        if (minimizer != null) addClass("borderlayout--minimizable")
        if (endAsideResizable) {
            addClass("borderlayout--resizable-end")
            endAsideResizer = ResizableEndAside(
                host = this,
                label = endAsideLabel,
                initialWidth = endAsideInitialWidth,
                minimumWidth = endAsideMinWidth,
                maximumWidth = endAsideMaxWidth,
            )
        }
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
        endAsideResizer?.register(this)
    }

    fun footer(init: Footer.() -> Unit = {}): Footer = renderChild("footer", Footer::class, ::Footer, init)
}

/** Adds a managed [BorderLayout] with optional viewport sizing, minimizable regions, and a resizable end aside. */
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
    endAsideResizable: Boolean = false,
    endAsideInitialWidth: Float = 0.3f,
    endAsideMinWidth: Float = 0.2f,
    endAsideMaxWidth: Float = 0.4f,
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
                endAsideResizable = endAsideResizable,
                endAsideInitialWidth = endAsideInitialWidth,
                endAsideMinWidth = endAsideMinWidth,
                endAsideMaxWidth = endAsideMaxWidth,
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
                endAsideResizable = endAsideResizable,
                endAsideInitialWidth = endAsideInitialWidth,
                endAsideMinWidth = endAsideMinWidth,
                endAsideMaxWidth = endAsideMaxWidth,
            )
        }, init)
    }

private class ResizableEndAside(
    private val host: Container<*>,
    private val label: String,
    initialWidth: Float,
    private val minimumWidth: Float,
    private val maximumWidth: Float,
) {
    private var width = initialWidth
    private var activePointerId: Int? = null
    private var dragStartX = 0.0
    private var dragStartWidth = initialWidth

    private val handle = host.div()

    init {
        require(
            minimumWidth > 0f && maximumWidth <= 1f && minimumWidth <= initialWidth && initialWidth <= maximumWidth,
        ) {
            "Resizable end aside widths must satisfy 0 < min <= initial <= max <= 1"
        }
        handle.addClass("borderlayout-end-resizer")
        handle.element.setAttribute("role", "separator")
        handle.element.setAttribute("aria-orientation", "vertical")
        handle.element.setAttribute("aria-label", "Resize $label")
        handle.element.setAttribute("tabindex", "0")
        handle.element.setAttribute("hidden", "")
        host.element.style.setProperty("--borderlayout-end-width", initialWidth.toPercent())
        host.element.style.setProperty("--borderlayout-end-max-width", maximumWidth.toPercent())
        handle.onEvent {
            pointerDown { event ->
                val pointerEvent = event.unsafeCast<PointerEventInterop>()
                if (!pointerEvent.isPrimary || pointerEvent.button != 0) return@pointerDown
                activePointerId = pointerEvent.pointerId
                dragStartX = pointerEvent.clientX
                dragStartWidth = width
                event.preventDefault()
                handle.element.setPointerCapture(pointerEvent.pointerId)
            }
            pointerMove { event ->
                val pointerEvent = event.unsafeCast<PointerEventInterop>()
                if (pointerEvent.pointerId != activePointerId) return@pointerMove
                val layoutWidth = host.element.getBoundingClientRect().width
                if (layoutWidth <= 0.0) return@pointerMove
                setWidth(dragStartWidth + ((dragStartX - pointerEvent.clientX) / layoutWidth).toFloat())
            }
            pointerUp { event -> finishPointer(event.unsafeCast<PointerEventInterop>().pointerId) }
            pointerCancel { event -> finishPointer(event.unsafeCast<PointerEventInterop>().pointerId) }
            keyDown { event ->
                val keyboardEvent = event.unsafeCast<KeyboardEvent>()
                val nextWidth = when (keyboardEvent.key) {
                    "ArrowLeft" -> width + RESIZE_STEP
                    "ArrowRight" -> width - RESIZE_STEP
                    "Home" -> minimumWidth
                    "End" -> maximumWidth
                    else -> return@keyDown
                }
                keyboardEvent.preventDefault()
                setWidth(nextWidth)
            }
        }
    }

    fun register(aside: Aside) {
        val asideId = aside.element.getAttribute("id")
        if (!asideId.isNullOrBlank()) handle.element.setAttribute("aria-controls", asideId)
        handle.element.removeAttribute("hidden")
        updateAccessibility()
    }

    private fun finishPointer(pointerId: Int) {
        if (pointerId == activePointerId) activePointerId = null
    }

    private fun setWidth(newWidth: Float) {
        width = newWidth.coerceIn(minimumWidth, maximumWidth)
        host.element.style.setProperty("--borderlayout-end-width", width.toPercent())
        updateAccessibility()
    }

    private fun updateAccessibility() {
        handle.element.setAttribute("aria-valuemin", minimumWidth.percentValue())
        handle.element.setAttribute("aria-valuemax", maximumWidth.percentValue())
        handle.element.setAttribute("aria-valuenow", width.percentValue())
        handle.element.setAttribute("aria-valuetext", "${width.percentValue()}% width")
    }

    private fun Float.toPercent(): String = "${percentValue()}%"

    private fun Float.percentValue(): String = (this * 100).roundToInt().toString()

    private companion object {
        const val RESIZE_STEP = 0.02f
    }
}
