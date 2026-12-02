package svd.ui.html.containers

import svd.ui.html.getChildId
import web.dom.Node
import web.dom.document

internal fun Container<*>.renderManagedChildren(block: () -> Unit) {
    val previousKeys = activeRenderKeys
    val previousRenderChildIdCounter = renderChildIdCounter
    val keys = mutableListOf<String>()
    activeRenderKeys = keys
    renderChildIdCounter = 0
    var succeeded = false
    try {
        block()
        succeeded = true
    } finally {
        activeRenderKeys = previousKeys
        renderChildIdCounter = previousRenderChildIdCounter
        if (succeeded) {
            if (previousKeys != null) {
                previousKeys.addAll(keys)
            } else {
                val pass = activeBindingPassForDescendants()
                if (pass == null) reconcileKeyedChildren(keys)
                else pass.onCommit { reconcileKeyedChildren(keys) }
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

private fun Container<*>.reconcileKeyedChildren(keys: List<String>) {
    val state = lifecycle
    val removed = state?.removeKeyedChildrenExcept(keys.toSet()).orEmpty()
    removed.forEach { (_, managed) ->
        if (managed.container.element.parentNode == element) element.removeChild(managed.container.element)
        managed.container.dispose()
    }

    if (keys.isEmpty()) {
        keyedRenderAnchor?.let { anchor ->
            if (anchor.parentNode == element) element.removeChild(anchor)
        }
        keyedRenderAnchor = null
    } else {
        val anchor = ensureKeyedRenderAnchor()
        keys.forEach { key ->
            val child = state?.child(key) ?: return@forEach
            element.insertBefore(child.element, anchor)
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