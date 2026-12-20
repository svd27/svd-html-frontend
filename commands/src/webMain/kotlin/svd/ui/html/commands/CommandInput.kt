@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.commands

import kotlinx.coroutines.flow.firstOrNull
import svd.ui.html.CompletionSpan
import svd.ui.html.containers.CompletionPopup
import svd.ui.html.containers.Container
import svd.ui.html.containers.Input
import svd.ui.html.containers.InputType
import svd.ui.html.containers.TextArea
import svd.ui.html.containers.completionPopup
import svd.ui.html.containers.onEvent
import web.events.Event
import web.events.EventType
import web.html.HTMLElement
import web.input.InputEvent
import web.keyboard.KeyboardEvent
import kotlin.js.toJsString
import kotlin.js.unsafeCast

private val syntheticInputEventType = "input".toJsString().unsafeCast<EventType<InputEvent>>()

/** Connects one text control to a [CommandRegistry] and the core managed completion popup. */
class CommandInputBinding<C> internal constructor(
    private val control: CommandTextControl,
    private val registry: CommandRegistry<C>,
    private val context: () -> C,
    private val platform: KeymapPlatform,
    private val keymaps: KeymapRegistry,
    private val onCommandEvent: (CommandEvent) -> Unit,
) {
    private var popup: CompletionPopup<CommandCompletion>? = null
    private var currentSession: CommandCompletionSession? = null
    private var candidates: List<CommandCompletion> = emptyList()
    private var requestVersion = 0

    internal fun attachPopup(popup: CompletionPopup<CommandCompletion>) {
        this.popup = popup
    }

    internal fun activeSpan(text: String, selectionStart: Int, selectionEnd: Int): CompletionSpan? {
        updateSession(registry.activeCompletion(text, selectionStart, selectionEnd))
        return currentSession?.span
    }

    internal fun candidates(): List<CommandCompletion> = candidates

    /** Refreshes suggestions for the current text and caret, ignoring stale async query results. */
    internal suspend fun refreshCompletion() {
        val session = activeSession()
        updateSession(session)
        val request = ++requestVersion
        if (session == null) {
            candidates = emptyList()
            popup?.refresh()
            return
        }

        val results = registry.completionCandidates(session).firstOrNull().orEmpty()
        if (request != requestVersion || activeSession() != session) return
        candidates = results
        popup?.refresh()
    }

    internal fun handleKeyDown(event: Event) {
        val keyboardEvent = event.unsafeCast<KeyboardEvent>()
        if (keyboardEvent.isComposing) return

        when (val dispatch = keymaps.dispatch(
            KeyInput(
                key = keyboardEvent.key,
                ctrl = keyboardEvent.ctrlKey,
                meta = keyboardEvent.metaKey,
                alt = keyboardEvent.altKey,
                shift = keyboardEvent.shiftKey,
            ),
            platform,
        )) {
            KeymapDispatch.Pending -> event.preventDefault()
            is KeymapDispatch.Execute -> {
                event.preventDefault()
                onCommandEvent(CommandEvent.KeyCommand(dispatch.id))
            }
            null -> Unit
        }
    }

    internal fun complete(completion: CommandCompletion, span: CompletionSpan) {
        val session = activeSession()?.takeIf { it.span == span } ?: return
        updateSession(session)
        val edit = registry.applyCompletion(control.value(), session, completion)
        control.setValue(edit.text)
        control.setSelectionRange(edit.caret, edit.caret)
        control.dispatchInput()
        updateSession(null)
        candidates = emptyList()
        onCommandEvent(CommandEvent.Completed(session.trigger.id, completion, edit.text))
        popup?.refresh()
    }

    /** Parses and executes a recognized command; ordinary prose and unknown commands emit pass-through events. */
    suspend fun submit(text: String = control.value()): SubmitInterception<C> {
        val interception = registry.interceptSubmit(text)
        dispatchSubmit(interception)
        return interception
    }

    internal fun interceptCurrentValue(): SubmitInterception<C> = registry.interceptSubmit(control.value())

    internal suspend fun dispatchSubmit(interception: SubmitInterception<C>) {
        when (interception) {
            is SubmitInterception.Handled -> {
                onCommandEvent(CommandEvent.Submitted(interception.command, interception.arguments))
                registry.execute(interception, context())
            }
            is SubmitInterception.PassThrough -> onCommandEvent(CommandEvent.PassThrough(interception.text))
        }
    }

    private fun activeSession(): CommandCompletionSession? {
        val text = control.value()
        val start = control.selectionStart() ?: text.length
        val end = control.selectionEnd() ?: start
        return registry.activeCompletion(text, start, end)
    }

    private fun updateSession(session: CommandCompletionSession?) {
        if (currentSession != session) {
            currentSession = session
            onCommandEvent(CommandEvent.CompletionSessionChanged(session))
        }
    }
}

internal class CommandTextControl(
    private val getValue: () -> String,
    private val setValue: (String) -> Unit,
    private val getSelectionStart: () -> Int?,
    private val getSelectionEnd: () -> Int?,
    private val setSelection: (Int, Int) -> Unit,
    private val dispatchInputEvent: () -> Unit,
) {
    fun value(): String = getValue()

    fun setValue(value: String) = setValue.invoke(value)

    fun selectionStart(): Int? = getSelectionStart()

    fun selectionEnd(): Int? = getSelectionEnd()

    fun setSelectionRange(start: Int, end: Int) = setSelection(start, end)

    fun dispatchInput() = dispatchInputEvent()
}

private fun commandTextControl(input: Input): CommandTextControl {
    require(input.type in supportedCommandInputTypes) {
        "Command completion requires a text-capable input type"
    }
    return CommandTextControl(
        getValue = { input.value },
        setValue = { input.value = it },
        getSelectionStart = { input.element.selectionStart },
        getSelectionEnd = { input.element.selectionEnd },
        setSelection = input.element::setSelectionRange,
        dispatchInputEvent = { input.element.dispatchEvent(InputEvent(syntheticInputEventType)) },
    )
}

private val supportedCommandInputTypes = setOf(
    InputType.EMAIL,
    InputType.SEARCH,
    InputType.TEL,
    InputType.TEXT,
    InputType.URL,
)

private fun commandTextControl(textArea: TextArea) = CommandTextControl(
    getValue = { textArea.value },
    setValue = { textArea.value = it },
    getSelectionStart = { textArea.element.selectionStart },
    getSelectionEnd = { textArea.element.selectionEnd },
    setSelection = textArea.element::setSelectionRange,
    dispatchInputEvent = { textArea.element.dispatchEvent(InputEvent(syntheticInputEventType)) },
)

/** Attaches completion and command handling to an existing input without taking over its value binding. */
fun <E : HTMLElement, C> Container<E>.commandInput(
    id: String,
    input: Input,
    registry: CommandRegistry<C>,
    context: () -> C,
    platform: KeymapPlatform,
    keymaps: KeymapRegistry = KeymapRegistry(),
    onEvent: (CommandEvent) -> Unit,
): CommandInputBinding<C> {
    val binding = CommandInputBinding(commandTextControl(input), registry, context, platform, keymaps, onEvent)
    val popup = completionPopup(
        id = id,
        input = input,
        activeSpan = binding::activeSpan,
        items = { binding.candidates() },
        keyOf = CommandCompletion::key,
        labelOf = CommandCompletion::label,
        groupOf = CommandCompletion::group,
        keywordsOf = CommandCompletion::keywords,
        onSelect = binding::complete,
    )
    binding.attachPopup(popup)
    registerCommandInputEvents(input, binding)
    registerCommandSubmitHandler(binding)
    return binding
}

/** Attaches completion and command handling to an existing textarea without taking over its value binding. */
fun <E : HTMLElement, C> Container<E>.commandInput(
    id: String,
    input: TextArea,
    registry: CommandRegistry<C>,
    context: () -> C,
    platform: KeymapPlatform,
    keymaps: KeymapRegistry = KeymapRegistry(),
    onEvent: (CommandEvent) -> Unit,
): CommandInputBinding<C> {
    val binding = CommandInputBinding(commandTextControl(input), registry, context, platform, keymaps, onEvent)
    val popup = completionPopup(
        id = id,
        input = input,
        activeSpan = binding::activeSpan,
        items = { binding.candidates() },
        keyOf = CommandCompletion::key,
        labelOf = CommandCompletion::label,
        groupOf = CommandCompletion::group,
        keywordsOf = CommandCompletion::keywords,
        onSelect = binding::complete,
    )
    binding.attachPopup(popup)
    registerCommandInputEvents(input, binding)
    registerCommandSubmitHandler(binding)
    return binding
}

private fun registerCommandInputEvents(input: Input, binding: CommandInputBinding<*>) {
    input.onEvent {
        input { binding.refreshCompletion() }
        click { binding.refreshCompletion() }
        keyUp { binding.refreshCompletion() }
        keyDown { binding.handleKeyDown(it) }
    }
}

private fun registerCommandInputEvents(input: TextArea, binding: CommandInputBinding<*>) {
    input.onEvent {
        input { binding.refreshCompletion() }
        click { binding.refreshCompletion() }
        keyUp { binding.refreshCompletion() }
        keyDown { binding.handleKeyDown(it) }
    }
}

private fun <C> Container<*>.registerCommandSubmitHandler(binding: CommandInputBinding<C>) {
    onEvent {
        submit { event ->
            val interception = binding.interceptCurrentValue()
            if (interception is SubmitInterception.Handled) event.preventDefault()
            binding.dispatchSubmit(interception)
        }
    }
}