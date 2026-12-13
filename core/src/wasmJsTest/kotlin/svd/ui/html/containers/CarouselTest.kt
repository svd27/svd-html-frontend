@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.js.unsafeCast
import web.dom.document
import web.events.Event
import web.html.HTMLElement

class CarouselTest : FunSpec({
    test("renders accessible cards and compact controls that scroll the row") {
        runTest {
            val root = Div()
            root.provideCoroutineScope(this)
            document.body.appendChild(root.element)
            var carouselComponent: Carousel? = null

            root.render {
                root.div("carousel-parent") {
                    carouselComponent = carousel("featured", "Featured stories") {
                        card("first") { article { +"First story" } }
                        card("second") { article { +"Second story" } }
                        card("third") { article { +"Third story" } }
                    }
                }
            }
            val renderedCarousel = requireNotNull(carouselComponent)
            val viewport = renderedCarousel.element.querySelector(".svd-carousel__viewport")!!
            val cards = renderedCarousel.element.querySelector(".svd-carousel__cards")!!
            val previous = renderedCarousel.element.querySelector("button.svd-carousel__control")!!
            val next = renderedCarousel.element.querySelectorAll("button.svd-carousel__control").item(1)!!

            renderedCarousel.element.tagName.lowercase() shouldBe "section"
            renderedCarousel.element.getAttribute("aria-label") shouldBe "Featured stories"
            renderedCarousel.element.querySelector(".svd-carousel__controls")?.getAttribute("role") shouldBe "group"
            renderedCarousel.element.querySelector(".svd-carousel__controls")?.getAttribute("aria-label") shouldBe
                "Featured stories controls"
            viewport.getAttribute("tabindex") shouldBe "0"
            viewport.getAttribute("role") shouldBe "group"
            viewport.getAttribute("aria-label") shouldBe "Featured stories cards"
            renderedCarousel.element.querySelectorAll("ul > li.svd-carousel__card").length shouldBe 3
            renderedCarousel.element.textContent?.contains("Second story") shouldBe true
            previous.getAttribute("aria-label") shouldBe "Scroll Featured stories backward"
            next.getAttribute("aria-label") shouldBe "Scroll Featured stories forward"

            viewport.setAttribute("style", "width: 200px; overflow-x: auto;")
            cards.setAttribute("style", "width: 1000px;")
            next.dispatchEvent(Event(clickEventType))
            runCurrent()
            viewport.unsafeCast<HTMLElement>().scrollLeft shouldBe 200.0
            previous.dispatchEvent(Event(clickEventType))
            runCurrent()
            viewport.unsafeCast<HTMLElement>().scrollLeft shouldBe 0.0

            val secondCard = renderedCarousel.element.querySelector("[data-svd-id='second']")
            root.render {
                root.div("carousel-parent") {
                    carouselComponent = carousel("featured", "Saved stories") {
                        card("second") { article { +"Updated second story" } }
                        card("fourth") { article { +"Fourth story" } }
                    }
                }
            }

            renderedCarousel.element.getAttribute("aria-label") shouldBe "Saved stories"
            renderedCarousel.element.querySelector(".svd-carousel__controls")?.getAttribute("aria-label") shouldBe
                "Saved stories controls"
            renderedCarousel.element.querySelectorAll("ul > li").length shouldBe 2
            renderedCarousel.element.querySelector("[data-svd-id='second']") shouldBe secondCard
            renderedCarousel.element.textContent?.contains("Updated second story") shouldBe true
            renderedCarousel.element.textContent?.contains("First story") shouldBe false

            root.dispose()
            document.body.removeChild(root.element)
        }
    }

    test("requires an accessible label") {
        val root = Div()

        shouldThrow<IllegalArgumentException> {
            root.carousel("unnamed", " ")
        }

        root.dispose()
    }
})