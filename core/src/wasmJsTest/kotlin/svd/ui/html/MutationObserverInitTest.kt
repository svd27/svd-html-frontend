package svd.ui.html

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class MutationObserverInitTest : FunSpec({
    test("creates MutationObserver options as a JavaScript object") {
        val options = mutationObserverInit(
            childList = true,
            subtree = true,
            attributes = false,
            characterData = true
        )

        options.childList shouldBe true
        options.subtree shouldBe true
        options.attributes shouldBe false
        options.characterData shouldBe true
    }
})