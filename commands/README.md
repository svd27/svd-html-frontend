# SVD HTML commands

`svd-html-commands` is an optional module for reusable text triggers, command parsing and dispatch, completion providers, and keyboard shortcuts. It depends on `svd-html-core`, reuses the core `CompletionSpan` and accessible completion popup, and does not depend on Ballast or any application-specific contracts.

The module targets JVM, JS, and Wasm. Its `commonMain` API is DOM-independent; JS and Wasm applications can additionally use the `webMain` `commandInput` binding for `Input` and `TextArea` controls.

## Triggers and suggestions

Register each trigger with a unique ID, prefix, anchor rule, and optional closing delimiter. A trigger without a provider uses the commands registered under that trigger as its suggestions.

```kotlin
val produceProvider = CompletionProvider.synchronous {
    listOf(
        CommandCompletion(
            key = "character-42",
            label = "Lara Vale",
            keywords = listOf("Lara", "character"),
            payload = "character-42",
        ),
    )
}

data class HostContext(val sendOutOfCharacterMessage: (String) -> Unit)

val commands = CommandRegistry<HostContext>()
    .registerTrigger(CommandTrigger("slash", "/", TriggerAnchor.START_OF_INPUT))
    .registerTrigger(
        CommandTrigger("entity", "[", TriggerAnchor.ANYWHERE, closingDelimiter = "]"),
        produceProvider,
    )
    .registerCommand(
        Command(
            name = "ooc",
            aliases = setOf("aside"),
            summary = "Send out-of-character text",
            argumentPlaceholder = "<text>",
            execute = { arguments, hostContext ->
                hostContext.sendOutOfCharacterMessage(arguments.joinToString(" "))
            },
        ),
    )
```

`TriggerAnchor` supports `START_OF_INPUT`, `START_OF_LINE`, `AFTER_WHITESPACE`, and `ANYWHERE`. Multiple triggers can coexist. The active completion session is derived from the current text and collapsed caret; selections do not activate a session. A candidate replacement preserves text outside the half-open completion span, adds a missing closing delimiter, and returns the caret position.

`CompletionProvider.synchronous` wraps an immediate list, `CompletionProvider.suspending` adapts a suspending query, and `CompletionProvider.flow` accepts a query-specific `Flow<List<CommandCompletion>>`. The browser binding uses the first list emitted for each input/caret refresh; providers can query current host state on each refresh. Argument providers are called after a registered command name when the caret is in an argument token, and receive the command name, argument index, placeholder, and query through `CompletionRequest.session`.

## Submission and keymaps

`CommandRegistry.interceptSubmit(text)` returns `SubmitInterception.Handled` only for a registered command name or alias and otherwise returns the exact original input as `PassThrough`. Arguments support whitespace separation, single- or double-quoted values, and backslash escaping. Commands at the start of the draft (or after only blank lines) can be intercepted; text before a command line remains pass-through to avoid dropping prose. `Command.execute` receives parsed arguments and host context.

When a trigger is registered as `CommandTrigger("slash", "/", ...)`, `/help` is available automatically and appears in slash suggestions. Submitting it emits `CommandEvent.HelpRequested` with help generated from the currently registered commands and keymaps; call `event.help.toText(platform)` to get display-ready text. Command summaries, aliases, and argument placeholders are included. Add a `summary` to `KeymapBinding` to explain an interaction; otherwise its binding ID is used as the description. Completion navigation tips are included as well.

`KeymapRegistry` supports runtime registration/removal of single-stroke chords and sequences. `KeyModifier.PRIMARY` means `Meta` on macOS and `Control` on Windows/Linux. Dispatch returns a binding ID for the host to route as a command or UI action; incomplete sequences return `Pending` and can be reset with `clearPending()`.

## Browser binding

Attach `commandInput` to the form or container that owns the input. The binding composes with the managed core popup, retains focus and caret on selection, dispatches an `input` event so existing two-way value bindings observe inserted text, and emits typed `CommandEvent`s through `onEvent`.

```kotlin
val registry = CommandRegistry<String>()
    .registerTrigger(CommandTrigger("slash", "/", TriggerAnchor.START_OF_INPUT))
    .registerTrigger(
        CommandTrigger("entity", "[", closingDelimiter = "]"),
        CompletionProvider.synchronous { entitySuggestions() },
    )
    .registerCommand(
        Command(
            name = "retry",
            execute = { _, sessionId -> retryTurn(sessionId) },
        ),
    )

form("composer") {
    val draft = textArea("draft")
    commandInput(
        id = "composer-commands",
        input = draft,
        registry = registry,
        context = { currentHostContext },
        platform = KeymapPlatform.WINDOWS,
        keymaps = KeymapRegistry().register(
            KeymapBinding(
                "submit",
                listOf(KeyStroke("Enter", setOf(KeyModifier.PRIMARY))),
                summary = "Send the current message",
            ),
        ),
        onEvent = { event ->
            when (event) {
                is CommandEvent.Completed -> updateDraft(event.text, event.completion.payload)
                is CommandEvent.CompletionSessionChanged -> showArgumentHint(
                    event.session?.argumentPlaceholder,
                )
                is CommandEvent.Submitted -> logCommand(event.command.name, event.arguments)
                is CommandEvent.HelpRequested -> showHelp(event.help.toText(KeymapPlatform.WINDOWS))
                is CommandEvent.KeyCommand -> handleAction(event.id)
                is CommandEvent.PassThrough -> sendOrdinaryText(event.text)
            }
        },
    )
}
```

The binding intercepts recognized commands on form submission and executes their handler with the current `context`; ordinary text and unknown commands are emitted as `PassThrough` without being rewritten. Call `CommandInputBinding.submit(text)` when submission is initiated outside the parent form. When the host already owns the form's `submit` event (for example a shared chat composer), pass `interceptFormSubmit = false` and route submissions through `interceptCurrentValue()` and `dispatchSubmit(interception)` so command interception never races or double-handles the host's submit listener. `maxResults` (default 10) caps the popup, `CommandCompletion.description` renders optional muted trailing detail (such as an entity owner or current holder), and keymap dispatch skips keydown events already consumed by the completion popup. Hosts with their own Enter-to-submit handling can check `CommandInputBinding.isCompletionOpen` (or match single shortcuts with `KeyStroke.matches(input, platform)`, which shares the registry's `PRIMARY` normalization) so Enter accepts a completion instead of sending the form. The command module is available as `:svd-html-commands` in the standalone library build.