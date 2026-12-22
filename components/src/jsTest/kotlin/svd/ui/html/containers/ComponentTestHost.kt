@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlin.js.js
import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import svd.ui.html.Tag
import web.dom.Element
import web.events.Event
import web.events.EventInit
import web.events.EventType
import web.html.HTMLDivElement
import web.html.HTMLElement

private fun syntheticEventInit(): EventInit = js("({ bubbles: true })")

internal class ComponentTestHost(parentScope: CoroutineScope) : CustomContainer<HTMLDivElement>(Tag.Div) {
    private val hostJob = SupervisorJob()

    init {
        val hostScope = CoroutineScope(parentScope.coroutineContext.minusKey(Job) + hostJob)
        provideComponentCoroutineScope(hostScope)
        parentScope.coroutineContext[Job]?.invokeOnCompletion { hostJob.cancel() }
    }
}

internal fun Element.dispatchClick() {
    dispatchDomEvent("click")
}

internal fun Element.dispatchDomEvent(type: String) {
    val eventType = type.toJsString().unsafeCast<EventType<Event>>()
    val event = Event(eventType, syntheticEventInit())
    check(event.bubbles)
    unsafeCast<HTMLElement>().dispatchEvent(event)
}