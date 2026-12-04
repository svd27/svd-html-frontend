package svd.ui.html.containers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import web.dom.Node
import web.dom.document

fun <T, K, C : Container<*>> Container<*>.bindItems(
    items: Flow<Collection<T>>,
    key: (T) -> K,
    wrap: (T) -> C,
    renderItem: C.(T) -> Unit
) {
    val region = activeBindingRegion
    registerBinding(
        role = items,
        create = { scope -> ItemsRegion(this, scope, items, key, wrap, renderItem, region).also { it.start() } },
        refresh = {
            error(
                "bindItems is already installed on this container with this flow. " +
                    "Collection bindings install once per container; do not re-install them from a re-run render block."
            )
        }
    )
}

private class ItemsRegion<T, K, C : Container<*>>(
    private val container: Container<*>,
    private val scope: CoroutineScope,
    private val items: Flow<Collection<T>>,
    private val key: (T) -> K,
    private val wrap: (T) -> C,
    private val renderItem: C.(T) -> Unit,
    private val region: BindingRegion?
) : BindingHandle {
    private val anchor: Node = document.createComment("bindItems")
    private val renderedItems = linkedMapOf<K, C>()
    private var collectionJob: Job? = null
    private var disposed = false

    fun start() {
        val regionEnd = region?.ensureEndAnchor()
        if (regionEnd == null) container.element.appendChild(anchor)
        else container.element.insertBefore(anchor, regionEnd)
        if (container.addContentDisposer(::dispose) == null) return
        collectionJob = scope.launch {
            items.collect(::renderItems)
        }
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        collectionJob?.cancel()
        collectionJob = null
        renderedItems.values.toList().forEach(container::removeManagedChild)
        renderedItems.clear()
        if (anchor.parentNode == container.element) container.element.removeChild(anchor)
    }

    private fun renderItems(collection: Collection<T>) {
        val keyedItems = collection.map { item -> key(item) to item }
        val keys = keyedItems.map { it.first }
        require(keys.toSet().size == keys.size) { "Collection item keys must be unique" }

        val retainedKeys = keys.toSet()
        renderedItems.keys.toList().filterNot(retainedKeys::contains).forEach { removedKey ->
            renderedItems.remove(removedKey)?.let(container::removeManagedChild)
        }

        keyedItems.forEach { (itemKey, item) ->
            val existingContainer = renderedItems[itemKey]
            val itemContainer = existingContainer ?: wrap(item).also { newContainer ->
                renderedItems[itemKey] = newContainer
                container.addBefore(newContainer, anchor, region) {
                    newContainer.renderBindingPass { renderItem(newContainer, item) }
                }
            }
            if (existingContainer != null) {
                itemContainer.renderBindingPass { renderItem(itemContainer, item) }
            }
        }

        keyedItems.forEach { (itemKey, _) ->
            renderedItems[itemKey]?.let { container.element.insertBefore(it.element, anchor) }
        }
    }
}
