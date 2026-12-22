package svd.ui.html.commands

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class KeymapRegistryTest : FunSpec({
    test("normalizes the primary modifier to Command on macOS and Control elsewhere") {
        val keymaps = KeymapRegistry().register(
            KeymapBinding("palette", listOf(KeyStroke("k", setOf(KeyModifier.PRIMARY)))),
        )

        keymaps.dispatch(KeyInput("K", meta = true), KeymapPlatform.MACOS) shouldBe
            KeymapDispatch.Execute("palette")
        keymaps.dispatch(KeyInput("k", ctrl = true), KeymapPlatform.WINDOWS) shouldBe
            KeymapDispatch.Execute("palette")
        keymaps.dispatch(KeyInput("k", ctrl = true), KeymapPlatform.LINUX) shouldBe
            KeymapDispatch.Execute("palette")
        keymaps.dispatch(KeyInput("k", meta = true), KeymapPlatform.WINDOWS) shouldBe null
    }

    test("dispatches sequences and retries an unmatched stroke as a new sequence") {
        val keymaps = KeymapRegistry()
            .register(KeymapBinding("palette", listOf(KeyStroke("k", setOf(KeyModifier.PRIMARY)))))
            .register(KeymapBinding("cancel", listOf(KeyStroke("g"), KeyStroke("c"))))

        keymaps.dispatch(KeyInput("g"), KeymapPlatform.LINUX) shouldBe KeymapDispatch.Pending
        keymaps.dispatch(KeyInput("x"), KeymapPlatform.LINUX) shouldBe null
        keymaps.dispatch(KeyInput("k", ctrl = true), KeymapPlatform.LINUX) shouldBe
            KeymapDispatch.Execute("palette")
        keymaps.dispatch(KeyInput("g"), KeymapPlatform.LINUX) shouldBe KeymapDispatch.Pending
        keymaps.dispatch(KeyInput("c"), KeymapPlatform.LINUX) shouldBe KeymapDispatch.Execute("cancel")
    }

    test("ignores empty keys without interrupting a pending sequence") {
        val keymaps = KeymapRegistry().register(
            KeymapBinding("cancel", listOf(KeyStroke("g"), KeyStroke("c"))),
        )

        keymaps.dispatch(KeyInput("g"), KeymapPlatform.LINUX) shouldBe KeymapDispatch.Pending
        KeyStroke("Enter").matches(KeyInput(""), KeymapPlatform.LINUX) shouldBe false
        keymaps.dispatch(KeyInput(""), KeymapPlatform.LINUX) shouldBe null
        keymaps.dispatch(KeyInput("c"), KeymapPlatform.LINUX) shouldBe KeymapDispatch.Execute("cancel")
    }

    test("supports runtime keymap removal") {
        val keymaps = KeymapRegistry().register(KeymapBinding("submit", listOf(KeyStroke("Enter"))))

        keymaps.unregister("submit") shouldBe true
        keymaps.dispatch(KeyInput("Enter"), KeymapPlatform.LINUX) shouldBe null
    }

    test("matches a single keystroke with exact modifiers and primary normalization") {
        val ctrlEnter = KeyStroke("Enter", setOf(KeyModifier.CTRL))
        val primaryEnter = KeyStroke("Enter", setOf(KeyModifier.PRIMARY))
        val plainEnter = KeyStroke("enter")

        ctrlEnter.matches(KeyInput("Enter", ctrl = true), KeymapPlatform.WINDOWS) shouldBe true
        ctrlEnter.matches(KeyInput("Enter", meta = true), KeymapPlatform.MACOS) shouldBe false
        ctrlEnter.matches(KeyInput("Enter"), KeymapPlatform.WINDOWS) shouldBe false
        ctrlEnter.matches(KeyInput("Enter", ctrl = true, shift = true), KeymapPlatform.WINDOWS) shouldBe false

        primaryEnter.matches(KeyInput("Enter", meta = true), KeymapPlatform.MACOS) shouldBe true
        primaryEnter.matches(KeyInput("Enter", ctrl = true), KeymapPlatform.MACOS) shouldBe false
        primaryEnter.matches(KeyInput("Enter", ctrl = true), KeymapPlatform.WINDOWS) shouldBe true

        plainEnter.matches(KeyInput("Enter"), KeymapPlatform.LINUX) shouldBe true
        plainEnter.matches(KeyInput("Enter", shift = true), KeymapPlatform.LINUX) shouldBe false
    }
})