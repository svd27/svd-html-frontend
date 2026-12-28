package svd.ui.html.containers

import kotlinx.coroutines.CoroutineStart
import web.events.Event
import web.events.EventType
import web.events.addEventListener
import web.events.removeEventListener

private class EventHandlerBinding(
    private val container: Container<*>,
    private val type: EventType<Event>,
    handler: (Event) -> Unit
) : BindingHandle {
    private var handler: (Event) -> Unit = handler
    private val listener: (Event) -> Unit = { event -> this@EventHandlerBinding.handler(event) }

    init {
        container.element.addEventListener(type, listener)
    }

    fun refresh(newHandler: (Event) -> Unit) {
        handler = newHandler
    }

    override fun dispose() {
        container.element.removeEventListener(type, listener)
    }
}

private fun <T : Container<*>> T.registerEventHandler(
    type: EventType<Event>,
    handler: suspend T.(Event) -> Unit
) {
    val trampoline: (Event) -> Unit = { event ->
        launchEventHandler(start = CoroutineStart.UNDISPATCHED) { this@registerEventHandler.handler(event) }
    }
    registerBinding(
        role = type,
        create = { EventHandlerBinding(this, type, trampoline) },
        refresh = { (it as EventHandlerBinding).refresh(trampoline) }
    )
}

class ContainerEventHandlers<T : Container<*>> internal constructor(private val container: T) {
    fun enter(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(pointerEnterEventType, handler)

    fun exit(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(pointerLeaveEventType, handler)

    fun click(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(clickEventType, handler)

    fun change(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(changeEventType, handler)

    fun input(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(inputEventType, handler)

    fun focus(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(focusEventType, handler)

    fun blur(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(blurEventType, handler)

    fun doubleClick(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(doubleClickEventType, handler)

    fun pointerDown(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(pointerDownEventType, handler)

    fun pointerMove(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(pointerMoveEventType, handler)

    fun pointerUp(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(pointerUpEventType, handler)

    fun pointerCancel(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(pointerCancelEventType, handler)

    fun keyDown(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(keyDownEventType, handler)

    fun keyUp(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(keyUpEventType, handler)

    fun submit(handler: suspend T.(Event) -> Unit) = container.registerEventHandler(submitEventType, handler)
}

fun <T : Container<*>> T.onEvent(init: ContainerEventHandlers<T>.() -> Unit) {
    ContainerEventHandlers(this).init()
}

fun <T : Container<*>> T.onClick(handler: suspend T.(Event) -> Unit) = onEvent { click(handler) }
