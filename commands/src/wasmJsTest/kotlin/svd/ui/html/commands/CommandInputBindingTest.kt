package svd.ui.html.commands

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import svd.ui.html.Tag
import svd.ui.html.containers.CustomContainer
import svd.ui.html.containers.Div
import svd.ui.html.containers.textArea
import svd.ui.html.containers.textInput
import web.dom.document
import web.events.Event
import web.html.HTMLDivElement
import kotlin.js.js

private fun enterKeyEvent(): Event = js("new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true })")

private class CommandTestHost : CustomContainer<HTMLDivElement>(Tag.Div) {
    fun provideScope(scope: CoroutineScope) = provideComponentCoroutineScope(scope)
}

class CommandInputBindingTest : FunSpec({
    test("inserts a trigger completion, restores the caret, and notifies value bindings") {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val host = CommandTestHost()
        host.provideScope(scope)
        val root = Div()
        host.addChild("test-root", root)
        val note = MutableStateFlow("[Lar")
        val input = root.textArea("entity-input")
        var completedEvent: CommandEvent.Completed? = null
        input.bindInputValue(note, onValueChange = { note.value = it })

        val registry = CommandRegistry<Unit>().registerTrigger(
            CommandTrigger("entity", "[", closingDelimiter = "]"),
            CompletionProvider.synchronous {
                listOf(
                    CommandCompletion("ada-id", "Ada", payload = "ada-id"),
                    CommandCompletion("lara-id", "Lara", payload = "lara-id"),
                )
            },
        )
        val binding = root.commandInput(
            id = "entity-completion",
            input = input,
            registry = registry,
            context = {},
            platform = KeymapPlatform.LINUX,
            onEvent = { event ->
                if (event is CommandEvent.Completed) completedEvent = event
            },
        )
        document.body.appendChild(host.element)

        try {
            input.value = "[Lar"
            input.element.setSelectionRange(4, 4)
            input.element.focus()
            binding.refreshCompletion()

            input.element.getAttribute("role") shouldBe "combobox"
            root.element.querySelectorAll("[role='option']").length shouldBe 1
            root.element.querySelector("[role='option']")?.textContent shouldBe "Lara"

            val session = registry.activeCompletion(input.value, 4, 4)!!
            input.value = "[Bob"
            binding.complete(CommandCompletion("lara-id", "Lara", payload = "lara-id"), session.span)
            input.value shouldBe "[Bob"

            input.value = "[Lar"
            binding.complete(CommandCompletion("lara-id", "Lara", payload = "lara-id"), session.span)

            input.value shouldBe "[Lara]"
            input.element.selectionStart shouldBe 6
            input.element.selectionEnd shouldBe 6
            note.value shouldBe "[Lara]"
            document.activeElement shouldBe input.element
            completedEvent?.triggerId shouldBe "entity"
            completedEvent?.text shouldBe "[Lara]"
        } finally {
            host.removeChild("test-root")
            document.body.removeChild(host.element)
            scope.cancel()
        }
    }

    test("executes registered commands and passes ordinary text through unchanged") {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val host = CommandTestHost()
        host.provideScope(scope)
        val root = Div()
        host.addChild("test-root", root)
        val input = root.textInput("command-input")
        val events = mutableListOf<CommandEvent>()
        val executions = mutableListOf<Pair<List<String>, String>>()
        val registry = CommandRegistry<String>()
            .registerTrigger(CommandTrigger("slash", "/", TriggerAnchor.START_OF_INPUT))
            .registerCommand(
                Command(
                    name = "ooc",
                    aliases = setOf("aside"),
                    argumentPlaceholder = "<text>",
                    execute = { arguments, context -> executions += arguments to context },
                ),
            )
        val binding = root.commandInput(
            id = "command-completion",
            input = input,
            registry = registry,
            context = { "host" },
            platform = KeymapPlatform.WINDOWS,
            onEvent = events::add,
        )
        document.body.appendChild(host.element)

        try {
            input.value = "/ooc hello"
            input.element.setSelectionRange(input.value.length, input.value.length)
            binding.refreshCompletion()
            val completionSession = events.single() as CommandEvent.CompletionSessionChanged
            completionSession.session?.argumentPlaceholder shouldBe "<text>"
            events.clear()

            val handled = binding.submit("/aside hello \"dear friend\"")
            (handled as SubmitInterception.Handled).arguments shouldContainExactly listOf("hello", "dear friend")
            executions.single() shouldBe (listOf("hello", "dear friend") to "host")
            val submitted = events.single() as CommandEvent.Submitted
            submitted.command.name shouldBe "ooc"
            submitted.arguments shouldContainExactly listOf("hello", "dear friend")

            val passThrough = binding.submit("ordinary prose")
            passThrough shouldBe SubmitInterception.PassThrough("ordinary prose")
            events.last() shouldBe CommandEvent.PassThrough("ordinary prose")
        } finally {
            host.removeChild("test-root")
            document.body.removeChild(host.element)
            scope.cancel()
        }
    }

    test("dispatches dynamic help for registered commands and keyboard interactions") {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val host = CommandTestHost()
        host.provideScope(scope)
        val root = Div()
        host.addChild("test-root", root)
        val input = root.textInput("help-input")
        val events = mutableListOf<CommandEvent>()
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("slash", "/"))
            .registerCommand(
                Command(
                    name = "retry",
                    aliases = setOf("again"),
                    summary = "Retry the last response",
                    execute = { _, _ -> },
                ),
            )
        val keymaps = KeymapRegistry().register(
            KeymapBinding("send", listOf(KeyStroke("Enter")), summary = "Send the current message"),
        )
        val binding = root.commandInput(
            id = "help-command",
            input = input,
            registry = registry,
            context = {},
            platform = KeymapPlatform.WINDOWS,
            keymaps = keymaps,
            onEvent = events::add,
        )
        document.body.appendChild(host.element)

        try {
            input.value = "/"
            input.element.setSelectionRange(1, 1)
            binding.refreshCompletion()
            val options = root.element.querySelectorAll("[role='option']")
            options.length shouldBe 2
            options.item(0)?.textContent shouldBe "help"
            options.item(1)?.textContent shouldBe "retry"

            binding.submit("/help") shouldBe SubmitInterception.HelpRequested("/help")
            val help = events.filterIsInstance<CommandEvent.HelpRequested>().single()
                .help.toText(KeymapPlatform.WINDOWS)
            help shouldContain "/retry (aliases: /again) — Retry the last response"
            help shouldContain "Enter — Send the current message"
        } finally {
            host.removeChild("test-root")
            document.body.removeChild(host.element)
            scope.cancel()
        }
    }

    test("respects a host-owned submit handler and ignores keydowns already consumed by the popup") {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val host = CommandTestHost()
        host.provideScope(scope)
        val root = Div()
        host.addChild("test-root", root)
        val input = root.textArea("host-owned-input")
        val keyCommands = mutableListOf<String>()
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("slash", "/", TriggerAnchor.START_OF_INPUT))
            .registerCommand(Command(name = "retry", execute = { _, _ -> }))
        val binding = root.commandInput(
            id = "host-owned-commands",
            input = input,
            registry = registry,
            context = {},
            platform = KeymapPlatform.WINDOWS,
            keymaps = KeymapRegistry().register(KeymapBinding("submit", listOf(KeyStroke("Enter")))),
            interceptFormSubmit = false,
            onEvent = { event -> if (event is CommandEvent.KeyCommand) keyCommands += event.id },
        )
        document.body.appendChild(host.element)

        try {
            val consumedEnter = enterKeyEvent()
            consumedEnter.preventDefault()
            input.element.dispatchEvent(consumedEnter)
            keyCommands shouldBe emptyList()

            input.element.dispatchEvent(enterKeyEvent())
            keyCommands shouldBe listOf("submit")

            input.value = "/retry"
            val interception = binding.interceptCurrentValue()
            (interception is SubmitInterception.Handled) shouldBe true
        } finally {
            host.removeChild("test-root")
            document.body.removeChild(host.element)
            scope.cancel()
        }
    }
})