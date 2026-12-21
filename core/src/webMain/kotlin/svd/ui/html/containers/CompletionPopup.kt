@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import svd.ui.html.CompletionGroup
import svd.ui.html.CompletionSpan
import svd.ui.html.NarrowedCompletion
import svd.ui.html.Tag
import svd.ui.html.moveCompletionActiveIndex
import svd.ui.html.narrowCompletionItems
import web.events.Event
import web.events.EventType
import web.events.addEventListener
import web.events.removeEventListener
import web.html.HTMLDivElement
import web.html.HTMLElement
import web.keyboard.KeyboardEvent
import web.window.window
import kotlin.js.JsAny
import kotlin.js.toJsString
import kotlin.js.unsafeCast
import kotlin.reflect.KClass

private var nextCompletionPopupId = 0

private external interface VisualViewportInterop : JsAny {
    val offsetLeft: Double
    val offsetTop: Double
    val width: Double
    val height: Double

    fun addEventListener(type: String, listener: (Event) -> Unit)
    fun removeEventListener(type: String, listener: (Event) -> Unit)
}

private external interface WindowVisualViewportInterop : JsAny {
    val visualViewport: VisualViewportInterop?
}

internal class CompletionControl(
    val element: HTMLElement,
    val value: () -> String,
    val selectionStart: () -> Int?,
    val selectionEnd: () -> Int?,
)

internal data class CompletionPopupConfiguration<T>(
    val input: CompletionControl,
    val activeSpan: (text: String, selectionStart: Int, selectionEnd: Int) -> CompletionSpan?,
    val items: (query: String) -> Iterable<T>,
    val keyOf: (T) -> String,
    val labelOf: (T) -> String,
    val groupOf: (T) -> String?,
    val descriptionOf: (T) -> String?,
    val keywordsOf: (T) -> Iterable<String>,
    val maxResults: Int,
    val wrapNavigation: Boolean,
    val onSelect: (T, CompletionSpan) -> Unit,
)

/**
 * A managed, top-layer completion popup attached to a text input or textarea. The popup narrows [items] each time
 * the input text or caret changes; [activeSpan] lets the caller decide when completion is active and which text
 * range [onSelect] should replace. The component never writes to the input's value or takes ownership of its
 * bindings.
 */
class CompletionPopup<T> internal constructor(
    id: String,
    private var configuration: CompletionPopupConfiguration<T>,
) : CustomComponent<HTMLDivElement>(Tag.Div, id) {
    private val input: CompletionControl
        get() = configuration.input
    private val activeSpan: (String, Int, Int) -> CompletionSpan?
        get() = configuration.activeSpan
    private val items: (String) -> Iterable<T>
        get() = configuration.items
    private val keyOf: (T) -> String
        get() = configuration.keyOf
    private val labelOf: (T) -> String
        get() = configuration.labelOf
    private val groupOf: (T) -> String?
        get() = configuration.groupOf
    private val descriptionOf: (T) -> String?
        get() = configuration.descriptionOf
    private val keywordsOf: (T) -> Iterable<String>
        get() = configuration.keywordsOf
    private val maxResults: Int
        get() = configuration.maxResults
    private val wrapNavigation: Boolean
        get() = configuration.wrapNavigation
    private val onSelect: (T, CompletionSpan) -> Unit
        get() = configuration.onSelect

    private val domId = "svd-completion-${nextCompletionPopupId++}"
    private val popup: Div
    private val listbox: Div
    private val liveRegion: Div
    private val optionListenerDisposers = mutableListOf<() -> Unit>()
    private var currentSpan: CompletionSpan? = null
    private var results = emptyList<NarrowedCompletion<T>>()
    private var activeIndex = -1
    private var dismissedSpanStart: Int? = null
    private var composing = false

    private val originalAttributes = listOf(
        "role",
        "aria-expanded",
        "aria-controls",
        "aria-autocomplete",
        "aria-activedescendant",
    )
        .associateWith(input.element::getAttribute)

    /** Whether the browser currently displays the completion popup. */
    val isOpen: Boolean
        get() = popup.element.matches(":popover-open")

    init {
        require(configuration.maxResults >= 0) { "The maximum completion result count cannot be negative" }
        element.setAttribute("style", "display: contents")

        popup = div("$id-popover") {
            element.setAttribute("id", "$domId-popover")
            element.setAttribute("popover", "auto")
            element.setAttribute("style", popupBaseStyle)
        }
        listbox = popup.div("$id-listbox") {
            element.setAttribute("id", "$domId-listbox")
            element.setAttribute("role", "listbox")
        }
        liveRegion = div("$id-status") {
            element.setAttribute("id", "$domId-status")
            element.setAttribute("role", "status")
            element.setAttribute("aria-live", "polite")
            element.setAttribute("aria-atomic", "true")
            element.setAttribute("style", liveRegionStyle)
        }

        input.element.setAttribute("role", "combobox")
        input.element.setAttribute("aria-expanded", "false")
        input.element.setAttribute("aria-controls", "$domId-listbox")
        input.element.setAttribute("aria-autocomplete", "list")

        observeInput("input", ::refreshIfNotComposing)
        observeInput("keyup", ::refreshIfNotComposing)
        observeInput("click", ::refreshIfNotComposing)
        observeInput("select", ::refreshIfNotComposing)
        observeInput("focus", ::refreshIfNotComposing)
        observeInput("blur", ::handleBlur)
        observeInput("compositionstart") { composing = true }
        observeInput("compositionend") {
            composing = false
            refresh()
        }
        observeInput("keydown", ::handleKeyDown)
        observePopup("toggle") { updateAccessibility() }

        val reposition: (Event) -> Unit = { if (isOpen) positionPopup() }
        observeWindow("resize", reposition)
        observeWindow("scroll", reposition)
        observeVisualViewport("resize", reposition)
        observeVisualViewport("scroll", reposition)

        addLifecycleDisposer(::clearOptionListeners)
        addLifecycleDisposer(::restoreInputAttributes)
    }

    internal fun updateConfiguration(configuration: CompletionPopupConfiguration<T>) {
        require(input.element === configuration.input.element) {
            "A completion popup's managed key cannot be reused for a different input element"
        }
        require(configuration.maxResults >= 0) { "The maximum completion result count cannot be negative" }
        this.configuration = configuration
        refresh()
    }

    /** Re-evaluates the caller's query and item provider, including after an external item-source update. */
    fun refresh() {
        if (composing || isDisposed) return

        val text = input.value()
        val selectionStart = input.selectionStart() ?: text.length
        val selectionEnd = input.selectionEnd() ?: selectionStart
        val span = activeSpan(text, selectionStart, selectionEnd)
        if (span == null) {
            currentSpan = null
            dismissedSpanStart = null
            results = emptyList()
            activeIndex = -1
            renderOptions(emptyList())
            liveRegion.setText("")
            hidePopup()
            return
        }
        require(span.start in 0..text.length && span.endExclusive in span.start..text.length) {
            "The completion span must be a valid range in the current input value"
        }
        currentSpan = span

        if (dismissedSpanStart == span.start) {
            activeIndex = -1
            renderOptions(emptyList())
            hidePopup()
            return
        }
        dismissedSpanStart = null

        val previouslyActiveKey = results.getOrNull(activeIndex)?.key
        val groups = narrowCompletionItems(
            items = items(span.query),
            query = span.query,
            keyOf = keyOf,
            labelOf = labelOf,
            groupOf = groupOf,
            keywordsOf = keywordsOf,
            maxResults = maxResults,
        )
        results = groups.flatMap(CompletionGroup<T>::items)
        activeIndex = previouslyActiveKey?.let { key -> results.indexOfFirst { it.key == key }.takeIf { it >= 0 } } ?: -1
        renderOptions(groups)
        liveRegion.setText("${results.size} suggestions available")

        if (results.isEmpty()) {
            hidePopup()
        } else {
            showPopup()
            positionPopup()
        }
    }

    /** Dismisses the current completion session until the caller reports that its active span has ended. */
    fun dismiss() {
        dismissedSpanStart = currentSpan?.start
        activeIndex = -1
        renderOptions(emptyList())
        hidePopup()
        if (currentSpan != null) liveRegion.setText("Suggestions dismissed")
    }

    private fun refreshIfNotComposing(@Suppress("UNUSED_PARAMETER") event: Event) = refresh()

    private fun handleBlur(@Suppress("UNUSED_PARAMETER") event: Event) {
        currentSpan = null
        activeIndex = -1
        hidePopup()
    }

    private fun handleKeyDown(event: Event) {
        if (composing) return
        val keyEvent = event.unsafeCast<KeyboardEvent>()
        if (keyEvent.isComposing) return
        if (keyEvent.altKey || keyEvent.ctrlKey || keyEvent.metaKey) return
        if (keyEvent.shiftKey && keyEvent.key in setOf("ArrowDown", "ArrowUp", "Enter", "Tab")) return

        when (keyEvent.key) {
            "ArrowDown" -> moveActiveOption(1, event)
            "ArrowUp" -> moveActiveOption(-1, event)
            "Enter", "Tab" -> {
                if (isOpen && activeIndex >= 0) {
                    event.preventDefault()
                    accept(activeIndex)
                }
            }
            "Escape" -> {
                if (isOpen) {
                    event.preventDefault()
                    event.stopPropagation()
                    dismiss()
                }
            }
        }
    }

    private fun moveActiveOption(direction: Int, event: Event) {
        if (!isOpen || results.isEmpty()) return
        event.preventDefault()
        activeIndex = moveCompletionActiveIndex(activeIndex, results.size, direction, wrapNavigation) ?: -1
        renderOptions(currentGroups())
        updateAccessibility()
    }

    private fun accept(index: Int) {
        val result = results.getOrNull(index) ?: return
        val span = currentSpan ?: return
        onSelect(result.item, span)
        currentSpan = null
        dismissedSpanStart = null
        activeIndex = -1
        hidePopup()
    }

    private fun currentGroups(): List<CompletionGroup<T>> {
        val grouped = linkedMapOf<String?, MutableList<NarrowedCompletion<T>>>()
        results.forEach { result -> grouped.getOrPut(result.group) { mutableListOf() }.add(result) }
        return grouped.map { (label, items) -> CompletionGroup(label, items) }
    }

    private fun renderOptions(groups: List<CompletionGroup<T>>) {
        clearOptionListeners()
        listbox.render {
            with(listbox) {
                var optionIndex = 0
                groups.forEachIndexed { groupIndex, group ->
                    if (group.label == null) {
                        group.items.forEach { result -> renderOption(result, optionIndex++) }
                    } else {
                        div("$id-group-$groupIndex") {
                            element.setAttribute("role", "group")
                            element.setAttribute("aria-label", group.label)
                            div("$id-group-label-$groupIndex") {
                                element.setAttribute("role", "presentation")
                                element.setAttribute("aria-hidden", "true")
                                element.setAttribute("style", groupLabelStyle)
                                +group.label
                            }
                            group.items.forEach { result -> renderOption(result, optionIndex++) }
                        }
                    }
                }
            }
        }
        updateActiveOption()
    }

    private fun Container<*>.renderOption(result: NarrowedCompletion<T>, index: Int) {
        div("$id-option-$index") {
            element.setAttribute("id", optionDomId(index))
            element.setAttribute("role", "option")
            element.setAttribute("aria-selected", (index == activeIndex).toString())
            element.setAttribute("style", optionStyle(index == activeIndex))
            span("$id-option-label-$index") {
                +result.label
            }
            descriptionOf(result.item)?.takeIf(String::isNotBlank)?.let { description ->
                span("$id-option-description-$index") {
                    element.setAttribute("style", optionDescriptionStyle)
                    +description
                }
            }
            observeOption(element, "pointerenter") {
                if (activeIndex != index) {
                    activeIndex = index
                    updateActiveOption()
                }
            }
            observeOption(element, "pointerdown") { event ->
                event.preventDefault()
                event.stopPropagation()
                accept(index)
            }
            observeOption(element, "click") {
                if (isOpen) accept(index)
            }
        }
    }

    private fun observeOption(target: HTMLElement, name: String, listener: (Event) -> Unit) {
        val type = eventType(name)
        target.addEventListener(type, listener)
        optionListenerDisposers.add { target.removeEventListener(type, listener) }
    }

    private fun clearOptionListeners() {
        optionListenerDisposers.forEach { it() }
        optionListenerDisposers.clear()
    }

    private fun updateActiveOption() {
        val options = listbox.element.querySelectorAll("[role='option']")
        for (index in 0 until options.length) {
            val option = options.item(index) ?: continue
            val selected = index == activeIndex
            option.setAttribute("aria-selected", selected.toString())
            option.setAttribute("style", optionStyle(selected))
        }
        updateAccessibility()
    }

    private fun showPopup() {
        if (!input.element.isConnected || !popup.element.isConnected) return
        if (!isOpen) popup.element.showPopover()
        updateAccessibility()
    }

    private fun hidePopup() {
        if (isOpen) popup.element.hidePopover()
        updateAccessibility()
    }

    private fun updateAccessibility() {
        val open = isOpen
        input.element.setAttribute("aria-expanded", open.toString())
        val activeId = results.getOrNull(activeIndex)?.let { optionDomId(activeIndex) }
        if (open && activeId != null) input.element.setAttribute("aria-activedescendant", activeId)
        else input.element.removeAttribute("aria-activedescendant")
    }

    private fun positionPopup() {
        if (!isOpen) return

        val anchor = input.element.getBoundingClientRect()
        val visualViewport = windowVisualViewport
        val viewportLeft = visualViewport?.offsetLeft ?: 0.0
        val viewportTop = visualViewport?.offsetTop ?: 0.0
        val viewportWidth = visualViewport?.width ?: window.innerWidth.toDouble()
        val viewportHeight = visualViewport?.height ?: window.innerHeight.toDouble()
        val margin = 8.0
        val availableAbove = (anchor.top - viewportTop - margin).coerceAtLeast(0.0)
        val availableBelow = (viewportTop + viewportHeight - anchor.bottom - margin).coerceAtLeast(0.0)
        val naturalHeight = popup.element.scrollHeight.toDouble()
        val preferredHeight = minOf(naturalHeight, 240.0)
        val openAbove = availableAbove >= preferredHeight || availableAbove > availableBelow
        val maxAvailableHeight = (viewportHeight - margin * 2).coerceAtLeast(0.0)
        val availableHeight = (if (openAbove) availableAbove else availableBelow).coerceAtMost(maxAvailableHeight)
        val popupHeight = minOf(naturalHeight, availableHeight).coerceAtLeast(0.0)
        val maxViewportWidth = (viewportWidth - margin * 2).coerceAtLeast(0.0)
        val popupWidth = anchor.width.coerceAtLeast(240.0).coerceAtMost(maxViewportWidth)
        val left = anchor.left.coerceIn(
            viewportLeft + margin,
            (viewportLeft + viewportWidth - margin - popupWidth).coerceAtLeast(viewportLeft + margin),
        )
        val requestedTop = if (openAbove) anchor.top - popupHeight - margin else anchor.bottom + margin
        val minTop = viewportTop + margin
        val maxTop = (viewportTop + viewportHeight - margin - popupHeight).coerceAtLeast(minTop)
        val top = requestedTop.coerceIn(minTop, maxTop)

        popup.element.setAttribute(
            "style",
            "$popupBaseStyle left:${left}px; top:${top}px; width:${popupWidth}px; max-height:${availableHeight}px;",
        )
    }

    private fun observeInput(name: String, listener: (Event) -> Unit) {
        val type = eventType(name)
        input.element.addEventListener(type, listener)
        addLifecycleDisposer { input.element.removeEventListener(type, listener) }
    }

    private fun observePopup(name: String, listener: (Event) -> Unit) {
        val type = eventType(name)
        popup.element.addEventListener(type, listener)
        addLifecycleDisposer { popup.element.removeEventListener(type, listener) }
    }

    private fun observeWindow(name: String, listener: (Event) -> Unit) {
        val type = eventType(name)
        window.addEventListener(type, listener)
        addLifecycleDisposer { window.removeEventListener(type, listener) }
    }

    private fun observeVisualViewport(name: String, listener: (Event) -> Unit) {
        val viewport = windowVisualViewport ?: return
        viewport.addEventListener(name, listener)
        addLifecycleDisposer { viewport.removeEventListener(name, listener) }
    }

    private val windowVisualViewport: VisualViewportInterop?
        get() = window.unsafeCast<WindowVisualViewportInterop>().visualViewport


    private fun restoreInputAttributes() {
        hidePopup()
        originalAttributes.forEach { (name, value) ->
            if (value == null) input.element.removeAttribute(name) else input.element.setAttribute(name, value)
        }
    }

    private fun optionDomId(index: Int): String = "$domId-option-$index"

    private fun eventType(name: String): EventType<Event> = name.toJsString().unsafeCast<EventType<Event>>()

    private val popupBaseStyle: String
        get() = "position:fixed; inset:auto; margin:0; box-sizing:border-box; max-width:calc(100vw - 16px); " +
            "overflow-y:auto; overscroll-behavior:contain; z-index:2147483647; " +
            "padding:max(.25rem, env(safe-area-inset-top)) 0 max(.25rem, env(safe-area-inset-bottom)); " +
            "border:1px solid color-mix(in srgb, currentColor 20%, transparent); border-radius:.65rem; " +
            "background:Canvas; color:CanvasText; box-shadow:0 10px 32px rgb(0 0 0 / 24%);"

    private val liveRegionStyle = "position:fixed; width:1px; height:1px; padding:0; margin:-1px; " +
        "overflow:hidden; clip:rect(0,0,0,0); white-space:nowrap; border:0;"

    private val groupLabelStyle = "box-sizing:border-box; padding:.45rem .8rem .25rem; " +
        "font-size:.75rem; font-weight:650; opacity:.72;"

    private val optionDescriptionStyle = "margin-left:auto; padding-left:1rem; font-size:.8rem; " +
        "opacity:.72; text-align:right; white-space:nowrap; overflow:hidden; text-overflow:ellipsis;"

    private fun optionStyle(selected: Boolean): String = "display:flex; align-items:center; box-sizing:border-box; " +
        "min-height:44px; padding:.6rem .8rem; cursor:pointer; touch-action:manipulation; " +
        if (selected) "background:Highlight; color:HighlightText;" else "background:transparent; color:inherit;"
}

private fun inputControl(input: Input): CompletionControl = CompletionControl(
    element = input.element,
    value = { input.value },
    selectionStart = { input.element.selectionStart },
    selectionEnd = { input.element.selectionEnd },
)

private fun inputControl(input: TextArea): CompletionControl = CompletionControl(
    element = input.element,
    value = { input.value },
    selectionStart = { input.element.selectionStart },
    selectionEnd = { input.element.selectionEnd },
)

/** Adds an accessible, managed completion popup for [input] without changing its value binding. */
fun <E : HTMLElement, T : Any> Container<E>.completionPopup(
    id: String,
    input: Input,
    activeSpan: (text: String, selectionStart: Int, selectionEnd: Int) -> CompletionSpan?,
    items: (query: String) -> Iterable<T>,
    keyOf: (T) -> String,
    labelOf: (T) -> String,
    groupOf: (T) -> String? = { null },
    descriptionOf: (T) -> String? = { null },
    keywordsOf: (T) -> Iterable<String> = { emptyList() },
    maxResults: Int = 10,
    wrapNavigation: Boolean = true,
    onSelect: (T, CompletionSpan) -> Unit,
): CompletionPopup<T> = addCompletionPopup(
    id,
    inputControl(input),
    activeSpan,
    items,
    keyOf,
    labelOf,
    groupOf,
    descriptionOf,
    keywordsOf,
    maxResults,
    wrapNavigation,
    onSelect,
)

/** Adds an accessible, managed completion popup for [input] without changing its value binding. */
fun <E : HTMLElement, T : Any> Container<E>.completionPopup(
    id: String,
    input: TextArea,
    activeSpan: (text: String, selectionStart: Int, selectionEnd: Int) -> CompletionSpan?,
    items: (query: String) -> Iterable<T>,
    keyOf: (T) -> String,
    labelOf: (T) -> String,
    groupOf: (T) -> String? = { null },
    descriptionOf: (T) -> String? = { null },
    keywordsOf: (T) -> Iterable<String> = { emptyList() },
    maxResults: Int = 10,
    wrapNavigation: Boolean = true,
    onSelect: (T, CompletionSpan) -> Unit,
): CompletionPopup<T> = addCompletionPopup(
    id,
    inputControl(input),
    activeSpan,
    items,
    keyOf,
    labelOf,
    groupOf,
    descriptionOf,
    keywordsOf,
    maxResults,
    wrapNavigation,
    onSelect,
)

private fun <E : HTMLElement, T : Any> Container<E>.addCompletionPopup(
    id: String,
    input: CompletionControl,
    activeSpan: (text: String, selectionStart: Int, selectionEnd: Int) -> CompletionSpan?,
    items: (query: String) -> Iterable<T>,
    keyOf: (T) -> String,
    labelOf: (T) -> String,
    groupOf: (T) -> String?,
    descriptionOf: (T) -> String?,
    keywordsOf: (T) -> Iterable<String>,
    maxResults: Int,
    wrapNavigation: Boolean,
    onSelect: (T, CompletionSpan) -> Unit,
): CompletionPopup<T> {
    val configuration = CompletionPopupConfiguration(
        input = input,
        activeSpan = activeSpan,
        items = items,
        keyOf = keyOf,
        labelOf = labelOf,
        groupOf = groupOf,
        descriptionOf = descriptionOf,
        keywordsOf = keywordsOf,
        maxResults = maxResults,
        wrapNavigation = wrapNavigation,
        onSelect = onSelect,
    )
    @Suppress("UNCHECKED_CAST")
    val componentType = CompletionPopup::class as KClass<out CompletionPopup<T>>
    val completionPopup = managedComponent(
        id = id,
        componentType = componentType,
        create = { CompletionPopup(id, configuration) },
    )
    completionPopup.updateConfiguration(configuration)
    return completionPopup
}