@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlinx.coroutines.CancellationException
import web.events.Event
import web.events.EventType
import web.html.HTMLElement
import web.html.HTMLFormElement
import kotlin.js.toJsString
import kotlin.js.unsafeCast

private val submitEventType: EventType<Event> = "submit".toJsString().unsafeCast<EventType<Event>>()
private val inputEventType: EventType<Event> = "input".toJsString().unsafeCast<EventType<Event>>()
private val blurEventType: EventType<Event> = "blur".toJsString().unsafeCast<EventType<Event>>()

private interface RegisteredField {
    val key: String
    val value: String
    fun validate(values: Map<String, String>): String?
    fun showError(message: String?)
    fun focus()
    fun dispose()
}

private class FormField<T : HTMLElement, C>(
    override val key: String,
    private val control: C,
    private val errorContainer: Container<*>,
    private val validator: (String, Map<String, String>) -> String?
) : RegisteredField where C : Container<T>, C : ValueContainer<T> {
    override val value: String
        get() = control.value

    private val initialErrorText = errorContainer.element.textContent
    private val initialInvalidAttribute = control.element.getAttribute("aria-invalid")
    private val initialDescription = control.element.getAttribute("aria-describedby")
    private val originalErrorId = errorContainer.element.getAttribute("id")
    private val errorId = originalErrorId?.takeIf { it.isNotBlank() } ?: "svd-form-error-${nextFormErrorId++}"
    private val addedDescription = initialDescription.orEmpty().split(Regex("\\s+")).none { it == errorId }

    init {
        if (originalErrorId.isNullOrBlank()) errorContainer.element.setAttribute("id", errorId)
        if (addedDescription) {
            val descriptionIds = initialDescription.orEmpty().split(Regex("\\s+")).filter { it.isNotBlank() }
            control.element.setAttribute("aria-describedby", (descriptionIds + errorId).joinToString(" "))
        }
    }

    override fun validate(values: Map<String, String>): String? {
        val nativeError = control.constraintValidationError()
        if (nativeError != null) return nativeError.ifBlank { "Invalid value." }
        return validator(value, values)?.takeIf { it.isNotBlank() }
    }

    override fun showError(message: String?) {
        errorContainer.element.textContent = message.orEmpty()
        if (message == null) {
            if (initialInvalidAttribute == null) control.element.removeAttribute("aria-invalid")
            else control.element.setAttribute("aria-invalid", initialInvalidAttribute)
        } else {
            control.element.setAttribute("aria-invalid", "true")
        }
    }

    override fun focus() {
        control.element.focus()
    }

    override fun dispose() {
        errorContainer.element.textContent = initialErrorText
        if (initialInvalidAttribute == null) control.element.removeAttribute("aria-invalid")
        else control.element.setAttribute("aria-invalid", initialInvalidAttribute)
        if (addedDescription) {
            val remainingIds = control.element.getAttribute("aria-describedby")
                .orEmpty()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() && it != errorId }
            if (remainingIds.isEmpty()) control.element.removeAttribute("aria-describedby")
            else control.element.setAttribute("aria-describedby", remainingIds.joinToString(" "))
        }
        if (originalErrorId.isNullOrBlank() && errorContainer.element.getAttribute("id") == errorId) {
            errorContainer.element.removeAttribute("id")
        }
    }
}

private var nextFormErrorId = 0

class Form : Container<HTMLFormElement>(svd.ui.html.Tag.Form) {
    private val fields = linkedMapOf<String, RegisteredField>()
    private var submitHandlerInstalled = false
    private var isSubmitting = false
    private var submitAction: (suspend () -> Result<Any?>)? = null
    private var successAction: ((Any?) -> Unit)? = null
    private var formErrorContainer: Container<*>? = null
    private var submissionError: String? = null
    private var submissionErrorInitialText: String? = null

    init {
        element.setAttribute("novalidate", "")
    }

    fun <T : HTMLElement, C> field(
        key: String,
        control: C,
        error: Container<*>,
        validate: (value: String, values: Map<String, String>) -> String? = { _, _ -> null }
    ) where C : Container<T>, C : ValueContainer<T> {
        require(key.isNotBlank()) { "A form field key must not be blank" }
        require(key !in fields) { "A form field with key '$key' is already registered" }

        val field = FormField(key, control, error, validate)
        fields[key] = field
        val unregister = control.addLifecycleDisposer {
            fields.remove(key)
            field.dispose()
        }
        check(unregister != null) { "Cannot register a field on a disposed container" }

        control.addEventListener(inputEventType) {
            field.showError(null)
            clearSubmissionError()
        }
        control.addEventListener(blurEventType) {
            val values = currentValues()
            field.showError(field.validate(values))
        }
    }

    fun <T> onSubmit(
        error: Container<*>,
        submit: suspend () -> Result<T>,
        onSuccess: (T) -> Unit
    ) {
        clearSubmissionError()
        @Suppress("UNCHECKED_CAST")
        submitAction = submit as suspend () -> Result<Any?>
        @Suppress("UNCHECKED_CAST")
        successAction = onSuccess as (Any?) -> Unit
        formErrorContainer = error

        if (!submitHandlerInstalled) {
            submitHandlerInstalled = true
            addEventListener(submitEventType) {
                it.preventDefault()
                if (isSubmitting || !validateFields()) return@addEventListener
                clearSubmissionError()
                runSubmission()
            }
        }
    }

    private fun validateFields(): Boolean {
        val values = currentValues()
        var firstInvalidField: RegisteredField? = null
        fields.values.forEach { field ->
            val error = field.validate(values)
            field.showError(error)
            if (error != null && firstInvalidField == null) firstInvalidField = field
        }
        firstInvalidField?.focus()
        return firstInvalidField == null
    }

    private fun currentValues(): Map<String, String> = fields.values.associate { it.key to it.value }

    private fun runSubmission() {
        val submit = submitAction ?: return
        val success = successAction ?: return
        val errorContainer = formErrorContainer ?: return
        isSubmitting = true
        launchEventHandler {
            try {
                val result = try {
                    submit()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (failure: Throwable) {
                    showSubmissionError(errorContainer, failure)
                    return@launchEventHandler
                }

                result.fold(
                    onSuccess = success,
                    onFailure = { failure ->
                        if (failure is CancellationException) throw failure
                        showSubmissionError(errorContainer, failure)
                    }
                )
            } finally {
                isSubmitting = false
            }
        }
    }

    private fun showSubmissionError(errorContainer: Container<*>, failure: Throwable) {
        val message = failure.message?.takeIf { it.isNotBlank() } ?: "Submission failed."
        if (submissionError == null) submissionErrorInitialText = errorContainer.element.textContent
        submissionError = message
        errorContainer.element.textContent = message
    }

    private fun clearSubmissionError() {
        val message = submissionError ?: return
        val errorContainer = formErrorContainer ?: return
        if (errorContainer.element.textContent == message) {
            errorContainer.element.textContent = submissionErrorInitialText
        }
        submissionError = null
        submissionErrorInitialText = null
    }
}

fun <T : HTMLElement> Container<T>.form(init: Form.() -> Unit): Form = Form().let { child ->
    add(child, init)
    child
}