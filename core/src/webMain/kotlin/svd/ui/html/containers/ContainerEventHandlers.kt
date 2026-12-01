package svd.ui.html.containers

import web.events.Event

class ContainerEventHandlers<T : Container<*>> internal constructor(private val container: T) {
    fun enter(handler: suspend T.(Event) -> Unit) {
        container.addEventListener(pointerEnterEventType) { event: Event ->
            container.launchEventHandler { container.handler(event) }
        }
    }

    fun exit(handler: suspend T.(Event) -> Unit) {
        container.addEventListener(pointerLeaveEventType) { event: Event ->
            container.launchEventHandler { container.handler(event) }
        }
    }

    fun click(handler: suspend T.(Event) -> Unit) {
        container.addEventListener(clickEventType) { event: Event ->
            container.launchEventHandler { container.handler(event) }
        }
    }
}

fun <T : Container<*>> T.onEvent(init: ContainerEventHandlers<T>.() -> Unit) {
    ContainerEventHandlers(this).init()
}