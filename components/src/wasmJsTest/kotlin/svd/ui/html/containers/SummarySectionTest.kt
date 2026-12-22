@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlin.js.unsafeCast
import web.dom.document
import web.html.HTMLElement

class SummarySectionTest : FunSpec({
    test("renders semantic summaries and preserves expansion across managed updates") {
        runTest {
            val root = Div()
            val host = ComponentTestHost(this)
            host.addChild("root", root)
            document.body.appendChild(host.element)
            var section: SummarySection? = null

            root.render {
                root.div("editor") {
                    section = summarySection("appearance", "Appearance", "Silver hair") {
                        p { +"Character appearance" }
                    }
                }
            }

            val renderedSection = requireNotNull(section)
            val summary = renderedSection.element.querySelector("summary")!!
            renderedSection.element.tagName.lowercase() shouldBe "details"
            renderedSection.element.getAttribute("class")?.split(' ')?.contains("editor") shouldBe true
            renderedSection.element.getAttribute("class")?.split(' ')?.contains("section") shouldBe true
            renderedSection.element.getAttribute("open") shouldBe null
            summary.getAttribute("class")?.split(' ')?.contains("tag") shouldBe true
            summary.getAttribute("class")?.split(' ')?.contains("summary") shouldBe true
            summary.querySelector(".summary__label")?.textContent shouldBe "Appearance"
            summary.querySelector(".summary__preview")?.textContent shouldBe "Silver hair"
            renderedSection.element.querySelector(".editor.section__content")?.textContent shouldBe
                "Character appearance"

            summary.unsafeCast<HTMLElement>().click()
            renderedSection.element.getAttribute("open") shouldBe ""

            val retainedElement = renderedSection.element
            root.render {
                root.div("editor") {
                    section = summarySection("appearance", "Appearance", "A blue-eyed traveler") {
                        p { +"Updated appearance" }
                    }
                }
            }

            val updatedSection = requireNotNull(section)
            updatedSection.element shouldBe retainedElement
            updatedSection.element.getAttribute("open") shouldBe ""
            updatedSection.element.querySelector(".summary__preview")?.textContent shouldBe "A blue-eyed traveler"
            updatedSection.element.textContent?.contains("Updated appearance") shouldBe true
            updatedSection.element.textContent?.contains("Character appearance") shouldBe false

            host.removeChild("root")
            document.body.removeChild(host.element)
        }
    }

    test("requires a non-blank label") {
        val root = Div()

        shouldThrow<IllegalArgumentException> {
            root.summarySection("unnamed", " ", "Preview")
        }
    }

    test("can start expanded when requested") {
        val section = Div().summarySection("expanded", "Expanded", "Preview", initiallyExpanded = true)

        section.element.getAttribute("open") shouldBe ""
    }
})