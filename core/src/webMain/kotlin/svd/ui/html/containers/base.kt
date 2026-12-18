@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import js.array.iterator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import svd.ui.html.*
import web.dom.Node
import web.dom.document
import web.events.Event
import web.events.EventType
import web.events.addEventListener
import web.events.removeEventListener
import web.html.HTMLElement
import web.mutation.MutationObserver
import kotlin.reflect.KClass

/** Base wrapper for a DOM node; [Container] adds HTML-specific managed content and lifecycle behavior. */
open class NodeWrapper(val node: Node)

enum class AddPolicy {
    APPEND,
    REMOVE
}


open class Container<T : HTMLElement> internal constructor(tag: Tag<T>, id: String) : NodeWrapper(tag.create()) {
    @Suppress("UNCHECKED_CAST")
    val  element : T = super.node as T

    val id: String
        get() = element.getChildId().orEmpty()
    var addPolicy: AddPolicy = AddPolicy.APPEND
    private var nextChildId = 0
    internal var renderChildIdCounter = 0
    internal var renderTextNodeCounter = 0
    internal var lifecycle: ContainerLifecycle? = null
    private var disposed = false
    internal var managedParent: Container<*>? = null
    internal var activeBindingRegion: BindingRegion? = null
    internal val bindingRegions = mutableSetOf<BindingRegion>()
    internal var activeRenderKeys: MutableList<String>? = null
    internal var activeRenderEntries: MutableList<ManagedRenderEntry>? = null
    internal var keyedRenderAnchor: Node? = null
    internal val isDisposed: Boolean
        get() = disposed
    protected val observer = MutationObserver { arr, _ ->
        val removedNodes = mutableSetOf<HTMLElement>()
        for (element1 in arr) {
            element1.let { mutationRecord ->
                mutationRecord.addedNodes.forEach { node ->
                    if (node is HTMLElement) {
                        node.getManagedChildKey()?.let { lifecycle?.initializeChild(it, node) }
                    }
                }
                mutationRecord.removedNodes.forEach { node ->
                    if (node is HTMLElement) {
                        removedNodes.add(node)
                    }
                }
            }
        }
        removedNodes.forEach { node ->
            if (node.parentNode != element) {
                node.getManagedChildKey()?.let { lifecycle?.disposeChild(it, node) }
            }
        }
    }

    init {
        if (id.isNotBlank()) {
            require(!isReservedChildId(id)) {
                "Managed child IDs using reserved internal prefixes are not allowed"
            }
            element.addChildId(id)
        }
        observer.observe(this@Container.element, mutationObserverInit(childList = true))
    }

    /** Appends text at this point in the DSL and reconciles it by render position in managed render blocks. */
    operator fun String.unaryPlus() {
        val renderEntries = activeRenderEntries
        if (renderEntries == null) {
            element.appendChild(document.createTextNode(this))
            return
        }

        val textNodeId = activeBindingRegion?.textKey(renderTextNodeCounter++)
            ?: "$renderTextIdPrefix${renderTextNodeCounter++}"
        require(renderEntries.none { it.key == textNodeId }) {
            "A rendered text node with ID $textNodeId was rendered more than once"
        }
        val state = lifecycleOrCreate()
        val textNode = state.renderedTextNode(textNodeId)
            ?: document.createTextNode(this).also { state.addRenderedTextNode(textNodeId, it) }
        if (textNode.textContent != this) textNode.textContent = this
        renderEntries.add(ManagedRenderEntry.Text(textNodeId))
        if (textNode.parentNode != element) element.insertBefore(textNode, ensureKeyedRenderAnchor())
    }

    private fun prepareForAdd() {
        if (addPolicy == AddPolicy.REMOVE) {
            val region = activeBindingRegion
            if (region == null) {
                clearManagedContentInternal()
                element.textContent = ""
            } else {
                region.clearManagedContent()
            }
        }
    }

    internal fun <T : Container<*>> add(child: T, init: T.() -> Unit): T {
        val childId = child.id
        val lookupKey = childId.takeIf { it.isNotBlank() }
            ?.let { activeBindingRegion?.childKey(it) ?: it }
        val existing = lookupKey?.let { lifecycle?.child(it) }
        if (existing != null && existing !== child) {
            check(child.element.parentNode == null) { "A container with a duplicate managed ID must not already be attached" }
            child.dispose()
        }
        return add(childId, child::class, { child }, init)
    }

    internal fun <C : Container<*>> add(
        id: String,
        containerType: KClass<out C>,
        create: () -> C,
        init: C.() -> Unit,
    ): C = add(id, containerType, create, renderOnReuse = true, init = init)

    internal fun <C : Container<*>> add(
        id: String,
        containerType: KClass<out C>,
        create: () -> C,
        renderOnReuse: Boolean,
        init: C.() -> Unit,
        imperativeManaged: Boolean = false,
    ): C {
        val explicitKey = id.takeIf { it.isNotBlank() }
        val renderKeys = activeRenderKeys
        val renderKey = when {
            explicitKey != null -> {
                require(!isReservedChildId(explicitKey)) {
                    "Managed child IDs using reserved internal prefixes are not allowed"
                }
                explicitKey
            }
            renderKeys != null -> "$renderChildIdPrefix${renderChildIdCounter++}"
            else -> null
        }
        val key = renderKey?.let { activeBindingRegion?.childKey(it) ?: it }
        if (key != null) {
            if (renderKeys != null) {
                require(key !in renderKeys) { "A managed child with key $key was rendered more than once" }
                renderKeys.add(key)
                activeRenderEntries?.add(ManagedRenderEntry.Child(key))
            }
            lifecycle?.child(key)?.let { existing ->
                check(lifecycle?.isImperativeManaged(key) != true) {
                    "A managed child with key $key is owned by a custom container"
                }
                check(lifecycle?.isCollectionManaged(key) != true) {
                    "A managed child with key $key is owned by a collection binding"
                }
                if (existing::class == containerType) {
                    @Suppress("UNCHECKED_CAST")
                    val reused = existing as C
                    if (renderOnReuse) reused.render { reused.init() }
                    return reused
                }
                if (explicitKey != null) {
                    error("A managed child with key $key has a different type")
                }
                removeManagedChild(existing)
            }
        }

        if (!imperativeManaged) prepareForAdd()
        val child = create()
        val childId = key ?: "$generatedChildIdPrefix${nextChildId++}"
        child.element.addChildId(explicitKey ?: renderKey ?: childId)
        child.element.addManagedChildKey(childId)
        val state = lifecycleOrCreate()
        val initialize = when {
            key == null -> { { child.init() } }
            renderOnReuse -> { { child.render { child.init() } } }
            else -> { { child.init() } }
        }
        state.addChild(childId, child, initialize, imperativeManaged = imperativeManaged)
        child.managedParent = this
        val anchor = if (renderKeys != null) ensureKeyedRenderAnchor() else null
        if (anchor == null) element.append(child.element) else element.insertBefore(child.element, anchor)
        if (key != null) state.initializeChild(childId, child.element)
        return child
    }

    internal fun imperativeChild(id: String): Container<*>? {
        val currentLifecycle = lifecycle ?: return null
        return currentLifecycle.child(id)?.takeIf { currentLifecycle.isImperativeManaged(id) }
    }

    internal fun <C : Container<*>> addImperativeChild(
        id: String,
        child: C,
        allowDuringRender: Boolean = false,
    ): C {
        require(id.isNotBlank()) { "Managed child IDs must not be blank" }
        require(!isReservedChildId(id)) { "Managed child IDs using reserved internal prefixes are not allowed" }
        check(!isDisposed) { "A disposed container cannot own children" }
        if (!allowDuringRender) {
            check(activeRenderKeys == null) { "Custom container children cannot be added during a render pass" }
        }
        check(!child.isDisposed && child.managedParent == null && child.element.parentNode == null) {
            "A custom container child must be a fresh, detached container"
        }
        check(lifecycle?.child(id) == null) { "A managed child with key $id already exists" }

        return add(
            id = id,
            containerType = child::class,
            create = { child },
            renderOnReuse = false,
            init = {},
            imperativeManaged = true,
        )
    }

    internal fun removeImperativeChild(id: String): Boolean {
        check(activeRenderKeys == null) { "Custom container children cannot be removed during a render pass" }
        if (lifecycle?.isImperativeManaged(id) != true) return false
        val child = lifecycle?.child(id) ?: return false
        removeManagedChild(child)
        return true
    }

    internal fun addBefore(
        child: Container<*>,
        anchor: Node,
        region: BindingRegion? = null,
        init: () -> Unit
    ) {
        check(anchor.parentNode == element) { "The collection anchor is no longer attached to its container" }
        check(child.element.parentNode == null) {
            "A collection wrapper must not already be attached; wrap must create a new detached container " +
                "(for example TableRow(id)) instead of adding one to the parent"
        }
        val requestedId = child.id.takeIf { it.isNotBlank() }
        if (requestedId != null) {
            require(!isReservedChildId(requestedId)) {
                "Managed child IDs using reserved internal prefixes are not allowed"
            }
        }
        val id = requestedId?.let { region?.childKey(it) ?: it }
            ?: "$generatedChildIdPrefix${nextChildId++}"
        if (lifecycle?.child(id) != null) {
            child.dispose()
            error("A managed child with ID $id already exists")
        }
        child.element.addChildId(requestedId ?: id)
        child.element.addManagedChildKey(id)
        val state = lifecycleOrCreate()
        state.addChild(id, child, init, collectionManaged = true)
        child.managedParent = this
        element.insertBefore(child.element, anchor)
        state.initializeChild(id, child.element)
    }

    internal fun removeManagedChild(child: Container<*>) {
        val id = child.element.getManagedChildKey() ?: return
        if (child.element.parentNode == element) element.removeChild(child.element)
        lifecycle?.disposeChild(id, child.element)
        lifecycle?.let(::releaseLifecycleIfEmpty)
    }

    internal fun addContentDisposer(disposer: () -> Unit): (() -> Unit)? {
        if (disposed) {
            disposer()
            return null
        }
        val state = lifecycleOrCreate()
        state.addContentDisposer(disposer)
        return {
            state.removeContentDisposer(disposer)
            releaseLifecycleIfEmpty(state)
        }
    }

    fun render(block: () -> Unit) = renderManagedChildren(block)

    fun reorderChildren(orderedChildren: List<Container<*>>) = reorderManagedChildren(orderedChildren)

    /**
     * Replaces all content in this container (or the active `bindContent` region) with a single plain text node.
     *
     * **Warning — destructive to child containers and bindings:** calling `setText` immediately disposes every
     * managed child container, nested `bindContent` region, and event/value binding owned by this container or
     * region. It is intended for plain-text targets such as `bindContent(status) { setText(it) }` or labels.
     *
     * Do **not** call `setText("")` at the start of a render block to "clear before rebuilding". Managed render
     * passes (`render`, `renderBindingPass`, and `bindContent`) already remove children omitted from the new pass,
     * while a preceding `setText("")` defeats keyed child reuse and needlessly tears down form controls and
     * listeners. To update form values from state, prefer the two-way `bindValue` bindings on value controls.
     */
    fun setText(text: String) {
        val region = activeBindingRegion
        if (region == null) {
            clearManagedContentInternal()
            element.textContent = text
        } else {
            region.setText(text)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun <E : Event> eventFlow(type: EventType<E>): Flow<E> = mappedEventFlow(type) { it }

    protected fun <E : Event, U> mappedEventFlow(type: EventType<E>, transform: Container<T>.(E) -> U): Flow<U> =
        containerMappedEventFlow(type, transform)

    private fun registerEventDisposer(disposer: () -> Unit): (() -> Unit)? {
        if (disposed) {
            disposer()
            return null
        }
        val state = lifecycleOrCreate()
        state.addEventDisposer(disposer)
        return {
            state.removeEventDisposer(disposer)
            releaseLifecycleIfEmpty(state)
        }
    }

    internal fun <E : Event> addEventListener(type: EventType<E>, listener: (E) -> Unit) {
        registerBinding(
            role = type,
            create = { ElementListenerBinding(element, type, listener) },
            refresh = { binding ->
                @Suppress("UNCHECKED_CAST")
                (binding as ElementListenerBinding<E>).listener = listener
            }
        )
    }

    internal fun addLifecycleDisposer(disposer: () -> Unit): (() -> Unit)? = registerEventDisposer(disposer)

    internal fun launchEventHandler(start: CoroutineStart = CoroutineStart.DEFAULT, block: suspend () -> Unit) {
        if (disposed) return
        val job = element.nearestCoroutineScope().launch(start = start) { block() }
        trackJob(job)
    }

    internal fun provideCoroutineScope(parentScope: CoroutineScope) {
        element.provideComponentScope(parentScope)
    }

    internal fun nearestBindingScopeOrCreate(): BindingScope {
        var current: Container<*>? = this
        while (current != null) {
            current.activeBindingRegion?.let { return it.bindingScope }
            current.lifecycle?.existingBindingScope()?.let { return it }
            current = current.managedParent
        }
        return lifecycleOrCreate().bindingScope(this)
    }

    internal fun activeBindingPassForDescendants(): BindingPass? {
        var current: Container<*>? = this
        while (current != null) {
            current.activeBindingRegion?.let { return it.bindingScope.activePass }
            current.lifecycle?.existingBindingScope()?.let { return it.activePass }
            current = current.managedParent
        }
        return null
    }

    fun <E> bindValues(values: Flow<E>, role: Any = values, applyValue: Container<T>.(E) -> Unit) {
        registerBinding(
            role = role,
            create = { scope -> ValueBindingHandle(this, scope, values, applyValue) },
            refresh = { handle ->
                @Suppress("UNCHECKED_CAST")
                (handle as ValueBindingHandle<T, E>).applyValue = applyValue
            }
        )
    }

    internal fun dispose() {
        if (disposed) return
        disposed = true
        var bindingOwner: Container<*>? = this
        while (bindingOwner != null) {
            bindingOwner.lifecycle?.existingBindingScope()?.removeControl(this)
            bindingOwner.bindingRegions.toList().forEach { it.bindingScope.removeControl(this) }
            bindingOwner = bindingOwner.managedParent
        }
        val state = lifecycle
        state?.dispose()
        bindingRegions.toList().forEach { it.dispose() }
        lifecycle = null
        keyedRenderAnchor = null
        activeRenderKeys = null
        activeRenderEntries = null
        observer.disconnect()
        element.removeCoroutineScope()
        managedParent = null
    }

    internal fun lifecycleOrCreate(): ContainerLifecycle = lifecycle
        ?: ContainerLifecycle().also { lifecycle = it }

    private fun trackJob(job: Job) {
        if (disposed) {
            job.cancel()
            return
        }
        val state = lifecycleOrCreate()
        state.addJob(job)
        job.invokeOnCompletion {
            state.removeJob(job)
            releaseLifecycleIfEmpty(state)
        }
    }
}

internal fun Container<*>.releaseLifecycleIfEmpty(state: ContainerLifecycle) {
    if (lifecycle === state && state.isEmpty) lifecycle = null
}

private class ValueBindingHandle<T : HTMLElement, E>(
    container: Container<T>,
    scope: CoroutineScope,
    values: Flow<E>,
    applyValue: Container<T>.(E) -> Unit
) : BindingHandle {
    var applyValue: Container<T>.(E) -> Unit = applyValue
    private val job = scope.launch { values.collect { container.applyValue(it) } }

    override fun dispose() {
        job.cancel()
    }
}

private class ElementListenerBinding<E : Event>(
    private val element: HTMLElement,
    private val type: EventType<E>,
    listener: (E) -> Unit
) : BindingHandle {
    var listener: (E) -> Unit = listener
    private val trampoline: (E) -> Unit = { event -> listener(event) }

    init {
        element.addEventListener(type, trampoline)
    }

    override fun dispose() {
        element.removeEventListener(type, trampoline)
    }
}


