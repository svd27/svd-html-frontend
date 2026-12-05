package svd.ui.html.containers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import web.dom.Node
import web.dom.document

private var nextBindingRegionId = 0

/** Renders each value emission as independently reconciled content in this container. */
fun <C : Container<*>, E> C.bindContent(
    values: Flow<E>,
    role: Any = values,
    renderContent: C.(E) -> Unit
) {
    if (isDisposed) return
    val registrationScope = nearestBindingScopeOrCreate()
    val region = BindingRegion(this)
    activeRenderEntries?.add(ManagedRenderEntry.Region(region))
    registerBinding(
        role = role,
        create = { scope ->
            RegionValueBinding(this, scope, values, region, registrationScope, role, renderContent).also { it.start() }
        },
        refresh = { binding ->
            @Suppress("UNCHECKED_CAST")
            (binding as RegionValueBinding<C, E>).refresh(renderContent, region)
        },
        onAbandoned = region::dispose
    )
}

/**
 * @deprecated Use [bindContent] instead.
 */
@Deprecated(
    message = "Use bindContent instead.",
    replaceWith = ReplaceWith("bindContent(values, role, applyValue)")
)
fun <C : Container<*>, E> C.bindValuesInRegion(
    values: Flow<E>,
    role: Any = values,
    applyValue: C.(E) -> Unit
) = bindContent(values, role, applyValue)

/**
 * Creates a role for an adapter binding that is re-declared during rendering. The role is stable for its render
 * position and distinct from other region bindings in the same pass; outside a render pass, [fallbackRole] is used.
 */
fun Container<*>.bindingRoleForRender(key: Any, fallbackRole: Any): Any {
    val renderIndex = activeRenderEntries?.count { it is ManagedRenderEntry.Region } ?: return fallbackRole
    return RenderedRegionRole(key, renderIndex)
}

private data class RenderedRegionRole(val key: Any, val index: Int)

internal class BindingRegion(private val owner: Container<*>) {
    val keyPrefix = "$renderRegionIdPrefix${nextBindingRegionId++}:"
    val bindingScope = BindingScope(owner)

    private val startAnchor: Node = document.createComment("binding region start")
    private val endAnchor: Node = document.createComment("binding region end")
    private val childRegions = mutableSetOf<BindingRegion>()
    private val parentRegion = owner.activeBindingRegion
    private var bindingDisposer: (() -> Unit)? = null
    private var disposed = false

    init {
        owner.bindingRegions.add(this)
        parentRegion?.childRegions?.add(this)
        attachAnchors()
    }

    fun childKey(key: String): String = "$keyPrefix$key"

    fun textKey(index: Int): String = "$keyPrefix$renderTextIdPrefix$index"

    fun setBindingDisposer(disposer: () -> Unit) {
        bindingDisposer = disposer
    }

    fun moveBefore(other: BindingRegion) {
        if (this === other || other.disposed) return
        other.ensureEndAnchor()
        moveBefore(other.startAnchor)
    }

    internal val firstNode: Node
        get() = startAnchor

    fun moveBefore(anchor: Node) {
        if (disposed || anchor.parentNode != owner.element) return
        if (endAnchor.parentNode == owner.element && endAnchor.nextSibling === anchor) return
        attachAnchors()
        val nodes = mutableListOf<Node>()
        var node: Node? = startAnchor
        while (node != null) {
            nodes.add(node)
            if (node === endAnchor) break
            node = node.nextSibling
        }
        nodes.forEach { owner.element.insertBefore(it, anchor) }
    }

    fun ensureEndAnchor(): Node {
        if (disposed) return endAnchor
        attachAnchors()
        return endAnchor
    }

    fun renderBindingPass(block: () -> Unit) {
        if (disposed || owner.isDisposed) return
        attachAnchors()
        val pass = bindingScope.beginPass()
        var succeeded = false
        try {
            bindingScope.withPass(pass) {
                owner.renderManagedChildren(this, block)
            }
            succeeded = true
        } finally {
            pass.renderFinished(succeeded)
        }
    }

    fun clearManagedContent() {
        if (disposed) return
        childRegions.toList().forEach { it.dispose() }
        removeManagedChildrenAndText()
        removeNodesBetweenAnchors()
    }

    fun setText(text: String) {
        clearManagedContent()
        owner.element.insertBefore(document.createTextNode(text), ensureEndAnchor())
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        bindingDisposer?.invoke()
        bindingDisposer = null
        bindingScope.dispose()
        childRegions.toList().forEach { it.dispose() }
        removeManagedChildrenAndText()
        removeNodesBetweenAnchors()
        if (startAnchor.parentNode == owner.element) owner.element.removeChild(startAnchor)
        if (endAnchor.parentNode == owner.element) owner.element.removeChild(endAnchor)
        owner.bindingRegions.remove(this)
        parentRegion?.childRegions?.remove(this)
        owner.lifecycle?.let { owner.releaseLifecycleIfEmpty(it) }
    }

    private fun attachAnchors() {
        if (startAnchor.parentNode == owner.element && endAnchor.parentNode == owner.element) return

        val enclosingRegion = owner.activeBindingRegion?.takeIf { it !== this }
        val insertionAnchor = when {
            enclosingRegion != null -> enclosingRegion.ensureEndAnchor()
            owner.activeRenderEntries != null -> owner.keyedRenderAnchor?.takeIf { it.parentNode == owner.element }
            else -> null
        }

        if (startAnchor.parentNode == owner.element) owner.element.removeChild(startAnchor)
        if (endAnchor.parentNode == owner.element) owner.element.removeChild(endAnchor)
        if (insertionAnchor == null) {
            owner.element.appendChild(startAnchor)
            owner.element.appendChild(endAnchor)
        } else {
            owner.element.insertBefore(startAnchor, insertionAnchor)
            owner.element.insertBefore(endAnchor, insertionAnchor)
        }
    }

    private fun removeManagedChildrenAndText() {
        val state = owner.lifecycle
        val removedChildren = state?.removeKeyedChildrenExcept(emptySet(), keyPrefix).orEmpty()
        removedChildren.forEach { (_, managed) ->
            if (managed.container.element.parentNode == owner.element) {
                owner.element.removeChild(managed.container.element)
            }
            managed.container.dispose()
        }
        val removedTextNodes = state?.removeRenderedTextNodesExcept(emptySet(), keyPrefix).orEmpty()
        removedTextNodes.forEach { (_, textNode) ->
            if (textNode.parentNode == owner.element) owner.element.removeChild(textNode)
        }
    }

    private fun removeNodesBetweenAnchors() {
        if (startAnchor.parentNode != owner.element || endAnchor.parentNode != owner.element) return
        var node = startAnchor.nextSibling
        while (node != null && node !== endAnchor) {
            val next = node.nextSibling
            owner.element.removeChild(node)
            node = next
        }
    }
}

private class RegionValueBinding<C : Container<*>, E>(
    private val container: C,
    private val scope: CoroutineScope,
    private val values: Flow<E>,
    private val region: BindingRegion,
    private val registrationScope: BindingScope,
    private val role: Any,
    applyValue: C.(E) -> Unit
) : BindingHandle {
    var applyValue: C.(E) -> Unit = applyValue
    private var latestValue: LatestRegionValue<E>? = null
    private var job: Job? = null
    private var removeContentDisposer: (() -> Unit)? = null
    private var disposed = false

    init {
        region.setBindingDisposer(::dispose)
    }

    fun start() {
        removeContentDisposer = container.addContentDisposer(::dispose)
        if (removeContentDisposer == null) return
        job = scope.launch {
            values.collect { value ->
                latestValue = LatestRegionValue(value)
                render(value)
            }
        }
    }

    fun refresh(applyValue: C.(E) -> Unit, position: BindingRegion) {
        this.applyValue = applyValue
        region.moveBefore(position)
        latestValue?.let { latest -> render(latest.value) }
    }

    private fun render(value: E) {
        region.renderBindingPass { container.applyValue(value) }
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        latestValue = null
        job?.cancel()
        job = null
        region.dispose()
        removeContentDisposer?.invoke()
        removeContentDisposer = null
        registrationScope.removeBinding(container, role, this)
    }
}

private class LatestRegionValue<E>(val value: E)