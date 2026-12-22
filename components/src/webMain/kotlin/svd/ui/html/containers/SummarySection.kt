package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.HTMLDetailsElement
import web.html.HTMLElement

/** A managed, native disclosure section with a label and compact summary. */
class SummarySection internal constructor(
    label: String,
    summaryText: String,
    initiallyExpanded: Boolean,
) : CustomComponent<HTMLDetailsElement>(Tag.Details) {
    private lateinit var labelContent: Span
    private lateinit var summaryContent: Span
    private val sectionContent: Div

    init {
        require(label.isNotBlank()) { "A summary section must have a non-blank label" }
        addClass("editor")
        addClass("section")
        if (initiallyExpanded) element.setAttribute("open", "")

        tag(Tag.Summary, "summary") {
            addClass("tag")
            addClass("summary")
            labelContent = span("label") {
                addClass("summary__label")
            }
            summaryContent = span("preview") {
                addClass("summary__preview")
            }
        }
        sectionContent = div("content") {
            addClass("editor")
            addClass("section__content")
        }
        setSummary(label, summaryText)
    }

    internal fun renderSection(
        label: String,
        summaryText: String,
        init: Div.() -> Unit,
    ) {
        setSummary(label, summaryText)
        sectionContent.render { sectionContent.init() }
    }

    /** Updates the visible label and preview without rebuilding the disclosure content. */
    fun setSummary(label: String, summaryText: String) {
        require(label.isNotBlank()) { "A summary section must have a non-blank label" }
        labelContent.element.textContent = label
        summaryContent.element.textContent = summaryText
    }
}

/**
 * Adds a managed native `<details>` section whose open state survives managed rerenders.
 * The summary is keyboard-operable through the browser's native `<summary>` behavior.
 */
fun <T : HTMLElement> Container<T>.summarySection(
    id: String,
    label: String,
    summaryText: String,
    initiallyExpanded: Boolean = false,
    init: Div.() -> Unit = {},
): SummarySection {
    require(label.isNotBlank()) { "A summary section must have a non-blank label" }
    return managedComponent(
        id = id,
        componentType = SummarySection::class,
        create = { SummarySection(label, summaryText, initiallyExpanded) },
    ).also { section -> section.renderSection(label, summaryText, init) }
}