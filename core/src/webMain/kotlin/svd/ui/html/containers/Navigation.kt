package svd.ui.html.containers

import svd.ui.html.Tag
import web.events.Event
import web.events.addEventListener
import web.events.removeEventListener
import web.html.HTMLElement

data class NavigationItem<Key : Any>(
    val key: Key,
    val label: String,
    val href: String,
)

/**
 * A list within a [Navigation] landmark. Custom [content] is rendered inside its own list item,
 * allowing controls that are not navigation links to share the navigation layout.
 */
data class NavigationGroup<Key : Any>(
    val items: List<NavigationItem<Key>> = emptyList(),
    val ariaLabel: String? = null,
    val className: String = "",
    val content: (Li.() -> Unit)? = null,
)

class Navigation<Key : Any> internal constructor(id: String, ariaLabel: String) : Container<HTMLElement>(Tag.Nav, id) {
    private val links = mutableMapOf<Key, A>()
    private var selectedKeySet = false
    private var configuredAriaLabel = ariaLabel
    private var configuredOnNavigate: (Key, Event) -> Unit = { _, _ -> }
    private var customOnNavigate: ((Key, Event) -> Unit)? = null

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

        render {
            groups.forEachIndexed { groupIndex, group ->
                ul(id = "group-$groupIndex") {
                    addClass("svd-navigation__group")
                    if (group.className.isNotBlank()) addClass(group.className)
                    group.ariaLabel?.let { element.setAttribute("aria-label", it) }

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

        if (!selectedKeySet) this.selectedKey = selectedKey
        updateSelectedLinks()
    }

    fun select(key: Key?) {
        selectedKey = key
        selectedKeySet = true
        updateSelectedLinks()
    }

    /** Replaces the navigation groups while preserving their managed lifecycle and click bindings. */
    fun update(groups: Collection<NavigationGroup<Key>>, selectedKey: Key? = this.selectedKey) {
        renderNavigation(configuredAriaLabel, groups.toList(), selectedKey, configuredOnNavigate)
        select(selectedKey)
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
        link.registerBinding(
            role = NavigationClickBindingRole,
            create = {
                NavigationClickBinding(link, key) { itemKey, event -> onNavigate(itemKey, event) }
            },
            refresh = { binding ->
                @Suppress("UNCHECKED_CAST")
                (binding as NavigationClickBinding<Key>).refresh(key) { itemKey, event -> onNavigate(itemKey, event) }
            },
        )
    }
}

private object NavigationClickBindingRole

private class NavigationClickBinding<Key : Any>(
    private val link: A,
    private var key: Key,
    handler: (Key, Event) -> Unit,
) : BindingHandle {
    private var handler = handler
    private val listener: (Event) -> Unit = { event -> this.handler(key, event) }

    init {
        link.element.addEventListener(clickEventType, listener)
    }

    fun refresh(key: Key, handler: (Key, Event) -> Unit) {
        this.key = key
        this.handler = handler
    }

    override fun dispose() {
        link.element.removeEventListener(clickEventType, listener)
    }
}

fun <T : HTMLElement, Key : Any> Container<T>.navigation(
    groups: Collection<NavigationGroup<Key>>,
    selectedKey: Key? = null,
    ariaLabel: String = "Primary",
    id: String = "",
    onNavigate: (Key, Event) -> Unit = { _, _ -> },
): Navigation<Key> {
    val navigationGroups = groups.toList()
    validateNavigation(ariaLabel, navigationGroups)
    return add(Navigation(id, ariaLabel)) {
        renderNavigation(ariaLabel, navigationGroups, selectedKey, onNavigate)
    }
}

/** Creates a navigation landmark with one list group containing [items]. */
fun <T : HTMLElement, Key : Any> Container<T>.navigation(
    items: List<NavigationItem<Key>>,
    selectedKey: Key? = null,
    ariaLabel: String = "Primary",
    id: String = "",
    onNavigate: (Key, Event) -> Unit = { _, _ -> },
): Navigation<Key> = navigation(
    groups = listOf(NavigationGroup(items = items)),
    selectedKey = selectedKey,
    ariaLabel = ariaLabel,
    id = id,
    onNavigate = onNavigate,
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
    }

    val items = groups.flatMap { it.items }
    require(items.isNotEmpty() || groups.any { it.content != null }) {
        "A navigation component must have at least one link or custom content"
    }
    require(items.map { it.key }.distinct().size == items.size) { "Navigation item keys must be unique" }
    require(items.all { it.label.isNotBlank() }) { "Navigation item labels must not be blank" }
    require(items.all { it.href.isNotBlank() }) { "Navigation item hrefs must not be blank" }
}