@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import svd.ui.html.BoundCollection
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import svd.ui.html.nearestCoroutineScope
import web.events.Event
import web.events.EventType

class ContainerDisposalTest {
    private val clickEventType = "click".toJsString().unsafeCast<EventType<Event>>()

    @Test
    fun disposingParentStopsChildEventFlowsAndBindings() = runTest {
        val parent = Div()
        parent.provideCoroutineScope(this)
        val parentJob = parent.element.nearestCoroutineScope().coroutineContext[Job]!!
        val child = parent.div {}
        var receivedEvents = 0
        val events = launch(BoundCollection()) {
            child.clickedFlow().collect { receivedEvents++ }
        }
        val bindingStopped = CompletableDeferred<Unit>()
        child.bindValues(
            flow<Unit> {
                try {
                    awaitCancellation()
                } finally {
                    bindingStopped.complete(Unit)
                }
            }
        ) {}
        runCurrent()

        child.element.dispatchEvent(Event(clickEventType))
        runCurrent()
        assertEquals(1, receivedEvents)

        parent.element.removeChild(child.element)
        withContext(Dispatchers.Main) { delay(1) }
        runCurrent()
        events.join()
        assertTrue(bindingStopped.isCompleted)
        assertTrue(parentJob.isActive)

        child.element.dispatchEvent(Event(clickEventType))
        runCurrent()
        assertEquals(1, receivedEvents)

        parent.dispose()
        assertFalse(parentJob.isActive)
    }

    @Test
    fun disposingChildCancelsItsScopeButKeepsParentScopeActive() = runTest {
        val parent = Div()
        parent.provideCoroutineScope(this)
        val child = parent.div {}
        child.provideCoroutineScope(parent.element.nearestCoroutineScope())
        val parentJob = parent.element.nearestCoroutineScope().coroutineContext[Job]!!
        val childJob = child.element.nearestCoroutineScope().launch {
            awaitCancellation()
        }
        runCurrent()

        child.dispose()
        runCurrent()

        assertTrue(childJob.isCancelled)
        assertTrue(parentJob.isActive)

        parent.dispose()
        assertFalse(parentJob.isActive)
    }

    @Test
    fun disposingContainerRemovesEventHandlerAndCancelsItsRunningJob() = runTest {
        val parent = Div()
        parent.provideCoroutineScope(this)
        val child = parent.div {}
        val handlerStarted = CompletableDeferred<Unit>()
        val handlerCancelled = CompletableDeferred<Unit>()
        var handlerCalls = 0

        child.onEvent {
            click {
                handlerCalls++
                handlerStarted.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    handlerCancelled.complete(Unit)
                }
            }
        }

        child.element.dispatchEvent(Event(clickEventType))
        runCurrent()
        assertTrue(handlerStarted.isCompleted)
        assertEquals(1, handlerCalls)

        child.dispose()
        runCurrent()
        assertTrue(handlerCancelled.isCompleted)

        child.element.dispatchEvent(Event(clickEventType))
        runCurrent()
        assertEquals(1, handlerCalls)
        parent.dispose()
    }
}