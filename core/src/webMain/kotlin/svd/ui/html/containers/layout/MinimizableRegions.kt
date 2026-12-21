@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers.layout

import svd.ui.html.containers.Aside
import svd.ui.html.containers.Button
import svd.ui.html.containers.Container
import svd.ui.html.containers.addClass
import svd.ui.html.containers.button
import svd.ui.html.containers.div
import svd.ui.html.containers.inlineLiteralHTML
import svd.ui.html.containers.onClick
import svd.ui.html.containers.onEvent
import svd.ui.html.mutationObserverInit
import web.events.Event
import web.keyboard.KeyboardEvent
import web.mutation.MutationObserver
import web.window.window
import kotlin.js.JsAny
import kotlin.js.unsafeCast

private external interface MediaQueryListInterop : JsAny {
    val matches: Boolean
    fun addEventListener(type: String, listener: (Event) -> Unit)
    fun removeEventListener(type: String, listener: (Event) -> Unit)
}

private external interface WindowMatchMediaInterop : JsAny {
    fun matchMedia(query: String): MediaQueryListInterop
}

/** Identifies an outer side region of a layout container. */
enum class LayoutRegion(internal val area: String) {
    START("start"),
    END("end"),
}

private var nextMinimizableLayoutId = 0

/**
 * Manages opt-in minimizable side regions for a layout container.
 *
 * Collapsed regions carry `data-minimized`, `inert`, and `aria-hidden`, while the layout root carries
 * `data-minimized-start` / `data-minimized-end` so its stylesheet can collapse the grid track. Each attached
 * minimizable region gets a floating toggle button (`aria-expanded`, `aria-controls`); on narrow viewports an
 * expanded region behaves as a drawer with a backdrop, and `Escape` collapses open regions.
 */
class MinimizableRegions(
    private val host: Container<*>,
    private val minimizableRegions: Set<LayoutRegion>,
    private val startLabel: String,
    private val endLabel: String,
    private val onMinimizedChange: ((LayoutRegion, Boolean) -> Unit)? = null,
) {
    private val regions = mutableMapOf<LayoutRegion, Aside>()
    private val minimized = mutableMapOf<LayoutRegion, Boolean>()
    private val toggles = mutableMapOf<LayoutRegion, Button>()
    private val hostDomId = host.element.getAttribute("id")?.takeIf(String::isNotBlank)
        ?: "svd-layout-${nextMinimizableLayoutId++}".also { host.element.setAttribute("id", it) }
    private val mobileQuery = window.unsafeCast<WindowMatchMediaInterop>().matchMedia("(max-width: 48rem)")
    private val backdrop = host.div {
        addClass("region-backdrop")
        element.setAttribute("hidden", "")
        element.setAttribute("aria-hidden", "true")
    }

    init {
        minimizableRegions.forEach { region ->
            minimized[region] = false
            toggles[region] = host.button {
                addClass("region-toggle")
                element.setAttribute("type", "button")
                element.setAttribute("data-region", region.area)
                element.setAttribute("aria-expanded", "false")
                element.setAttribute("aria-controls", "${hostDomId}-${region.area}-aside")
                element.setAttribute("hidden", "")
                onClick { toggle(region) }
            }
        }

        val observer = MutationObserver { _, _ -> sync() }
        observer.observe(host.element, mutationObserverInit(childList = true))
        host.addLifecycleDisposer { observer.disconnect() }

        val mediaListener: (Event) -> Unit = { sync() }
        mobileQuery.addEventListener("change", mediaListener)
        host.addLifecycleDisposer { mobileQuery.removeEventListener("change", mediaListener) }

        backdrop.onClick { collapseAll() }
        host.onEvent {
            keyDown { event ->
                val keyboardEvent = event.unsafeCast<KeyboardEvent>()
                if (keyboardEvent.key == "Escape" && !keyboardEvent.defaultPrevented) {
                    collapseAll()
                }
            }
        }
    }

    /** Registers [aside] as the content region for [region] and applies its initial collapsed state. */
    fun register(region: LayoutRegion, aside: Aside, initiallyMinimized: Boolean) {
        regions[region] = aside
        if (aside.element.getAttribute("id").isNullOrBlank()) {
            aside.element.setAttribute("id", "${hostDomId}-${region.area}-aside")
        }
        if (minimized[region] != initiallyMinimized) {
            minimized[region] = initiallyMinimized
            onMinimizedChange?.invoke(region, initiallyMinimized)
        }
        sync()
    }

    /** Returns whether [region] is currently minimized. */
    fun isMinimized(region: LayoutRegion): Boolean = minimized[region] == true

    /** Minimizes or expands [region] and updates its toggle and the drawer backdrop. */
    fun setMinimized(region: LayoutRegion, value: Boolean) {
        if (region !in minimizableRegions) return
        if (minimized[region] == value) return
        minimized[region] = value
        sync()
        onMinimizedChange?.invoke(region, value)
    }

    /** Toggles whether [region] is minimized. */
    fun toggle(region: LayoutRegion) = setMinimized(region, !isMinimized(region))

    private fun collapseAll() {
        minimizableRegions.filterNot(::isMinimized).forEach { setMinimized(it, true) }
    }

    private fun isAttached(region: LayoutRegion): Boolean =
        region in minimizableRegions && regions[region]?.element?.parentNode === host.element

    private fun sync() {
        LayoutRegion.entries.forEach { region ->
            val toggle = toggles[region] ?: return@forEach
            val attached = isAttached(region)
            if (attached) toggle.element.removeAttribute("hidden") else toggle.element.setAttribute("hidden", "")
            if (!attached) return@forEach

            val aside = requireNotNull(regions[region])
            val isMinimized = isMinimized(region)
            if (isMinimized) {
                aside.element.setAttribute("data-minimized", "")
                aside.element.setAttribute("inert", "")
                aside.element.setAttribute("aria-hidden", "true")
                host.element.setAttribute("data-minimized-${region.area}", "")
            } else {
                aside.element.removeAttribute("data-minimized")
                aside.element.removeAttribute("inert")
                aside.element.removeAttribute("aria-hidden")
                host.element.removeAttribute("data-minimized-${region.area}")
            }
            toggle.element.setAttribute("aria-expanded", (!isMinimized).toString())
            val label = if (region == LayoutRegion.START) startLabel else endLabel
            toggle.element.setAttribute("aria-label", if (isMinimized) "Show $label" else "Hide $label")
            toggle.element.textContent = ""
            toggle.inlineLiteralHTML(chevronSvg(region, isMinimized))
        }
        val drawerOpen = mobileQuery.matches && LayoutRegion.entries.any { isAttached(it) && !isMinimized(it) }
        if (drawerOpen) backdrop.element.removeAttribute("hidden") else backdrop.element.setAttribute("hidden", "")
    }

    private fun chevronSvg(region: LayoutRegion, isMinimized: Boolean): String {
        val pointsRight = (region == LayoutRegion.START) == isMinimized
        val path = if (pointsRight) "m9 18 6-6-6-6" else "m15 18-6-6 6-6"
        return """<svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false"><path d="$path"></path></svg>"""
    }
}
