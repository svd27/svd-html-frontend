package svd.ui.html.containers

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import web.dom.Node
import web.dom.document

fun <T, K, C : Container<*>> Container<*>.bindItems(
    items: Flow<Collection<T>>,
    key: (T) -> K,
    wrap: () -> C,
    renderItem: C.(T) -> Unit
) {
    val anchor: Node = document.createComment("bindItems")
    element.appendChild(anchor)

    val renderedItems = linkedMapOf<K, C>()
    var collectionJob: Job? = null
    var disposed = false

    fun disposeRegion() {
        if (disposed) return
        disposed = true
        collectionJob?.cancel()
        renderedItems.values.toList().forEach(::removeManagedChild)
        renderedItems.clear()
        if (anchor.parentNode == element) element.removeChild(anchor)
    }

    if (addContentDisposer(::disposeRegion) == null) return

    collectionJob = launchBinding {
        items.collect { collection ->
            val keyedItems = collection.map { item -> key(item) to item }
            val keys = keyedItems.map { it.first }
            require(keys.toSet().size == keys.size) { "Collection item keys must be unique" }

            val retainedKeys = keys.toSet()
            renderedItems.keys.toList().filterNot(retainedKeys::contains).forEach { removedKey ->
                renderedItems.remove(removedKey)?.let(::removeManagedChild)
            }

            keyedItems.forEach { (itemKey, item) ->
                val existingContainer = renderedItems[itemKey]
                val container = existingContainer ?: wrap().also { newContainer ->
                    renderedItems[itemKey] = newContainer
                    addBefore(newContainer, anchor) {
                        newContainer.render { renderItem(newContainer, item) }
                    }
                }
                if (existingContainer != null) {
                    container.render { renderItem(container, item) }
                }
            }

            keyedItems.forEach { (itemKey, _) ->
                renderedItems[itemKey]?.let { element.insertBefore(it.element, anchor) }
            }
        }
    }
}