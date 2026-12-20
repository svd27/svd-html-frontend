@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import svd.ui.html.Tag
import web.dom.Element
import web.events.Event
import web.events.EventType
import web.html.HTMLDivElement
import web.html.HTMLElement

internal class ComponentTestHost(parentScope: CoroutineScope) : CustomContainer<HTMLDivElement>(Tag.Div) {
    private val hostJob = SupervisorJob()

    init {
        val hostScope = CoroutineScope(parentScope.coroutineContext.minusKey(Job) + hostJob)
        provideComponentCoroutineScope(hostScope)
        parentScope.coroutineContext[Job]?.invokeOnCompletion { hostJob.cancel() }
    }
}

internal fun Element.dispatchClick() {
    unsafeCast<HTMLElement>().dispatchEvent(Event("click".toJsString().unsafeCast<EventType<Event>>()))
}