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

    test("supports runtime keymap removal") {
        val keymaps = KeymapRegistry().register(KeymapBinding("submit", listOf(KeyStroke("Enter"))))

        keymaps.unregister("submit") shouldBe true
        keymaps.dispatch(KeyInput("Enter"), KeymapPlatform.LINUX) shouldBe null
    }
})