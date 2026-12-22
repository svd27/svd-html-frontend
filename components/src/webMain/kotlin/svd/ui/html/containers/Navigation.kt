@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlin.reflect.KClass
import svd.ui.html.Tag
import web.events.Event
import web.html.HTMLElement
import web.keyboard.KeyboardEvent

data class NavigationItem<Key : Any>(
    val key: Key,
    val label: String,
    val href: String,
)

/**
 * A list within a [Navigation] landmark. Custom [content] is rendered inside its own list item,
 * allowing controls that are not navigation links to share the navigation layout. An expandable
 * group must contain exactly one navigation item and custom content, and its [expansionKey] must
 * be unique within its navigation. [expansionHandle] renders custom disclosure content; the
 * keyboard-operable disclosure handle's `data-expanded` attribute can style its open and closed states.
 * A click collapses the group only when its target is inside an element marked `data-navigation-action`;
 * settings controls and their `change` events leave the group open.
 */
data class NavigationGroup<Key : Any>(
    val items: List<NavigationItem<Key>> = emptyList(),
    val ariaLabel: String? = null,
    val className: String = "",
    val content: (Li.() -> Unit)? = null,
    val expansionKey: String? = null,
    val expandable: Boolean = false,
    val initiallyExpanded: Boolean = false,
    val expansionLabel: String? = null,
    val expansionHandle: (Span.() -> Unit)? = null,
)

class Navigation<Key : Any> internal constructor(
    private val navigationId: String,
    ariaLabel: String,
    private val expandable: Boolean,
    initiallyExpanded: Boolean,
    private val expansionLabel: String,
) : CustomComponent<HTMLElement>(Tag.Nav, navigationId) {
    private val links = mutableMapOf<Key, A>()
    private val groupExpansionStates = mutableMapOf<String, Boolean>()
    private val groupExpansionControls = mutableMapOf<String, HTMLElement>()
    private val groupExpansionHandles = mutableMapOf<String, HTMLElement>()
    private val groupSubmenus = mutableMapOf<String, HTMLElement>()
    private var selectedKeySet = false
    private var configuredAriaLabel = ariaLabel
    private var configuredOnNavigate: (Key, Event) -> Unit = { _, _ -> }
    private var customOnNavigate: ((Key, Event) -> Unit)? = null
    private var expansionButton: HTMLElement? = null
    private var expansionHandle: HTMLElement? = null
    private var submenu: HTMLElement? = null

    /** Whether the navigation's submenu is currently visible. Non-expandable navigations are always expanded. */
    var isExpanded: Boolean = !expandable || initiallyExpanded
        private set

    var selectedKey: Key? = null
        private set

    var onNavigate: (Key, Event) -> Unit
        get() = customOnNavigate ?: configuredOnNavigate
        set(value) {
            customOnNavigate = value
        }

    internal fun renderNavigation(
        ariaLabel: String,
        groups: List<NavigationGroup<Key>>,
        selectedKey: Key?,
        onNavigate: (Key, Event) -> Unit,
    ) {
        validateNavigation(ariaLabel, groups)

        configuredAriaLabel = ariaLabel
        element.setAttribute("aria-label", ariaLabel)
        configuredOnNavigate = onNavigate
        links.clear()
        groupExpansionControls.clear()
        groupExpansionHandles.clear()
        groupSubmenus.clear()

        render {
            if (expandable) {
                val toggle = button(id = "expansion-toggle") {
                    element.setAttribute("type", "button")
                    element.setAttribute("aria-label", expansionLabel)
                    addClass("svd-navigation__toggle")
                    +expansionLabel
                    val handle = tag(Tag.Span, "expansion-handle") {
                        element.setAttribute("aria-hidden", "true")
                        addClass("svd-navigation__expansion-handle")
                        +(if (isExpanded) "▾" else "▸")
                    }
                    expansionHandle = handle.element
                }
                expansionButton = toggle.element
                toggle.onClick { this@Navigation.setExpanded(!this@Navigation.isExpanded) }

                val submenuContainer = div(id = "submenu") {
                    addClass("svd-navigation__submenu")
                    renderGroups(groups, this)
                }
                submenu = submenuContainer.element
            } else {
                expansionButton = null
                expansionHandle = null
                submenu = null
                renderGroups(groups, this@Navigation)
            }
        }

        updateExpansion()
        if (!selectedKeySet) this.selectedKey = selectedKey
        updateSelectedLinks()
    }

    fun select(key: Key?) {
        selectedKey = key
        selectedKeySet = true
        updateSelectedLinks()
    }

    /** Sets the submenu visibility when expansion is enabled; otherwise this has no effect. */
    fun setExpanded(expanded: Boolean) {
        if (!expandable || isExpanded == expanded) return
        isExpanded = expanded
        updateExpansion()
    }

    /** Returns whether the expandable group identified by [expansionKey] is open. */
    fun isGroupExpanded(expansionKey: String): Boolean = groupExpansionStates[expansionKey] ?: false

    /** Sets the visibility of an expandable group identified by [expansionKey]. */
    fun setGroupExpanded(expansionKey: String, expanded: Boolean) {
        if (expansionKey !in groupExpansionStates || isGroupExpanded(expansionKey) == expanded) return
        groupExpansionStates[expansionKey] = expanded
        updateGroupExpansion(expansionKey)
    }

    /** Replaces the navigation groups while preserving their managed lifecycle and click bindings. */
    fun update(groups: Collection<NavigationGroup<Key>>, selectedKey: Key? = this.selectedKey) {
        renderNavigation(configuredAriaLabel, groups.toList(), selectedKey, configuredOnNavigate)
        select(selectedKey)
    }

    private fun renderGroups(groups: List<NavigationGroup<Key>>, parent: Container<*>) {
        with(parent) {
            groups.forEachIndexed { groupIndex, group ->
                ul(id = "group-$groupIndex") {
                    if (group.className.isNotBlank()) addClass(group.className)
                    group.ariaLabel?.let { element.setAttribute("aria-label", it) }

                    if (group.expandable) {
                        val expansionKey = requireNotNull(group.expansionKey)
                        val item = group.items.single()
                        groupExpansionStates.getOrPut(expansionKey) { group.initiallyExpanded }

                        li(id = "expandable-item") {
                            addClass("svd-navigation__expandable-item")
                            val submenuId = navigationId.takeIf(String::isNotBlank)
                                ?.let { "$it-submenu-$groupIndex" }
                            val toggle = span(id = "group-expansion-toggle") {
                                element.setAttribute("role", "button")
                                element.setAttribute("tabindex", "0")
                                element.setAttribute("aria-label", requireNotNull(group.expansionLabel))
                                submenuId?.let { element.setAttribute("aria-controls", it) }
                                addClass("svd-navigation__group-toggle")
                                val handle = span(id = "group-expansion-handle") {
                                    element.setAttribute("aria-hidden", "true")
                                    addClass("svd-navigation__expansion-handle")
                                    if (group.expansionHandle == null) {
                                        +(if (isGroupExpanded(expansionKey)) "▾" else "▸")
                                    } else {
                                        group.expansionHandle.invoke(this)
                                    }
                                }
                                if (group.expansionHandle == null) {
                                    groupExpansionHandles[expansionKey] = handle.element
                                }
                            }
                            toggle.onClick {
                                setGroupExpanded(expansionKey, !isGroupExpanded(expansionKey))
                            }
                            toggle.onEvent {
                                keyDown { event ->
                                    val key = event.unsafeCast<KeyboardEvent>().key
                                    if (key == "Enter" || key == " ") {
                                        event.preventDefault()
                                        setGroupExpanded(expansionKey, !isGroupExpanded(expansionKey))
                                    }
                                }
                            }
                            groupExpansionControls[expansionKey] = toggle.element

                            val link = a(id = "link") {
                                element.setAttribute("href", item.href)
                                +item.label
                            }
                            links[item.key] = link
                            bindNavigationClick(link, item.key)

                            val submenuContainer = ul(id = "group-submenu") {
                                submenuId?.let { element.setAttribute("id", it) }
                                addClass("svd-navigation__submenu")
                                li(id = "content") { requireNotNull(group.content).invoke(this) }
                            }
                            submenuContainer.onEvent {
                                click { event ->
                                    val target = event.target?.unsafeCast<HTMLElement>()
                                    if (target?.closest("[data-navigation-action]") != null) {
                                        setGroupExpanded(expansionKey, false)
                                    }
                                }
                            }
                            groupSubmenus[expansionKey] = submenuContainer.element
                        }

                        updateGroupExpansion(expansionKey)
                    } else {
                        group.items.forEachIndexed { itemIndex, item ->
                            li(id = "item-$itemIndex") {
                                val link = a(id = "link") {
                                    element.setAttribute("href", item.href)
                                    +item.label
                                }
                                links[item.key] = link
                                bindNavigationClick(link, item.key)
                            }
                        }

                        group.content?.let { renderContent ->
                            li(id = "content") { renderContent(this) }
                        }
                    }
                }
            }
        }
    }

    private fun updateExpansion() {
        if (!expandable) return

        expansionButton?.setAttribute("aria-expanded", isExpanded.toString())
        expansionHandle?.textContent = if (isExpanded) "▾" else "▸"
        submenu?.let { submenuElement ->
            if (isExpanded) submenuElement.removeAttribute("hidden")
            else submenuElement.setAttribute("hidden", "")
        }
    }

    private fun updateGroupExpansion(expansionKey: String) {
        val expanded = isGroupExpanded(expansionKey)
        groupExpansionControls[expansionKey]?.let { toggle ->
            toggle.setAttribute("aria-expanded", expanded.toString())
            toggle.setAttribute("data-expanded", expanded.toString())
        }
        groupExpansionHandles[expansionKey]?.textContent = if (expanded) "▾" else "▸"
        groupSubmenus[expansionKey]?.let { submenuElement ->
            if (expanded) submenuElement.removeAttribute("hidden")
            else submenuElement.setAttribute("hidden", "")
        }
    }

    private fun updateSelectedLinks() {
        links.forEach { (itemKey, link) ->
            if (itemKey == selectedKey) {
                link.element.setAttribute("aria-current", "page")
            } else {
                link.element.removeAttribute("aria-current")
            }
        }
    }

    private fun bindNavigationClick(link: A, key: Key) {
        link.onClick { event -> onNavigate(key, event) }
    }
}

fun <T : HTMLElement, Key : Any> Container<T>.navigation(
    groups: Collection<NavigationGroup<Key>>,
    selectedKey: Key? = null,
    ariaLabel: String = "Primary",
    id: String = "",
    onNavigate: (Key, Event) -> Unit = { _, _ -> },
    expandable: Boolean = false,
    initiallyExpanded: Boolean = true,
    expansionLabel: String = "Menu",
): Navigation<Key> {
    val navigationGroups = groups.toList()
    validateNavigation(ariaLabel, navigationGroups)
    require(!expandable || expansionLabel.isNotBlank()) { "An expandable navigation must have a non-blank expansion label" }
    val create: () -> Navigation<Key> = {
        Navigation(id, ariaLabel, expandable, initiallyExpanded, expansionLabel)
    }
    @Suppress("UNCHECKED_CAST")
    val componentType = Navigation::class as KClass<out Navigation<Key>>
    return if (id.isBlank()) {
        managedComponent<Navigation<Key>>(componentType, create) {
            renderNavigation(ariaLabel, navigationGroups, selectedKey, onNavigate)
        }
    } else {
        managedComponent<Navigation<Key>>(id, componentType, create) {
            renderNavigation(ariaLabel, navigationGroups, selectedKey, onNavigate)
        }
    }
}

/** Creates a navigation landmark with one list group containing [items]. */
fun <T : HTMLElement, Key : Any> Container<T>.navigation(
    items: List<NavigationItem<Key>>,
    selectedKey: Key? = null,
    ariaLabel: String = "Primary",
    id: String = "",
    onNavigate: (Key, Event) -> Unit = { _, _ -> },
    expandable: Boolean = false,
    initiallyExpanded: Boolean = true,
    expansionLabel: String = "Menu",
): Navigation<Key> = navigation(
    groups = listOf(NavigationGroup(items = items)),
    selectedKey = selectedKey,
    ariaLabel = ariaLabel,
    id = id,
    onNavigate = onNavigate,
    expandable = expandable,
    initiallyExpanded = initiallyExpanded,
    expansionLabel = expansionLabel,
)

private fun <Key : Any> validateNavigation(ariaLabel: String, groups: List<NavigationGroup<Key>>) {
    require(ariaLabel.isNotBlank()) { "A navigation landmark must have a non-blank accessible label" }
    require(groups.isNotEmpty()) { "A navigation component must have at least one group" }

    groups.forEach { group ->
        require(group.items.isNotEmpty() || group.content != null) {
            "A navigation group must have at least one link or custom content"
        }
        require(group.ariaLabel == null || group.ariaLabel.isNotBlank()) {
            "A navigation group accessible label must not be blank"
        }
        require(group.className.isBlank() || group.className.none(Char::isWhitespace)) {
            "A navigation group class name must be a single CSS class"
        }
        require(!group.expandable || !group.expansionKey.isNullOrBlank()) {
            "An expandable navigation group must have a non-blank expansion key"
        }
        require(!group.expandable || group.items.size == 1) {
            "An expandable navigation group must contain exactly one navigation item"
        }
        require(!group.expandable || group.content != null) {
            "An expandable navigation group must have submenu content"
        }
        require(!group.expandable || !group.expansionLabel.isNullOrBlank()) {
            "An expandable navigation group must have a non-blank expansion label"
        }
    }

    val expansionKeys = groups.filter { it.expandable }.mapNotNull { it.expansionKey }
    require(expansionKeys.distinct().size == expansionKeys.size) {
        "Expandable navigation group keys must be unique"
    }

    val items = groups.flatMap { it.items }
    require(items.isNotEmpty() || groups.any { it.content != null }) {
        "A navigation component must have at least one link or custom content"
    }
    require(items.map { it.key }.distinct().size == items.size) { "Navigation item keys must be unique" }
    require(items.all { it.label.isNotBlank() }) { "Navigation item labels must not be blank" }
    require(items.all { it.href.isNotBlank() }) { "Navigation item hrefs must not be blank" }
}