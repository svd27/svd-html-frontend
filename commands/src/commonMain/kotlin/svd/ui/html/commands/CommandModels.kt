package svd.ui.html.commands

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow as flowBuilder
import kotlinx.coroutines.flow.flowOf
import svd.ui.html.CompletionSpan

/** Where a trigger prefix is allowed to begin in the input. */
enum class TriggerAnchor {
    START_OF_INPUT,
    START_OF_LINE,
    AFTER_WHITESPACE,
    ANYWHERE,
}

/** A configurable text prefix that opens a completion session. */
data class CommandTrigger(
    val id: String,
    val prefix: String,
    val anchor: TriggerAnchor = TriggerAnchor.ANYWHERE,
    val closingDelimiter: String? = null,
) {
    init {
        require(id.isNotBlank()) { "A trigger ID cannot be blank" }
        require(prefix.isNotEmpty()) { "A trigger prefix cannot be empty" }
        require(closingDelimiter == null || closingDelimiter.isNotEmpty()) {
            "A closing delimiter cannot be empty"
        }
    }
}

/** A candidate shown by the shared completion popup. [payload] remains opaque to this module. */
data class CommandCompletion(
    val key: String,
    val label: String,
    val insertionText: String = label,
    val group: String? = null,
    val description: String? = null,
    val keywords: List<String> = emptyList(),
    val payload: Any? = null,
) {
    init {
        require(key.isNotBlank()) { "A completion key cannot be blank" }
    }
}

/** The current trigger and replacement range at the input caret. */
data class CommandCompletionSession(
    val trigger: CommandTrigger,
    val triggerStart: Int,
    val span: CompletionSpan,
    val commandName: String? = null,
    val argumentIndex: Int? = null,
    val argumentPlaceholder: String? = null,
    val isArgument: Boolean = false,
)

/** Request passed to a trigger's candidate provider for each active caret session. */
data class CompletionRequest(val session: CommandCompletionSession)

/** A sync, suspending, or Flow-backed source of completion candidates. */
fun interface CompletionProvider {
    fun candidates(request: CompletionRequest): Flow<List<CommandCompletion>>

    companion object {
        /** Wraps a synchronous source in a one-value flow. */
        fun synchronous(provider: (CompletionRequest) -> Iterable<CommandCompletion>): CompletionProvider =
            CompletionProvider { request -> flowOf(provider(request).toList()) }

        /** Wraps a suspending query in a flow that is evaluated whenever the session is refreshed. */
        fun suspending(provider: suspend (CompletionRequest) -> List<CommandCompletion>): CompletionProvider =
            CompletionProvider { request -> flowBuilder { emit(provider(request)) } }

        /** Adapts a Flow source, such as a query-specific database or network result. */
        fun flow(provider: (CompletionRequest) -> Flow<List<CommandCompletion>>): CompletionProvider =
            CompletionProvider(provider)
    }
}

/** The result of applying one selected completion to the current input text. */
data class CompletionEdit(
    val text: String,
    val caret: Int,
)

/** Typed events emitted by the browser command binding. */
sealed interface CommandEvent {
    data class Completed(val triggerId: String, val completion: CommandCompletion, val text: String) : CommandEvent
    data class CompletionSessionChanged(val session: CommandCompletionSession?) : CommandEvent
    data class Submitted(val command: Command<*>, val arguments: List<String>) : CommandEvent
    data class KeyCommand(val id: String) : CommandEvent
    data class PassThrough(val text: String) : CommandEvent
}

/** A registered command and its optional argument completion source. */
data class Command<C>(
    val name: String,
    val aliases: Set<String> = emptySet(),
    val summary: String = "",
    val argumentPlaceholder: String? = null,
    val triggerId: String = "slash",
    val argumentProvider: CompletionProvider? = null,
    val execute: suspend (arguments: List<String>, context: C) -> Unit,
) {
    init {
        require(name.isNotBlank()) { "A command name cannot be blank" }
        require(triggerId.isNotBlank()) { "A command trigger ID cannot be blank" }
        require(aliases.none(String::isBlank)) { "Command aliases cannot be blank" }
    }
}

/** Submission result that preserves the user's original text unless a registered command matched. */
sealed interface SubmitInterception<out C> {
    data class Handled<C>(
        val command: Command<C>,
        val arguments: List<String>,
        val originalText: String,
    ) : SubmitInterception<C>

    data class PassThrough(val text: String) : SubmitInterception<Nothing>
}