package svd.ui.html.commands

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import svd.ui.html.CompletionSpan

/** Runtime registry for completion triggers and host-defined commands. */
class CommandRegistry<C> {
    private val triggers = linkedMapOf<String, TriggerRegistration>()
    private val commands = linkedMapOf<Pair<String, String>, Command<C>>()

    /** Registers or replaces a trigger's completion source while preserving its declaration order. */
    fun registerTrigger(trigger: CommandTrigger, provider: CompletionProvider? = null): CommandRegistry<C> {
        triggers[trigger.id] = TriggerRegistration(trigger, provider)
        return this
    }

    /** Removes a trigger and its candidate source. Commands referring to it remain registered. */
    fun unregisterTrigger(id: String): Boolean = triggers.remove(id) != null

    /** Registers a command name and aliases under its configured trigger. */
    fun registerCommand(command: Command<C>): CommandRegistry<C> {
        val names = listOf(command.name) + command.aliases
        require(command.triggerId != "slash" || names.none { it.equals("help", ignoreCase = true) }) {
            "The /help command is built in and cannot be registered"
        }
        require(names.map(String::lowercase).distinct().size == names.size) {
            "Command names and aliases must be unique, ignoring case"
        }
        names.forEach { name ->
            val key = command.triggerId to name.lowercase()
            require(key !in commands) { "A command or alias is already registered: $name" }
        }
        names.forEach { name -> commands[command.triggerId to name.lowercase()] = command }
        return this
    }

    /** Removes a command and all of its aliases. */
    fun unregisterCommand(name: String, triggerId: String = "slash"): Boolean {
        val command = commands[triggerId to name.lowercase()] ?: return false
        commands.entries.removeAll { it.value === command }
        return true
    }

    /** Finds the completion session at a collapsed caret; selections never activate a trigger. */
    fun activeCompletion(text: String, selectionStart: Int, selectionEnd: Int): CommandCompletionSession? {
        if (selectionStart != selectionEnd || selectionStart !in 0..text.length) return null
        val registration = triggers.values
            .flatMap { triggerMatches(text, selectionStart, it.trigger).map { match -> it to match } }
            .maxWithOrNull(compareBy<Pair<TriggerRegistration, TriggerMatch>> { it.first.trigger.prefix.length }
                .thenBy { it.second.start })
            ?: return null

        val (trigger, match) = registration
        val baseSession = CommandCompletionSession(
            trigger = trigger.trigger,
            triggerStart = match.start,
            span = CompletionSpan(match.start, selectionStart, text.substring(match.prefixEnd, selectionStart)),
        )
        if (trigger.trigger.closingDelimiter != null) return baseSession

        val triggerText = text.substring(match.prefixEnd, selectionStart)
        val commandEnd = triggerText.indexOfFirst(Char::isWhitespace)
        if (commandEnd <= 0) return baseSession

        val commandName = triggerText.substring(0, commandEnd)
        val command = commands[trigger.trigger.id to commandName.lowercase()] ?: return baseSession
        val lastWhitespace = triggerText.indexOfLast(Char::isWhitespace)
        val argumentStart = match.prefixEnd + lastWhitespace + 1
        val argumentText = triggerText.substring(commandEnd).trimStart()
        val parsedArguments = tokenizeArguments(argumentText) ?: emptyList()
        val hasTrailingWhitespace = triggerText.lastOrNull()?.isWhitespace() == true
        val argumentIndex = (parsedArguments.size - if (hasTrailingWhitespace) 0 else 1).coerceAtLeast(0)

        return baseSession.copy(
            span = CompletionSpan(argumentStart, selectionStart, text.substring(argumentStart, selectionStart)),
            commandName = command.name,
            argumentIndex = argumentIndex,
            argumentPlaceholder = command.argumentPlaceholder,
            isArgument = true,
        )
    }

    /** Emits candidates for a session, using registered commands as the default source for slash triggers. */
    fun completionCandidates(session: CommandCompletionSession): Flow<List<CommandCompletion>> {
        val registration = triggers[session.trigger.id]
            ?.takeIf { it.trigger == session.trigger }
            ?: return flowOf(emptyList())

        if (session.isArgument) {
            val command = session.commandName?.let { commands[session.trigger.id to it.lowercase()] }
            return command?.argumentProvider?.candidates(CompletionRequest(session)) ?: flowOf(emptyList())
        }

        val candidates = registration.provider?.candidates(CompletionRequest(session))
            ?: flowOf(commandsForTrigger(session.trigger.id))
        return if (isBuiltInHelpTrigger(session.trigger)) {
            candidates.map { results ->
                if (results.any(::isHelpCompletion)) results
                else listOf(helpCompletion()) + results
            }
        } else {
            candidates
        }
    }

    /** Intercepts only a complete, registered command token; all other text passes through unchanged. */
    fun interceptSubmit(text: String): SubmitInterception<C> {
        val session = activeCompletion(text, text.length, text.length)
            ?: return SubmitInterception.PassThrough(text)
        if (text.substring(0, session.triggerStart).isNotBlank()) return SubmitInterception.PassThrough(text)
        val commandTailStart = session.triggerStart + session.trigger.prefix.length
        val commandTokens = tokenizeArguments(text.substring(commandTailStart))
            ?: return SubmitInterception.PassThrough(text)
        val name = commandTokens.firstOrNull() ?: return SubmitInterception.PassThrough(text)
        if (isBuiltInHelpTrigger(session.trigger) && name.equals("help", ignoreCase = true)) {
            return SubmitInterception.HelpRequested(text)
        }
        val command = commands[session.trigger.id to name.lowercase()]
            ?: return SubmitInterception.PassThrough(text)
        return SubmitInterception.Handled(command, commandTokens.drop(1), text)
    }

    /** Builds help from the commands and keyboard interactions currently registered by the host. */
    fun help(keymaps: KeymapRegistry): CommandHelp {
        val commands = buildList {
            if (triggers.values.any { isBuiltInHelpTrigger(it.trigger) }) {
                add(
                    CommandHelpEntry(
                        triggerId = "slash",
                        triggerPrefix = "/",
                        name = "help",
                        aliases = emptyList(),
                        argumentPlaceholder = null,
                        summary = "Show registered commands and keyboard interactions",
                    ),
                )
            }
            this@CommandRegistry.commands.values
                .distinctBy { it.triggerId to it.name.lowercase() }
                .forEach { command ->
                    val trigger = triggers[command.triggerId]?.trigger
                    add(
                        CommandHelpEntry(
                            triggerId = command.triggerId,
                            triggerPrefix = trigger?.prefix,
                            name = command.name,
                            aliases = command.aliases.sortedBy(String::lowercase),
                            argumentPlaceholder = command.argumentPlaceholder,
                            summary = command.summary,
                        ),
                    )
                }
        }
        return CommandHelp(
            commands = commands,
            interactions = keymaps.registeredBindings.map { binding ->
                InteractionHelpEntry(binding.id, binding.sequence, binding.summary)
            },
        )
    }

    /** Applies a candidate while preserving an existing closing delimiter and returning the new caret. */
    fun applyCompletion(
        text: String,
        session: CommandCompletionSession,
        completion: CommandCompletion,
    ): CompletionEdit {
        val span = session.span
        require(span.start in 0..text.length && span.endExclusive in span.start..text.length) {
            "The completion span must be a valid range in the current input value"
        }

        val delimiter = session.trigger.closingDelimiter.orEmpty()
        val delimiterAlreadyPresent = delimiter.isNotEmpty() && text.startsWith(delimiter, span.endExclusive)
        val prefix = if (session.isArgument) "" else session.trigger.prefix
        val insertedDelimiter = if (delimiter.isNotEmpty() && !delimiterAlreadyPresent) delimiter else ""
        val insertion = prefix + completion.insertionText + insertedDelimiter
        val updated = text.replaceRange(span.start, span.endExclusive, insertion)
        val caret = span.start + prefix.length + completion.insertionText.length + insertedDelimiter.length
        return CompletionEdit(updated, caret)
    }

    /** Executes a handled result with host context; pass-through results are intentionally inert. */
    suspend fun execute(interception: SubmitInterception<C>, context: C) {
        if (interception is SubmitInterception.Handled) {
            interception.command.execute(interception.arguments, context)
        }
    }

    private fun commandsForTrigger(triggerId: String): List<CommandCompletion> = commands.values
        .distinct()
        .filter { it.triggerId == triggerId }
        .map { command ->
            CommandCompletion(
                key = command.name.lowercase(),
                label = command.name,
                insertionText = command.name,
                keywords = command.aliases.toList() + command.summary,
                payload = command,
            )
        }

    private fun isBuiltInHelpTrigger(trigger: CommandTrigger): Boolean =
        trigger.id == "slash" && trigger.prefix == "/"

    private fun isHelpCompletion(completion: CommandCompletion): Boolean =
        completion.key.equals("help", ignoreCase = true) ||
            completion.label.equals("help", ignoreCase = true) ||
            completion.insertionText.equals("help", ignoreCase = true)

    private fun helpCompletion() = CommandCompletion(
        key = "help",
        label = "help",
    )

    private fun triggerMatches(text: String, caret: Int, trigger: CommandTrigger): List<TriggerMatch> {
        val matches = mutableListOf<TriggerMatch>()
        var index = text.lastIndexOf(trigger.prefix, caret - trigger.prefix.length)
        while (index >= 0) {
            val prefixEnd = index + trigger.prefix.length
            val anchored = when (trigger.anchor) {
                TriggerAnchor.START_OF_INPUT -> index == 0
                TriggerAnchor.START_OF_LINE -> index == 0 || text[index - 1] == '\n'
                TriggerAnchor.AFTER_WHITESPACE -> index == 0 || text[index - 1].isWhitespace()
                TriggerAnchor.ANYWHERE -> true
            }
            val isClosed = trigger.closingDelimiter?.let { delimiter ->
                text.indexOf(delimiter, prefixEnd).let { it in prefixEnd until caret }
            } ?: false
            if (anchored && !isClosed) matches += TriggerMatch(index, prefixEnd)
            // Stop at index 0: JS String.lastIndexOf clamps a negative fromIndex to 0 and can
            // return 0 again, which would loop forever on a prefix match at the start of input.
            index = if (index == 0) -1 else text.lastIndexOf(trigger.prefix, index - 1)
        }
        return matches
    }

    private data class TriggerRegistration(val trigger: CommandTrigger, val provider: CompletionProvider?)
    private data class TriggerMatch(val start: Int, val prefixEnd: Int)
}

private fun tokenizeArguments(text: String): List<String>? {
    val tokens = mutableListOf<String>()
    val current = StringBuilder()
    var quote: Char? = null
    var escaping = false
    var tokenStarted = false

    text.forEach { character ->
        when {
            escaping -> {
                current.append(character)
                escaping = false
                tokenStarted = true
            }
            character == '\\' && quote != '\'' -> {
                escaping = true
                tokenStarted = true
            }
            quote != null && character == quote -> quote = null
            quote != null -> current.append(character)
            character == '\'' || character == '"' -> {
                quote = character
                tokenStarted = true
            }
            character.isWhitespace() -> {
                if (tokenStarted) {
                    tokens += current.toString()
                    current.clear()
                    tokenStarted = false
                }
            }
            else -> {
                current.append(character)
                tokenStarted = true
            }
        }
    }

    if (escaping || quote != null) return null
    if (tokenStarted) tokens += current.toString()
    return tokens
}