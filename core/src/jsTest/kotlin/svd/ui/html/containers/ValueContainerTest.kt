@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import svd.ui.html.BoundCollection
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import web.events.Event
import web.events.EventType

class ValueContainerTest {
    private val changeEventType = "change".toJsString().unsafeCast<EventType<Event>>()
    private val inputEventType = "input".toJsString().unsafeCast<EventType<Event>>()

    @Test
    fun valueChangesCaptureCommittedValuesWhenChangeEventsFire() = runTest {
        val input = TextInput()
        val values = mutableListOf<String>()
        val collector = launch(BoundCollection(), start = CoroutineStart.UNDISPATCHED) {
            input.valueChangesFlow().collect { values += it }
        }
        runCurrent()

        input.value = "programmatic"
        runCurrent()
        assertTrue(values.isEmpty())

        input.value = "live input"
        input.element.dispatchEvent(Event(inputEventType))
        runCurrent()
        assertTrue(values.isEmpty())

        input.value = "first"
        input.element.dispatchEvent(Event(changeEventType))
        input.value = "second"
        input.element.dispatchEvent(Event(changeEventType))
        runCurrent()

        assertEquals(listOf("first", "second"), values)

        collector.cancel()
        runCurrent()
        input.dispose()
    }

    @Test
    fun cancellingValueChangesCollectionRemovesItsListener() = runTest {
        val input = TextInput()
        val values = mutableListOf<String>()
        val collector = launch(BoundCollection(), start = CoroutineStart.UNDISPATCHED) {
            input.valueChangesFlow().collect { values += it }
        }
        runCurrent()

        collector.cancel()
        runCurrent()
        input.value = "after cancellation"
        input.element.dispatchEvent(Event(changeEventType))
        runCurrent()

        assertTrue(values.isEmpty())
        input.dispose()
    }

    @Test
    fun disposingInputCompletesValueChangesCollectionAndRemovesItsListener() = runTest {
        val input = TextInput()
        val values = mutableListOf<String>()
        val collectionCompleted = CompletableDeferred<Unit>()
        launch(BoundCollection(), start = CoroutineStart.UNDISPATCHED) {
            input.valueChangesFlow().collect { values += it }
            collectionCompleted.complete(Unit)
        }
        runCurrent()

        input.dispose()
        runCurrent()
        input.value = "after disposal"
        input.element.dispatchEvent(Event(changeEventType))
        runCurrent()

        assertTrue(collectionCompleted.isCompleted)
        assertTrue(values.isEmpty())
    }
}