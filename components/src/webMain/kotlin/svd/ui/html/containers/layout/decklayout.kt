@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers.layout

import kotlin.js.unsafeCast
import svd.ui.html.Tag
import svd.ui.html.containers.Button
import svd.ui.html.containers.Container
import svd.ui.html.containers.CustomComponent
import svd.ui.html.containers.CustomContainer
import svd.ui.html.containers.addClass
import svd.ui.html.containers.managedComponent
import svd.ui.html.containers.onEvent
import web.events.Event
import web.html.HTMLDivElement
import web.keyboard.KeyboardEvent

private var nextDeckDomId = 0

private fun nextDeckElementId(kind: String): String = "svd-deck-$kind-${nextDeckDomId++}"

/** A one-visible-view layout. Views are keyed and retain their container identity while inactive. */
open class DeckLayout protected constructor(
    id: String,
    tabListLabel: String?,
) : CustomComponent<HTMLDivElement>(Tag.Div, id) {
    constructor(id: String = "") : this(id, null)

    private val tabList: DeckTabList?
    private val panelHost: DeckPanelHost
    private val viewIds = mutableListOf<String>()

    /** The key of the currently visible view, or `null` when the deck is empty. */
    var selectedViewId: String? = null
        private set

    init {
        require(tabListLabel == null || tabListLabel.isNotBlank()) {
            "A tab list must have a non-blank accessible label"
        }
        addClass("decklayout")
        tabList = tabListLabel?.let { label ->
            managedComponent("tabs", DeckTabList::class) { DeckTabList(label) }
        }
        panelHost = managedComponent("panels", DeckPanelHost::class, ::DeckPanelHost)
    }

    /** Adds a fresh, detached view under [id]. The first view is selected automatically. */
    open fun <V : Container<*>> addView(id: String, view: V, select: Boolean = false): V {
        require(id.isNotBlank()) { "Deck view IDs must not be blank" }
        require(panelHost.getChild(id) == null) { "A deck view with key $id already exists" }

        panelHost.addChild(id, view)
        viewIds += id
        configureView(id, view)
        if (selectedViewId == null || select) {
            selectView(id)
        } else {
            view.element.setAttribute("hidden", "")
        }
        return view
    }

    /** Selects a view by key, returning `false` when the key is not present. */
    fun selectView(id: String): Boolean {
        if (panelHost.getChild(id) == null) return false

        selectedViewId = id
        viewIds.forEach { viewId ->
            val view = panelHost.getChild(viewId) ?: return@forEach
            if (viewId == id) view.element.removeAttribute("hidden") else view.element.setAttribute("hidden", "")
        }
        selectionChanged(id)
        return true
    }

    /** Removes and disposes a view. If it was selected, the next view (or previous last view) is selected. */
    open fun removeView(id: String): Boolean {
        val index = viewIds.indexOf(id)
        if (index < 0 || !panelHost.removeChild(id)) return false

        viewIds.removeAt(index)
        if (selectedViewId == id) {
            selectedViewId = viewIds.getOrNull(index.coerceAtMost(viewIds.lastIndex))
            selectedViewId?.let(::selectView) ?: selectionChanged(null)
        }
        return true
    }

    protected open fun configureView(id: String, view: Container<*>) = Unit

    protected open fun selectionChanged(selectedId: String?) = Unit

    protected fun addTabControl(id: String, control: Button) {
        checkNotNull(tabList) { "This deck does not have a tab list" }.addChild(id, control)
    }

    protected fun removeTabControl(id: String): Boolean = tabList?.removeChild(id) == true

    protected fun tabControl(id: String): Container<*>? = tabList?.getChild(id)
}

/** A deck with accessible tabs. Arrow keys move and activate tabs; Home and End select the first and last tab. */
class TabPanel(
    id: String = "",
    ariaLabel: String = "Tabs",
) : DeckLayout(id, ariaLabel) {
    private val tabIds = mutableListOf<String>()
    private val tabDomIds = mutableMapOf<String, String>()

    init {
        addClass("tabpanel")
    }

    /** Adds a tab and its associated view. The tab label must not be blank. */
    fun <V : Container<*>> addTab(
        id: String,
        label: String,
        view: V,
        select: Boolean = false,
    ): V {
        require(label.isNotBlank()) { "Tab labels must not be blank" }
        require(id !in tabIds) { "A tab with key $id already exists" }
        val tabId = nextDeckElementId("tab")
        tabDomIds[id] = tabId

        val addedView = try {
            super.addView(id, view, select)
        } catch (failure: Throwable) {
            tabDomIds.remove(id)
            throw failure
        }
        val tab = Button().also { button ->
            button.element.setAttribute("id", tabId)
            button.element.setAttribute("type", "button")
            button.element.setAttribute("role", "tab")
            button.element.setAttribute("aria-controls", requireNotNull(view.element.getAttribute("id")))
            button.element.textContent = label
            button.onEvent {
                click { selectView(id) }
                keyDown { event -> handleKeyDown(id, event) }
            }
        }
        addTabControl(id, tab)
        tabIds += id
        updateTabSelection(selectedViewId)
        return addedView
    }

    /** Adds a view using its key as the visible tab label. */
    override fun <V : Container<*>> addView(id: String, view: V, select: Boolean): V = addTab(id, id, view, select)

    /** Removes the tab and its associated view, disposing the view and its resources. */
    override fun removeView(id: String): Boolean = removeTab(id)

    /** Removes the tab and its associated view, disposing the view and its resources. */
    fun removeTab(id: String): Boolean {
        if (id !in tabIds) return false
        removeTabControl(id)
        tabIds.remove(id)
        tabDomIds.remove(id)
        return super.removeView(id)
    }

    override fun configureView(id: String, view: Container<*>) {
        if (view.element.getAttribute("id").isNullOrBlank()) {
            view.element.setAttribute("id", nextDeckElementId("panel"))
        }
        view.element.setAttribute("role", "tabpanel")
        view.element.setAttribute("aria-labelledby", requireNotNull(tabDomIds[id]))
        view.element.setAttribute("tabindex", "0")
    }

    override fun selectionChanged(selectedId: String?) {
        updateTabSelection(selectedId)
    }

    private fun updateTabSelection(selectedId: String?) {
        tabIds.forEach { id ->
            val tab = tabControl(id) ?: return@forEach
            val selected = id == selectedId
            tab.element.setAttribute("aria-selected", selected.toString())
            tab.element.setAttribute("tabindex", if (selected) "0" else "-1")
        }
    }

    private fun handleKeyDown(id: String, event: Event) {
        val currentIndex = tabIds.indexOf(id)
        if (currentIndex < 0 || tabIds.isEmpty()) return

        val key = event.unsafeCast<KeyboardEvent>().key
        val targetIndex = when (key) {
            "ArrowRight" -> (currentIndex + 1) % tabIds.size
            "ArrowLeft" -> (currentIndex - 1 + tabIds.size) % tabIds.size
            "Home" -> 0
            "End" -> tabIds.lastIndex
            else -> return
        }
        event.preventDefault()
        val targetId = tabIds[targetIndex]
        selectView(targetId)
        tabControl(targetId)?.element?.focus()
    }
}

/** Adds a managed [DeckLayout] whose views are added through [DeckLayout.addView]. */
fun Container<*>.deckLayout(id: String = ""): DeckLayout = if (id.isBlank()) {
    managedComponent(DeckLayout::class) { DeckLayout(id) }
} else {
    managedComponent(id, DeckLayout::class) { DeckLayout(id) }
}

/** Adds a managed [TabPanel] with the accessible name [ariaLabel]. */
fun Container<*>.tabPanel(id: String = "", ariaLabel: String = "Tabs"): TabPanel = if (id.isBlank()) {
    managedComponent(TabPanel::class) { TabPanel(id, ariaLabel) }
} else {
    managedComponent(id, TabPanel::class) { TabPanel(id, ariaLabel) }
}

private class DeckPanelHost : CustomContainer<HTMLDivElement>(Tag.Div) {
    init {
        addClass("decklayout-panels")
    }
}

private class DeckTabList(ariaLabel: String) : CustomContainer<HTMLDivElement>(Tag.Div) {
    init {
        addClass("decklayout-tabs")
        element.setAttribute("role", "tablist")
        element.setAttribute("aria-label", ariaLabel)
        element.setAttribute("aria-orientation", "horizontal")
    }
}