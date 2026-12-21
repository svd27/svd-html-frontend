package svd.ui.html.commands

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList

class CommandRegistryTest : FunSpec({
    test("supports simultaneous triggers with anchors and closing delimiters") {
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("slash", "/", TriggerAnchor.START_OF_LINE))
            .registerTrigger(CommandTrigger("mention", "@", TriggerAnchor.AFTER_WHITESPACE))
            .registerTrigger(CommandTrigger("entity", "[", TriggerAnchor.ANYWHERE, "]"))

        registry.activeCompletion("hello @lara", 11, 11)?.let {
            it.trigger.id shouldBe "mention"
            it.span.query shouldBe "lara"
        }
        registry.activeCompletion("first\n/retry", 12, 12)?.trigger?.id shouldBe "slash"
        registry.activeCompletion("hello/retry", 11, 11) shouldBe null
        registry.activeCompletion("pick [Lara] now", 11, 11) shouldBe null
        registry.activeCompletion("pick [Lar", 9, 9)?.span?.query shouldBe "Lar"
        registry.activeCompletion("pick [Lar", 9, 7) shouldBe null
    }

    test("terminates when the trigger prefix opens the input") {
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("entity", "[", TriggerAnchor.ANYWHERE, "]"))

        registry.activeCompletion("[", 1, 1)?.trigger?.id shouldBe "entity"
    }

    test("prefers the latest valid trigger and returns a half-open range") {
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("tag", "@", TriggerAnchor.ANYWHERE))

        val session = registry.activeCompletion("@old then @new", 14, 14)!!

        session.triggerStart shouldBe 10
        session.span shouldBe svd.ui.html.CompletionSpan(10, 14, "new")
    }

    test("replaces a selected completion and adds a missing closing delimiter") {
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("entity", "[", closingDelimiter = "]"))
        val text = "Meet [lar today"
        val session = registry.activeCompletion(text, 9, 9)!!
        val edit = registry.applyCompletion(text, session, CommandCompletion("lara", "Lara Vale"))

        edit.text shouldBe "Meet [Lara Vale] today"
        edit.caret shouldBe 16
    }

    test("preserves an existing closer and places the caret before it") {
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("entity", "[", closingDelimiter = "]"))
        val text = "[lar]"
        val edit = registry.applyCompletion(
            text,
            registry.activeCompletion(text, 4, 4)!!,
            CommandCompletion("lara", "Lara"),
        )

        edit.text shouldBe "[Lara]"
        edit.caret shouldBe 5
    }

    test("completes command arguments using the current argument token") {
        val suggestions = CompletionProvider.synchronous {
            listOf(CommandCompletion("north", "North", payload = "n"))
        }
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("slash", "/", TriggerAnchor.START_OF_INPUT))
            .registerCommand(
                Command(
                    name = "beat",
                    argumentPlaceholder = "<direction>",
                    argumentProvider = suggestions,
                    execute = { _, _ -> },
                ),
            )

        val session = registry.activeCompletion("/beat no", 8, 8)!!
        session.isArgument shouldBe true
        session.commandName shouldBe "beat"
        session.argumentIndex shouldBe 0
        session.argumentPlaceholder shouldBe "<direction>"
        session.span.query shouldBe "no"
        registry.completionCandidates(session).first().single().payload shouldBe "n"
    }

    test("supports suspending and Flow-backed completion sources") {
        val request = CompletionRequest(
            CommandCompletionSession(
                trigger = CommandTrigger("tag", "@"),
                triggerStart = 0,
                span = svd.ui.html.CompletionSpan(0, 3, "la"),
            ),
        )
        val synchronousResult = CommandCompletion("lara", "Lara")
        val suspendingProvider = CompletionProvider.suspending { listOf(synchronousResult) }
        val flowProvider = CompletionProvider.flow { flowOf(listOf(synchronousResult)) }

        suspendingProvider.candidates(request).first() shouldContainExactly listOf(synchronousResult)
        flowProvider.candidates(request).toList().single() shouldContainExactly listOf(synchronousResult)
    }

    test("intercepts known names and aliases while preserving unknown or malformed input") {
        val executed = mutableListOf<List<String>>()
        val registry = CommandRegistry<String>()
            .registerTrigger(CommandTrigger("slash", "/", TriggerAnchor.START_OF_INPUT))
            .registerCommand(
                Command(
                    name = "ooc",
                    aliases = setOf("aside"),
                    execute = { arguments, context -> executed += listOf(context) + arguments },
                ),
            )

        val handled = registry.interceptSubmit("/aside hello \"dear friend\"")
        (handled as SubmitInterception.Handled).arguments shouldContainExactly listOf("hello", "dear friend")
        registry.execute(handled, "host")
        executed.single() shouldContainExactly listOf("host", "hello", "dear friend")
        registry.interceptSubmit("/unknown text") shouldBe SubmitInterception.PassThrough("/unknown text")
        registry.interceptSubmit("ordinary prose") shouldBe SubmitInterception.PassThrough("ordinary prose")
        registry.interceptSubmit("ordinary prose\n/ooc hello") shouldBe
            SubmitInterception.PassThrough("ordinary prose\n/ooc hello")
        registry.interceptSubmit("/ooc \"unfinished") shouldBe SubmitInterception.PassThrough("/ooc \"unfinished")
    }

    test("registers unique command names and removes aliases together") {
        val registry = CommandRegistry<Unit>()
            .registerTrigger(CommandTrigger("slash", "/"))
            .registerCommand(Command("retry", aliases = setOf("again"), execute = { _, _ -> }))

        shouldThrow<IllegalArgumentException> {
            registry.registerCommand(Command("again", execute = { _, _ -> }))
        }
        registry.unregisterCommand("again") shouldBe true
        registry.interceptSubmit("/retry") shouldBe SubmitInterception.PassThrough("/retry")
    }
})