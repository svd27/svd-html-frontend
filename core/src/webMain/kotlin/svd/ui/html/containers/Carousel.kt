package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.HTMLElement

/** A named, horizontally scrollable list with compact previous and next controls. */
class Carousel internal constructor(ariaLabel: String) : CustomComponent<HTMLElement>(Tag.Section) {
    private lateinit var previousButton: Button
    private lateinit var nextButton: Button
    private lateinit var viewport: Div
    private lateinit var cards: Ul

    init {
        require(ariaLabel.isNotBlank()) { "A carousel must have a non-blank accessible label" }
        addClass("svd-carousel")

        div("controls") {
            addClass("svd-carousel__controls")
            element.setAttribute("role", "group")
            previousButton = button("previous") {
                addClass("svd-carousel__control")
                element.setAttribute("type", "button")
                +"‹"
            }
            nextButton = button("next") {
                addClass("svd-carousel__control")
                element.setAttribute("type", "button")
                +"›"
            }
        }

        viewport = div("viewport") {
            addClass("svd-carousel__viewport")
            element.setAttribute("role", "group")
            element.tabIndex = 0
            cards = ul("cards") {
                addClass("svd-carousel__cards")
            }
        }

        previousButton.onClick { scrollByPage(-1) }
        nextButton.onClick { scrollByPage(1) }
        updateAriaLabel(ariaLabel)
    }

    /** Adds a managed card as a semantic list item. Give conditional or reordered cards a stable [id]. */
    fun card(id: String = "", init: Li.() -> Unit): Li = cards.li(id) {
        addClass("svd-carousel__card")
        init()
    }

    internal fun renderCards(ariaLabel: String, init: Carousel.() -> Unit) {
        updateAriaLabel(ariaLabel)
        cards.render { init() }
    }

    private fun updateAriaLabel(ariaLabel: String) {
        element.setAttribute("aria-label", ariaLabel)
        element.querySelector(".svd-carousel__controls")?.setAttribute("aria-label", "$ariaLabel controls")
        viewport.element.setAttribute("aria-label", "$ariaLabel cards")
        previousButton.element.setAttribute("aria-label", "Scroll $ariaLabel backward")
        nextButton.element.setAttribute("aria-label", "Scroll $ariaLabel forward")
    }

    private fun scrollByPage(direction: Int) {
        viewport.element.scrollLeft += viewport.element.clientWidth * direction
    }
}

/** Adds a managed carousel with a required accessible name and managed card content. */
fun <T : HTMLElement> Container<T>.carousel(
    id: String,
    ariaLabel: String,
    init: Carousel.() -> Unit = {},
): Carousel {
    require(ariaLabel.isNotBlank()) { "A carousel must have a non-blank accessible label" }
    return managedComponent(id, Carousel::class, { Carousel(ariaLabel) })
        .also { carousel -> carousel.renderCards(ariaLabel, init) }
}