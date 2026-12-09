package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.HTMLDivElement
import web.html.HTMLElement

/** Controls whether a native popover is light-dismissed or must be dismissed explicitly. */
enum class PopoverMode(internal val attributeValue: String) {
    /** Closes when the user clicks outside, presses Escape, or opens another auto popover. */
    AUTO("auto"),

    /** Remains open until [Popover.hide] or [Popover.toggle] is called. */
    MANUAL("manual"),
}

/** A managed native HTML popover. The browser handles top-layer display and dismissal behavior. */
class Popover internal constructor(
    id: String = "",
    mode: PopoverMode = PopoverMode.AUTO,
) : Container<HTMLDivElement>(Tag.Div, id) {
    init {
        element.setAttribute("popover", mode.attributeValue)
    }

    /** Whether the browser currently displays this popover. */
    val isOpen: Boolean
        get() = element.matches(":popover-open")

    /** Opens the popover in the browser's top layer. */
    fun show() = element.showPopover()

    /** Closes the popover. */
    fun hide() = element.hidePopover()

    /** Toggles the popover and returns whether it is open after the operation. */
    fun toggle(): Boolean = element.togglePopover()
}

/** Adds a managed native popover. Automatic light dismissal is used by default. */
fun <T : HTMLElement> Container<T>.popover(
    id: String = "",
    mode: PopoverMode = PopoverMode.AUTO,
    init: Popover.() -> Unit = {},
): Popover = add(id, Popover::class, { Popover(id, mode) }, init)