package svd.ui.html.containers

import svd.ui.html.getChildId
import web.dom.Node
import web.dom.document

internal sealed class ManagedRenderEntry(open val key: String) {
    data class Child(override val key: String) : ManagedRenderEntry(key)
    data class Text(override val key: String) : ManagedRenderEntry(key)
}

internal fun Container<*>.renderManagedChildren(block: () -> Unit) {
    val previousKeys = activeRenderKeys
    val previousEntries = activeRenderEntries
    val previousRenderChildIdCounter = renderChildIdCounter
    val previousRenderTextNodeCounter = renderTextNodeCounter
    val keys = mutableListOf<String>()
    val entries = mutableListOf<ManagedRenderEntry>()
    activeRenderKeys = keys
    activeRenderEntries = entries
    renderChildIdCounter = 0
    renderTextNodeCounter = 0
    var succeeded = false
    try {
        block()
        succeeded = true
    } finally {
        activeRenderKeys = previousKeys
        activeRenderEntries = previousEntries
        renderChildIdCounter = previousRenderChildIdCounter
        renderTextNodeCounter = previousRenderTextNodeCounter
        if (succeeded) {
            if (previousKeys != null) {
                previousKeys.addAll(keys)
                previousEntries?.addAll(entries)
            } else {
                val pass = activeBindingPassForDescendants()
                if (pass == null) reconcileManagedEntries(entries)
                else pass.onCommit { reconcileManagedEntries(entries) }
            }
        }
    }
}

fun Container<*>.renderBindingPass(block: () -> Unit) {
    if (isDisposed) return
    val scope = lifecycleOrCreate().bindingScope(this)
    val pass = scope.beginPass()
    var succeeded = false
    try {
        scope.withPass(pass) {
            renderManagedChildren(block)
        }
        succeeded = true
    } finally {
        pass.renderFinished(succeeded)
    }
}

private fun Container<*>.reconcileManagedEntries(entries: List<ManagedRenderEntry>) {
    val state = lifecycle
    val childKeys = entries.filterIsInstance<ManagedRenderEntry.Child>().map { it.key }
    val textKeys = entries.filterIsInstance<ManagedRenderEntry.Text>().map { it.key }
    val removed = state?.removeKeyedChildrenExcept(childKeys.toSet()).orEmpty()
    removed.forEach { (_, managed) ->
        if (managed.container.element.parentNode == element) element.removeChild(managed.container.element)
        managed.container.dispose()
    }
    val removedTextNodes = state?.removeRenderedTextNodesExcept(textKeys.toSet()).orEmpty()
    removedTextNodes.forEach { (_, textNode) ->
        if (textNode.parentNode == element) element.removeChild(textNode)
    }

    if (entries.isEmpty()) {
        keyedRenderAnchor?.let { anchor ->
            if (anchor.parentNode == element) element.removeChild(anchor)
        }
        keyedRenderAnchor = null
    } else {
        val anchor = ensureKeyedRenderAnchor()
        entries.forEach { entry ->
            val node = when (entry) {
                is ManagedRenderEntry.Child -> state?.child(entry.key)?.element
                is ManagedRenderEntry.Text -> state?.renderedTextNode(entry.key)
            } ?: return@forEach
            element.insertBefore(node, anchor)
        }
    }
    state?.let(::releaseLifecycleIfEmpty)
}

internal fun Container<*>.ensureKeyedRenderAnchor(): Node = keyedRenderAnchor
    ?.takeIf { it.parentNode == element }
    ?: document.createComment("managed children").also {
        element.appendChild(it)
        keyedRenderAnchor = it
    }

internal fun Container<*>.clearManagedContentInternal() {
    lifecycle?.clearContent()
    val children = lifecycle?.removeManagedChildren().orEmpty()
    children.forEach { (_, managed) -> managed.container.dispose() }
    val textNodes = lifecycle?.removeRenderedTextNodes().orEmpty()
    textNodes.forEach { (_, textNode) ->
        if (textNode.parentNode == element) element.removeChild(textNode)
    }
    keyedRenderAnchor?.let { anchor ->
        if (anchor.parentNode == element) element.removeChild(anchor)
    }
    keyedRenderAnchor = null
    lifecycle?.let(::releaseLifecycleIfEmpty)
}

internal fun Container<*>.reorderManagedChildren(orderedChildren: List<Container<*>>) {
    val currentLifecycle = lifecycle
    val orderedIds = orderedChildren.map { child ->
        val id = requireNotNull(child.element.getChildId()) { "A reordered child must have a managed child ID" }
        require(currentLifecycle?.child(id) === child) { "A reordered child must be managed by this container" }
        id
    }
    val orderedSet = orderedIds.toSet()
    val attachedChildren = currentLifecycle?.attachedChildIds(element).orEmpty()
    require(
        orderedSet.size == orderedIds.size &&
            orderedSet == attachedChildren
    ) { "Reordering requires every attached managed child exactly once" }

    orderedIds.forEach { id ->
        val child = checkNotNull(currentLifecycle?.child(id))
        element.append(child.element)
    }
}