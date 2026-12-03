@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import web.events.Event
import web.events.EventType

class FormTest {
    private val inputEventType = "input".toJsString().unsafeCast<EventType<Event>>()
    private val blurEventType = "blur".toJsString().unsafeCast<EventType<Event>>()

    @Test
    fun nativeValidationPreventsSubmissionAndInputClearsAccessibleError() = runTest {
        val form = Form()
        form.provideCoroutineScope(this)
        val input = form.textInput {}
        val fieldError = form.div {}
        val textArea = form.textArea {}
        val textAreaError = form.div {}
        val select = form.select {}
        val selectError = form.div {}
        val formError = form.div {}
        form.field("email", input, fieldError)
        form.field("message", textArea, textAreaError)
        form.field("choice", select, selectError)
        input.element.required = true
        textArea.element.required = true
        select.element.required = true
        var submissions = 0
        var submittedValue: String? = null
        form.onSubmit(
            error = formError,
            submit = {
                submissions++
                Result.success(input.value)
            },
            onSuccess = { submittedValue = it }
        )
        awaitBrowserEventLoop()

        assertTrue(form.element.hasAttribute("novalidate"))
        assertFalse(form.element.dispatchEvent(submitEvent()))
        assertEquals(0, submissions)
        assertTrue(fieldError.element.textContent.orEmpty().isNotBlank())
        assertTrue(textAreaError.element.textContent.orEmpty().isNotBlank())
        assertTrue(selectError.element.textContent.orEmpty().isNotBlank())
        assertEquals("true", input.element.getAttribute("aria-invalid"))
        assertTrue(input.element.getAttribute("aria-describedby").orEmpty().contains(fieldError.element.id.toString()))

        input.value = "person@example.com"
        input.element.dispatchEvent(Event(inputEventType))
        textArea.value = "Message"
        textArea.element.dispatchEvent(Event(inputEventType))
        select.element.required = false
        select.element.dispatchEvent(Event(inputEventType))
        assertEquals("", fieldError.element.textContent)
        assertEquals("", textAreaError.element.textContent)
        assertEquals("", selectError.element.textContent)
        assertEquals(null, input.element.getAttribute("aria-invalid"))

        assertFalse(form.element.dispatchEvent(submitEvent()))
        runCurrent()

        assertEquals(1, submissions)
        assertEquals("person@example.com", submittedValue)
        form.dispose()
        runCurrent()
    }

    @Test
    fun customValidationRunsOnBlurAndUsesCurrentValuesOnSubmit() = runTest {
        val form = Form()
        form.provideCoroutineScope(this)
        val password = form.textInput {}
        val passwordError = form.div {}
        val confirmation = form.textInput {}
        val confirmationError = form.div {}
        val formError = form.div {}
        password.element.setAttribute("aria-describedby", "password-hint")
        form.field("password", password, passwordError) { value, _ ->
            if (value.length < 4) "Use at least four characters." else null
        }
        form.field("confirmation", confirmation, confirmationError) { value, values ->
            if (value != values["password"]) "Passwords do not match." else null
        }
        var successfulSubmissions = 0
        form.onSubmit(formError, { Result.success(Unit) }) { successfulSubmissions++ }
        awaitBrowserEventLoop()

        password.value = "abc"
        password.element.dispatchEvent(Event(blurEventType))
        assertEquals("Use at least four characters.", passwordError.element.textContent)
        assertTrue(password.element.getAttribute("aria-describedby").orEmpty().contains("password-hint"))

        password.value = "secret"
        password.element.dispatchEvent(Event(inputEventType))
        confirmation.value = "different"
        confirmation.element.dispatchEvent(Event(blurEventType))
        assertEquals("Passwords do not match.", confirmationError.element.textContent)

        confirmation.value = "secret"
        confirmation.element.dispatchEvent(Event(inputEventType))
        assertEquals("", confirmationError.element.textContent)
        form.element.dispatchEvent(submitEvent())
        runCurrent()

        assertEquals(1, successfulSubmissions)
        assertTrue(password.element.getAttribute("aria-describedby").orEmpty().contains("password-hint"))
        form.dispose()
        runCurrent()
        assertEquals("password-hint", password.element.getAttribute("aria-describedby"))
    }

    @Test
    fun failedResultDisplaysFormErrorAndChangedFieldClearsIt() = runTest {
        val form = Form()
        form.provideCoroutineScope(this)
        val input = form.textInput {}
        val fieldError = form.div {}
        val formError = form.div {}
        formError.element.textContent = "Submission status"
        form.field("name", input, fieldError)
        form.onSubmit<String>(
            error = formError,
            submit = { Result.failure<String>(IllegalStateException("Server rejected the form.")) },
            onSuccess = {}
        )
        awaitBrowserEventLoop()

        form.element.dispatchEvent(submitEvent())
        runCurrent()
        assertEquals("Server rejected the form.", formError.element.textContent)

        input.value = "changed"
        input.element.dispatchEvent(Event(inputEventType))
        assertEquals("Submission status", formError.element.textContent)

        form.onSubmit<String>(
            error = formError,
            submit = { throw IllegalStateException("The callback failed.") },
            onSuccess = {}
        )
        form.element.dispatchEvent(submitEvent())
        runCurrent()
        assertEquals("The callback failed.", formError.element.textContent)

        form.dispose()
        runCurrent()
    }

    @Test
    fun duplicateSubmissionsAreIgnoredUntilTheFirstCompletes() = runTest {
        val form = Form()
        form.provideCoroutineScope(this)
        val input = form.textInput {}
        val fieldError = form.div {}
        val formError = form.div {}
        val result = CompletableDeferred<Result<String>>()
        form.field("name", input, fieldError)
        var submissions = 0
        var successfulValue: String? = null
        form.onSubmit(
            error = formError,
            submit = {
                submissions++
                result.await()
            },
            onSuccess = { successfulValue = it }
        )
        awaitBrowserEventLoop()

        form.element.dispatchEvent(submitEvent())
        form.element.dispatchEvent(submitEvent())
        runCurrent()
        assertEquals(1, submissions)

        result.complete(Result.success("saved"))
        runCurrent()
        assertEquals("saved", successfulValue)
        form.dispose()
        runCurrent()
    }

    @Test
    fun removedNestedFieldNoLongerBlocksSubmissionAndDisposalCancelsWork() = runTest {
        val form = Form()
        form.provideCoroutineScope(this)
        val section = form.div {}
        val input = section.textInput {}
        val fieldError = section.div {}
        val formError = form.div {}
        form.field("nested", input, fieldError) { _, _ -> "invalid" }
        var submissions = 0
        form.onSubmit(formError, { submissions++; Result.success(Unit) }) {}
        awaitBrowserEventLoop()

        form.element.removeChild(section.element)
        awaitBrowserEventLoop()
        form.element.dispatchEvent(submitEvent())
        runCurrent()
        assertEquals(1, submissions)

        val cancellationObserved = CompletableDeferred<Unit>()
        val cancellationForm = Form()
        cancellationForm.provideCoroutineScope(this)
        val cancelField = cancellationForm.textInput {}
        val cancelFieldError = cancellationForm.div {}
        val cancelFormError = cancellationForm.div {}
        val submissionStarted = CompletableDeferred<Unit>()
        cancellationForm.field("value", cancelField, cancelFieldError)
        cancellationForm.onSubmit<Unit>(
            error = cancelFormError,
            submit = {
                submissionStarted.complete(Unit)
                try {
                    awaitCancellation()
                } catch (cancellation: CancellationException) {
                    cancellationObserved.complete(Unit)
                    throw cancellation
                }
            },
            onSuccess = {}
        )
        awaitBrowserEventLoop()
        cancellationForm.element.dispatchEvent(submitEvent())
        runCurrent()
        assertTrue(submissionStarted.isCompleted)

        cancellationForm.dispose()
        runCurrent()
        assertTrue(cancellationObserved.isCompleted)
        assertEquals("", cancelFormError.element.textContent)
        form.dispose()
        runCurrent()
    }

    @Test
    fun submitHandlerSurvivesReRegistrationAcrossRenderPasses() = runTest {
        val root = Div()
        root.provideCoroutineScope(this)
        var submissions = 0
        lateinit var form: Form

        fun render() = root.renderBindingPass {
            form = root.form {
                val input = textInput {}
                val fieldError = div {}
                val formError = div {}
                field("name", input, fieldError)
                onSubmit(
                    error = formError,
                    submit = { submissions++; Result.success(Unit) },
                    onSuccess = {}
                )
            }
        }

        render()
        awaitBrowserEventLoop()
        assertFalse(form.element.dispatchEvent(submitEvent()))
        runCurrent()
        assertEquals(1, submissions)

        render()
        awaitBrowserEventLoop()
        assertFalse(form.element.dispatchEvent(submitEvent()))
        runCurrent()
        assertEquals(2, submissions)

        root.dispose()
        runCurrent()
    }
}

private fun submitEvent(): Event = js("new Event('submit', { cancelable: true })")

private suspend fun awaitBrowserEventLoop() {
    withContext(Dispatchers.Main) { delay(1) }
}