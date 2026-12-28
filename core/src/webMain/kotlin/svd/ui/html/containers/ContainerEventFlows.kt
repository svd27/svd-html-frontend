@file:OptIn(ExperimentalCoroutinesApi::class, kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import svd.ui.html.BoundCollection
import web.events.Event
import web.events.EventType
import web.events.addEventListener
import web.events.removeEventListener
import web.html.HTMLElement

internal val pointerEnterEventType: EventType<Event> = js("'pointerenter'")
internal val pointerLeaveEventType: EventType<Event> = js("'pointerleave'")
internal val clickEventType: EventType<Event> = js("'click'")
internal val doubleClickEventType: EventType<Event> = js("'dblclick'")
internal val pointerDownEventType: EventType<Event> = js("'pointerdown'")
internal val pointerMoveEventType: EventType<Event> = js("'pointermove'")
internal val pointerUpEventType: EventType<Event> = js("'pointerup'")
internal val pointerCancelEventType: EventType<Event> = js("'pointercancel'")
internal val keyDownEventType: EventType<Event> = js("'keydown'")
internal val keyUpEventType: EventType<Event> = js("'keyup'")
internal val inputEventType: EventType<Event> = js("'input'")
internal val focusEventType: EventType<Event> = js("'focus'")
internal val blurEventType: EventType<Event> = js("'blur'")
internal val submitEventType: EventType<Event> = js("'submit'")

internal val changeEventType: EventType<Event> = js("'change'")

fun Container<*>.clickedFlow(): Flow<Event> = eventFlow(clickEventType)

fun Container<*>.changedFlow(): Flow<Event> = eventFlow(changeEventType)

fun Container<*>.inputFlow(): Flow<Event> = eventFlow(inputEventType)

fun Container<*>.submittedFlow(): Flow<Event> = eventFlow(submitEventType)

fun Container<*>.focusedFlow(): Flow<Event> = eventFlow(focusEventType)

fun Container<*>.blurredFlow(): Flow<Event> = eventFlow(blurEventType)

fun Container<*>.pointerEnteredFlow(): Flow<Event> = eventFlow(pointerEnterEventType)

fun Container<*>.pointerExitedFlow(): Flow<Event> = eventFlow(pointerLeaveEventType)

fun Container<*>.pointerLeftFlow(): Flow<Event> = pointerExitedFlow()

fun Container<*>.keyDownFlow(): Flow<Event> = eventFlow("keydown")

fun Container<*>.keyUpFlow(): Flow<Event> = eventFlow(keyUpEventType)

val Container<*>.clickEvents: Flow<Event>
    get() = clickedFlow()

val Container<*>.pointerEnterEvents: Flow<Event>
    get() = pointerEnteredFlow()

val Container<*>.pointerExitEvents: Flow<Event>
    get() = pointerExitedFlow()

fun Container<*>.eventFlow(type: String): Flow<Event> =
    eventFlow(type.toJsString().unsafeCast<EventType<Event>>())

fun <T : HTMLElement, U> Container<T>.mappedEventFlow(
    type: String,
    transform: Container<T>.(Event) -> U
): Flow<U> = containerMappedEventFlow(type.toJsString().unsafeCast<EventType<Event>>(), transform)

internal fun <T : HTMLElement, E : Event, U> Container<T>.containerMappedEventFlow(
    type: EventType<E>,
    transform: Container<T>.(E) -> U
): Flow<U> = callbackFlow {
    check(coroutineContext[BoundCollection] != null) {
        "Event flows must be collected through a reconciled binding such as bindValues or bindTo, " +
            "or in a container-owned scope; this collector has no owner and would stack listeners on every collection."
    }
    val listener: (E) -> Unit = listener@{ event ->
        if (trySend(transform(event)).isFailure) return@listener
    }
    val disposeSubscription = {
        element.removeEventListener(type, listener)
        close()
        Unit
    }
    val unregisterDisposer = addLifecycleDisposer(disposeSubscription)
        ?: return@callbackFlow

    element.addEventListener(type, listener)
    awaitClose {
        element.removeEventListener(type, listener)
        unregisterDisposer()
    }
}