@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.js.toJsString
import kotlin.js.unsafeCast
import web.dom.document
import web.events.Event
import web.events.EventType
import web.events.addEventListener

private data class CompletionChoice(
    val key: String,
    val label: String,
    val group: String,
)

class CompletionPopupTest : FunSpec({
    val choices = listOf(
        CompletionChoice("alpha", "Alpha", "Commands"),
        CompletionChoice("alpine", "Alpine", "Places"),
        CompletionChoice("beta", "Beta", "Commands"),
    )

    test("filters grouped results and selects with keyboard while retaining input focus") {
        val root = Div()
        val input = root.textInput("command-input")
        input.value = "/al"
        var selected: CompletionChoice? = null
        var selectedSpan: svd.ui.html.CompletionSpan? = null
        val popup = root.completionPopup(
            id = "command-completion",
            input = input,
            activeSpan = ::commandSpan,
            items = { choices },
            keyOf = CompletionChoice::key,
            labelOf = CompletionChoice::label,
            groupOf = CompletionChoice::group,
            onSelect = { choice, span ->
                selected = choice
                selectedSpan = span
            },
        )
        document.body.appendChild(root.element)

        try {
            input.element.focus()
            input.element.dispatchEvent(inputEvent())

            popup.isOpen shouldBe true
            input.element.getAttribute("role") shouldBe "combobox"
            input.element.getAttribute("aria-expanded") shouldBe "true"
            input.element.getAttribute("aria-autocomplete") shouldBe "list"
            root.element.querySelector("[role='status']")?.textContent shouldBe "2 suggestions available"

            val listboxId = input.element.getAttribute("aria-controls")!!
            val listbox = document.querySelector("#$listboxId")!!
            listbox.getAttribute("role") shouldBe "listbox"
            listbox.textContent shouldBe "CommandsAlphaPlacesAlpine"
            listbox.querySelectorAll("[role='option']").length shouldBe 2
            listbox.querySelectorAll("[role='group']").length shouldBe 2
            listbox.querySelector("[role='group']")?.getAttribute("aria-label") shouldBe "Commands"
            listbox.querySelectorAll("[role='option']").item(0)?.textContent shouldBe "Alpha"

            input.element.dispatchEvent(arrowDownEvent())
            input.element.getAttribute("aria-activedescendant") shouldBe
                listbox.querySelectorAll("[role='option']").item(0)?.getAttribute("id")

            input.element.dispatchEvent(arrowUpEvent())
            val lastOptionId = listbox.querySelectorAll("[role='option']").item(1)?.getAttribute("id")
            input.element.getAttribute("aria-activedescendant") shouldBe lastOptionId

            val enter = enterEvent()
            input.element.dispatchEvent(enter)
            enter.defaultPrevented shouldBe true
            selected shouldBe choices[1]
            selectedSpan?.query shouldBe "al"
            selectedSpan?.start shouldBe 0
            selectedSpan?.endExclusive shouldBe 3
            popup.isOpen shouldBe false
            document.activeElement shouldBe input.element
            input.value shouldBe "/al"
        } finally {
            if (popup.isOpen) popup.dismiss()
            root.dispose()
            document.body.removeChild(root.element)
        }
    }

    test("Escape stops propagation and keeps the same trigger dismissed until it ends") {
        val root = Div()
        val input = root.textInput("escape-input")
        input.value = "/alpha"
        var parentKeyDowns = 0
        root.element.addEventListener(eventType("keydown"), { _: Event ->
            parentKeyDowns++
            Unit
        })
        val popup = root.completionPopup(
            id = "escape-completion",
            input = input,
            activeSpan = ::commandSpan,
            items = { choices },
            keyOf = CompletionChoice::key,
            labelOf = CompletionChoice::label,
            onSelect = { _, _ -> },
        )
        document.body.appendChild(root.element)

        try {
            input.element.focus()
            input.element.dispatchEvent(inputEvent())
            popup.isOpen shouldBe true

            val escape = escapeEvent()
            input.element.dispatchEvent(escape)
            escape.defaultPrevented shouldBe true
            parentKeyDowns shouldBe 0
            popup.isOpen shouldBe false
            input.element.getAttribute("aria-expanded") shouldBe "false"

            input.element.blur()
            input.element.focus()
            popup.isOpen shouldBe false

            input.value = "/alphabet"
            input.element.dispatchEvent(inputEvent())
            popup.isOpen shouldBe false

            input.value = "plain text"
            input.element.dispatchEvent(inputEvent())
            input.value = "/beta"
            input.element.dispatchEvent(inputEvent())
            popup.isOpen shouldBe true
        } finally {
            if (popup.isOpen) popup.dismiss()
            root.dispose()
            document.body.removeChild(root.element)
        }
    }

    test("supports textarea, reports empty results, and restores attributes on disposal") {
        val root = Div()
        val input = root.textArea("textarea-input")
        input.value = "/missing"
        input.element.setAttribute("role", "searchbox")
        val popup = root.completionPopup(
            id = "textarea-completion",
            input = input,
            activeSpan = ::commandSpan,
            items = { choices },
            keyOf = CompletionChoice::key,
            labelOf = CompletionChoice::label,
            onSelect = { _, _ -> },
        )
        document.body.appendChild(root.element)

        input.element.dispatchEvent(inputEvent())
        popup.isOpen shouldBe false
        input.element.getAttribute("aria-expanded") shouldBe "false"
        root.element.querySelector("[role='status']")?.textContent shouldBe "0 suggestions available"

        root.dispose()
        input.element.getAttribute("role") shouldBe "searchbox"
        input.element.hasAttribute("aria-controls") shouldBe false
        document.body.removeChild(root.element)
    }

    test("Tab accepts the active result and prevents premature focus movement") {
        val root = Div()
        val input = root.textInput("tab-input")
        input.value = "/al"
        var selected: CompletionChoice? = null
        val popup = root.completionPopup(
            id = "tab-completion",
            input = input,
            activeSpan = ::commandSpan,
            items = { choices },
            keyOf = CompletionChoice::key,
            labelOf = CompletionChoice::label,
            onSelect = { choice, _ -> selected = choice },
        )
        document.body.appendChild(root.element)

        try {
            input.element.focus()
            input.element.dispatchEvent(inputEvent())
            val modifiedEnter = modifiedEnterEvent()
            input.element.dispatchEvent(modifiedEnter)
            modifiedEnter.defaultPrevented shouldBe false
            selected shouldBe null
            popup.isOpen shouldBe true

            input.element.dispatchEvent(arrowDownEvent())
            val shiftTab = shiftTabEvent()
            input.element.dispatchEvent(shiftTab)
            shiftTab.defaultPrevented shouldBe false
            selected shouldBe null
            popup.isOpen shouldBe true

            val tab = tabEvent()
            input.element.dispatchEvent(tab)

            tab.defaultPrevented shouldBe true
            selected shouldBe choices[0]
            popup.isOpen shouldBe false
            document.activeElement shouldBe input.element
        } finally {
            if (popup.isOpen) popup.dismiss()
            root.dispose()
            document.body.removeChild(root.element)
        }
    }

    test("pointer hover and touch selection retain the input caret and meet touch sizing") {
        val root = Div()
        val input = root.textInput("pointer-input")
        input.value = "/al"
        var selected: CompletionChoice? = null
        var selectionCount = 0
        val popup = root.completionPopup(
            id = "pointer-completion",
            input = input,
            activeSpan = ::commandSpan,
            items = { choices },
            keyOf = CompletionChoice::key,
            labelOf = CompletionChoice::label,
            onSelect = { choice, _ ->
                selected = choice
                selectionCount++
            },
        )
        document.body.appendChild(root.element)

        try {
            input.element.focus()
            input.element.setSelectionRange(3, 3)
            input.element.dispatchEvent(inputEvent())

            popup.isOpen shouldBe true
            val options = popup.element.querySelectorAll("[role='option']")
            options.length shouldBe 2
            options.item(1)?.getAttribute("style")?.contains("min-height:44px") shouldBe true

            val popover = popup.element.querySelector("[popover='auto']")!!
            popover.getAttribute("style")?.contains("position:fixed") shouldBe true
            popover.getAttribute("style")?.contains("safe-area-inset-top") shouldBe true

            val secondOption = options.item(1)!!
            secondOption.dispatchEvent(pointerEnterEvent())
            input.element.getAttribute("aria-activedescendant") shouldBe secondOption.getAttribute("id")

            val pointerDown = touchPointerDownEvent()
            secondOption.dispatchEvent(pointerDown)

            pointerDown.defaultPrevented shouldBe true
            selected shouldBe choices[1]
            selectionCount shouldBe 1
            popup.isOpen shouldBe false
            input.element.selectionStart shouldBe 3
            input.element.selectionEnd shouldBe 3
            document.activeElement shouldBe input.element

            popup.refresh()
            popup.isOpen shouldBe true
            val firstOption = popup.element.querySelector("[role='option']")!!
            firstOption.dispatchEvent(Event(eventType("click")))
            selected shouldBe choices[0]
            selectionCount shouldBe 2
            popup.isOpen shouldBe false
            input.element.selectionStart shouldBe 3
            input.element.selectionEnd shouldBe 3
        } finally {
            if (popup.isOpen) popup.dismiss()
            root.dispose()
            document.body.removeChild(root.element)
        }
    }

    test("refreshes item providers and selection handlers when the managed declaration is reused") {
        val root = Div()
        val firstChoices = listOf(CompletionChoice("first", "Alpha", "Old group"))
        val updatedChoices = listOf(CompletionChoice("updated", "Alpine", "New group"))
        var input: Input? = null
        var popup: CompletionPopup<CompletionChoice>? = null
        var oldSelection: CompletionChoice? = null
        var updatedSelection: CompletionChoice? = null

        root.render {
            input = root.textInput("reused-input")
            popup = root.completionPopup(
                id = "reused-completion",
                input = input!!,
                activeSpan = ::commandSpan,
                items = { firstChoices },
                keyOf = CompletionChoice::key,
                labelOf = CompletionChoice::label,
                groupOf = CompletionChoice::group,
                onSelect = { choice, _ -> oldSelection = choice },
            )
        }
        val originalPopup = popup
        val commandInput = input!!
        document.body.appendChild(root.element)

        try {
            commandInput.value = "/al"
            commandInput.element.focus()
            commandInput.element.dispatchEvent(inputEvent())
            popup?.isOpen shouldBe true

            root.render {
                val reusedInput = root.textInput("reused-input")
                input = reusedInput
                popup = root.completionPopup(
                    id = "reused-completion",
                    input = reusedInput,
                    activeSpan = ::commandSpan,
                    items = { updatedChoices },
                    keyOf = CompletionChoice::key,
                    labelOf = CompletionChoice::label,
                    groupOf = CompletionChoice::group,
                    onSelect = { choice, _ -> updatedSelection = choice },
                )
            }

            popup shouldBe originalPopup
            popup?.isOpen shouldBe true
            root.element.querySelector("[role='listbox']")?.textContent shouldBe "New groupAlpine"
            commandInput.element.dispatchEvent(arrowDownEvent())
            commandInput.element.dispatchEvent(enterEvent())

            updatedSelection shouldBe updatedChoices.single()
            oldSelection shouldBe null
        } finally {
            popup?.let { if (it.isOpen) it.dismiss() }
            root.dispose()
            document.body.removeChild(root.element)
        }
    }
})

private fun commandSpan(text: String, selectionStart: Int, selectionEnd: Int): svd.ui.html.CompletionSpan? {
    if (!text.startsWith("/") || selectionStart != selectionEnd || selectionEnd < 1) return null
    return svd.ui.html.CompletionSpan(0, selectionEnd, text.substring(1, selectionEnd))
}

private fun inputEvent(): Event = Event(eventType("input"))

private fun eventType(name: String): EventType<Event> = name.toJsString().unsafeCast<EventType<Event>>()

private fun arrowDownEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true, cancelable: true })").unsafeCast<Event>()

private fun arrowUpEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'ArrowUp', bubbles: true, cancelable: true })").unsafeCast<Event>()

private fun enterEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true })").unsafeCast<Event>()

private fun tabEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true })").unsafeCast<Event>()

private fun modifiedEnterEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'Enter', ctrlKey: true, bubbles: true, cancelable: true })").unsafeCast<Event>()

private fun shiftTabEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'Tab', shiftKey: true, bubbles: true, cancelable: true })").unsafeCast<Event>()

private fun escapeEvent(): Event =
    js("new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true })").unsafeCast<Event>()

private fun pointerEnterEvent(): Event =
    js("new PointerEvent('pointerenter', { cancelable: true, pointerType: 'mouse' })").unsafeCast<Event>()

private fun touchPointerDownEvent(): Event =
    js("new PointerEvent('pointerdown', { bubbles: true, cancelable: true, pointerType: 'touch' })").unsafeCast<Event>()