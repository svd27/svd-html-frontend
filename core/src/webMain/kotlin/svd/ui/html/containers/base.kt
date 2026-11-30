@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import js.array.iterator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import svd.ui.html.Color
import svd.ui.html.Tag
import svd.ui.html.addChildId
import svd.ui.html.getChildId
import svd.ui.html.mutationObserverInit
import svd.ui.html.nearestCoroutineScope
import svd.ui.html.provideComponentScope
import svd.ui.html.removeCoroutineScope
import web.cssom.ClassName
import web.dom.Node
import web.dom.document
import web.events.Event
import web.events.EventType
import web.events.addEventListener
import web.events.removeEventListener
import web.html.HTMLElement
import web.mutation.MutationObserver
import kotlin.js.toJsString
import kotlin.js.unsafeCast

private val pointerEnterEventType: EventType<Event> = js("'pointerenter'")
private val pointerLeaveEventType: EventType<Event> = js("'pointerleave'")
private val clickEventType: EventType<Event> = js("'click'")

private class ManagedChild(
    val container: Container<*>,
    initialize: () -> Unit
) {
    private var initialize: (() -> Unit)? = initialize

    fun initialize() {
        val initialize = initialize ?: return
        this.initialize = null
        initialize()
    }
}

private class ContainerLifecycle {
    private var childrenById: MutableMap<String, ManagedChild>? = null
    private var keyedChildren: MutableMap<String, String>? = null
    private var jobs: MutableSet<Job>? = null
    private var eventDisposers: MutableSet<() -> Unit>? = null
    private var contentDisposers: MutableSet<() -> Unit>? = null

    val isEmpty: Boolean
        get() = childrenById == null && keyedChildren == null && jobs == null && eventDisposers == null && contentDisposers == null

    fun addChild(id: String, container: Container<*>, initialize: () -> Unit, key: String? = null) {
        val children = childrenById ?: linkedMapOf<String, ManagedChild>().also { childrenById = it }
        check(id !in children) { "A managed child with ID $id already exists" }
        children[id] = ManagedChild(container, initialize)
        key?.let {
            val keyed = keyedChildren ?: linkedMapOf<String, String>().also { keyedChildren = it }
            check(it !in keyed) { "A managed child with key $it already exists" }
            keyed[it] = id
        }
    }

    fun initializeChild(id: String, element: HTMLElement) {
        childrenById?.get(id)
            ?.takeIf { it.container.element == element }
            ?.initialize()
    }

    fun disposeChild(id: String, element: HTMLElement) {
        val children = childrenById ?: return
        val child = children[id]?.takeIf { it.container.element == element } ?: return
        children.remove(id)
        keyedChildren?.entries?.removeAll { it.value == id }
        if (keyedChildren?.isEmpty() == true) keyedChildren = null
        if (children.isEmpty()) childrenById = null
        child.container.dispose()
    }

    fun child(id: String): Container<*>? = childrenById?.get(id)?.container

    fun keyedChild(key: String): Container<*>? = keyedChildren?.get(key)?.let { child(it) }

    fun removeKeyedChildrenExcept(keys: Set<String>): List<Pair<String, ManagedChild>> {
        val keyed = keyedChildren ?: return emptyList()
        val removed = keyed.filterKeys { it !in keys }.mapNotNull { (key, id) ->
            childrenById?.get(id)?.let { key to it }
        }
        removed.forEach { (key, managed) ->
            keyed.remove(key)
            childrenById?.entries?.removeAll { it.value === managed }
        }
        if (keyed.isEmpty()) keyedChildren = null
        if (childrenById?.isEmpty() == true) childrenById = null
        return removed
    }

    fun removeManagedChildren(): List<Pair<String, ManagedChild>> {
        val children = childrenById?.toList().orEmpty()
        childrenById = null
        keyedChildren = null
        return children
    }

    fun attachedChildIds(parent: HTMLElement): Set<String> = childrenById
        ?.filterValues { it.container.element.parentNode == parent }
        ?.keys
        ?: emptySet()

    fun addJob(job: Job) {
        val activeJobs = jobs ?: mutableSetOf<Job>().also { jobs = it }
        activeJobs.add(job)
    }

    fun removeJob(job: Job) {
        val activeJobs = jobs ?: return
        activeJobs.remove(job)
        if (activeJobs.isEmpty()) jobs = null
    }

    fun addEventDisposer(disposer: () -> Unit) {
        val disposers = eventDisposers ?: mutableSetOf<() -> Unit>().also { eventDisposers = it }
        disposers.add(disposer)
    }

    fun removeEventDisposer(disposer: () -> Unit) {
        val disposers = eventDisposers ?: return
        disposers.remove(disposer)
        if (disposers.isEmpty()) eventDisposers = null
    }

    fun addContentDisposer(disposer: () -> Unit) {
        val disposers = contentDisposers ?: mutableSetOf<() -> Unit>().also { contentDisposers = it }
        disposers.add(disposer)
    }

    fun removeContentDisposer(disposer: () -> Unit) {
        val disposers = contentDisposers ?: return
        disposers.remove(disposer)
        if (disposers.isEmpty()) contentDisposers = null
    }

    fun clearContent() {
        val disposers = contentDisposers?.toList().orEmpty()
        contentDisposers = null
        disposers.forEach { it() }
    }

    fun dispose() {
        clearContent()
        val disposers = eventDisposers?.toList().orEmpty()
        eventDisposers = null
        disposers.forEach { it() }

        val activeJobs = jobs?.toList().orEmpty()
        jobs = null
        activeJobs.forEach { it.cancel() }

        val children = childrenById?.values?.toList().orEmpty()
        childrenById = null
        keyedChildren = null
        children.forEach { it.container.dispose() }
    }
}

open class Component(val node: Node)

enum class AddPolicy {
    APPEND,
    REMOVE
}

interface IContainer<T: HTMLElement> {
    fun eventFlow(type: String): Flow<Event>

    fun <U> mappedEventFlow(type: String, transform: (Event) -> U): Flow<U>

    fun <U> bindValues(values: Flow<U>, applyValue: (U) -> Unit)
}

open class Container<T: HTMLElement>(tag: Tag<T>) : Component(tag.create()), IContainer<T> {
    @Suppress("UNCHECKED_CAST")
    val  element : T = super.node as T
    var addPolicy: AddPolicy = AddPolicy.APPEND
    private var nextChildId = 0
    private var lifecycle: ContainerLifecycle? = null
    private var disposed = false
    private var activeRenderKeys: MutableList<String>? = null
    private var keyedRenderAnchor: Node? = null
    protected val observer = MutationObserver { arr, _ ->
        val removedNodes = mutableSetOf<HTMLElement>()
        for (element1 in arr) {
            element1.let { mutationRecord ->
                mutationRecord.addedNodes.forEach { node ->
                    if (node is HTMLElement) {
                        node.getChildId()?.let { lifecycle?.initializeChild(it, node) }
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
                node.getChildId()?.let { lifecycle?.disposeChild(it, node) }
            }
        }
    }

    init {
        observer.observe(this@Container.element, mutationObserverInit(childList = true))
    }

    operator fun String.unaryPlus() = addText(this)

    private fun prepareForAdd() {
        if (addPolicy == AddPolicy.REMOVE) {
            clearManagedContent()
            element.textContent = ""
        }
    }

    internal fun <T : Container<*>> add(child: T, init: T.() -> Unit) {
        prepareForAdd()
        val id = nextChildId++.toString()
        child.element.addChildId(id)
        lifecycleOrCreate().addChild(id, child, { child.init() })
        this@Container.element.append(child.element)
    }

    internal fun <C : Container<*>> keyedChild(key: String, create: () -> C, init: C.() -> Unit): C {
        require(key.isNotBlank()) { "A managed child key must not be blank" }
        val renderKeys = activeRenderKeys
        if (renderKeys != null) {
            require(key !in renderKeys) { "A managed child with key $key was rendered more than once" }
            renderKeys.add(key)
        }

        @Suppress("UNCHECKED_CAST")
        val existing = lifecycle?.keyedChild(key) as? C
        if (existing != null) {
            existing.render { existing.init() }
            return existing
        }
        check(lifecycle?.keyedChild(key) == null) { "A managed child with key $key has a different type" }

        prepareForAdd()
        val child = create()
        val id = nextChildId++.toString()
        child.element.addChildId(id)
        val state = lifecycleOrCreate()
        state.addChild(id, child, { child.render { child.init() } }, key)
        val anchor = if (renderKeys != null) ensureKeyedRenderAnchor() else null
        if (anchor == null) element.append(child.element) else element.insertBefore(child.element, anchor)
        state.initializeChild(id, child.element)
        return child
    }

    internal fun addBefore(child: Container<*>, anchor: Node, init: () -> Unit) {
        check(anchor.parentNode == element) { "The collection anchor is no longer attached to its container" }
        val id = nextChildId++.toString()
        child.element.addChildId(id)
        val state = lifecycleOrCreate()
        state.addChild(id, child, init)
        element.insertBefore(child.element, anchor)
        state.initializeChild(id, child.element)
    }

    internal fun removeManagedChild(child: Container<*>) {
        val id = child.element.getChildId() ?: return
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

    internal fun launchBinding(block: suspend () -> Unit): Job? {
        if (disposed) return null
        val job = element.nearestCoroutineScope().launch { block() }
        trackJob(job)
        return job
    }

    fun render(block: () -> Unit) {
        val previousKeys = activeRenderKeys
        val keys = mutableListOf<String>()
        activeRenderKeys = keys
        try {
            block()
        } finally {
            activeRenderKeys = previousKeys
            if (previousKeys != null) {
                previousKeys.addAll(keys)
            } else {
                reconcileKeyedChildren(keys)
            }
        }
    }

    private fun reconcileKeyedChildren(keys: List<String>) {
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
                val child = state?.keyedChild(key) ?: return@forEach
                element.insertBefore(child.element, anchor)
            }
        }
        state?.let(::releaseLifecycleIfEmpty)
    }

    private fun ensureKeyedRenderAnchor(): Node = keyedRenderAnchor
        ?.takeIf { it.parentNode == element }
        ?: document.createComment("managed children").also {
            element.appendChild(it)
            keyedRenderAnchor = it
        }

    private fun clearManagedContent() {
        lifecycle?.clearContent()
        val children = lifecycle?.removeManagedChildren().orEmpty()
        children.forEach { (_, managed) -> managed.container.dispose() }
        keyedRenderAnchor?.let { anchor ->
            if (anchor.parentNode == element) element.removeChild(anchor)
        }
        keyedRenderAnchor = null
        lifecycle?.let(::releaseLifecycleIfEmpty)
    }

    fun reorderChildren(orderedChildren: List<Container<*>>) {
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

    fun addText(text: String) {
        clearManagedContent()
        element.textContent = text
    }

    var className: String
        get() = element.className.toString()
        set(value) {
            element.className = value.toJsString().unsafeCast<ClassName>()
        }

    fun hasClass(className: String): Boolean =
        element.classList.contains(className.toJsString().unsafeCast<ClassName>())

    fun addClass(vararg className: String) = className.forEach { element.classList.add(it.toJsString().unsafeCast<ClassName>()) }

    fun removeClass(vararg  className: String) = className.forEach { element.classList.remove(it.toJsString().unsafeCast<ClassName>()) }

    fun <T> bindAttribute(
        name: String,
        values: Flow<T>,
        valueToString: (T) -> String? = { value -> value?.toString() }
    ) {
        bindValues(values) { value ->
            valueToString(value)?.let { element.setAttribute(name, it) }
                ?: element.removeAttribute(name)
        }
    }

    fun <T> bindStyle(
        property: String,
        values: Flow<T>,
        valueToString: (T) -> String? = { value -> value?.toString() }
    ) {
        bindValues(values) { value ->
            valueToString(value)?.let { element.style.setProperty(property, it) }
                ?: element.style.removeProperty(property)
        }
    }

    fun bindBackgroundColor(values: Flow<Color?>) {
        bindStyle("background-color", values) { color -> color?.cssValue }
    }

    fun clickedFlow(): Flow<Event> = eventFlow(clickEventType)

    fun changedFlow(): Flow<Event> = eventFlow("change")

    fun inputFlow(): Flow<Event> = eventFlow("input")

    fun submittedFlow(): Flow<Event> = eventFlow("submit")

    fun focusedFlow(): Flow<Event> = eventFlow("focus")

    fun blurredFlow(): Flow<Event> = eventFlow("blur")

    fun pointerEnteredFlow(): Flow<Event> = eventFlow(pointerEnterEventType)

    fun pointerExitedFlow(): Flow<Event> = eventFlow(pointerLeaveEventType)

    fun pointerLeftFlow(): Flow<Event> = pointerExitedFlow()

    fun keyDownFlow(): Flow<Event> = eventFlow("keydown")

    fun keyUpFlow(): Flow<Event> = eventFlow("keyup")

    val clickEvents: Flow<Event>
        get() = clickedFlow()

    val pointerEnterEvents: Flow<Event>
        get() = pointerEnteredFlow()

    val pointerExitEvents: Flow<Event>
        get() = pointerExitedFlow()

    override fun eventFlow(type: String): Flow<Event> = eventFlow(type.toJsString().unsafeCast<EventType<Event>>())

    override fun <U> mappedEventFlow(type: String, transform: (Event) -> U): Flow<U> =
        mappedEventFlow(type.toJsString().unsafeCast<EventType<Event>>(), transform)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun <E : Event> eventFlow(type: EventType<E>): Flow<E> = mappedEventFlow(type) { it }

    protected fun <E : Event, T> mappedEventFlow(type: EventType<E>, transform: (E) -> T): Flow<T> = callbackFlow {
        val listener: (E) -> Unit = listener@{ event ->
            if (trySend(transform(event)).isFailure) return@listener
        }
        val disposeSubscription = {
            element.removeEventListener(type, listener)
            close()
            Unit
        }
        val unregisterDisposer = registerEventDisposer(disposeSubscription)
            ?: return@callbackFlow

        element.addEventListener(type, listener)
        awaitClose {
            element.removeEventListener(type, listener)
            unregisterDisposer()
        }
    }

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
        val disposeListener = {
            element.removeEventListener(type, listener)
            Unit
        }
        if (registerEventDisposer(disposeListener) == null) return
        element.addEventListener(type, listener)
    }

    internal fun addLifecycleDisposer(disposer: () -> Unit): (() -> Unit)? = registerEventDisposer(disposer)

    internal fun launchEventHandler(block: suspend () -> Unit) {
        if (disposed) return
        val job = element.nearestCoroutineScope().launch { block() }
        trackJob(job)
    }

    internal fun provideCoroutineScope(parentScope: CoroutineScope) {
        element.provideComponentScope(parentScope)
    }

    override fun <T> bindValues(values: Flow<T>, applyValue: (T) -> Unit) {
        if (disposed) return
        val job = element.nearestCoroutineScope().launch {
            values.collect(applyValue)
        }
        trackJob(job)
    }

    internal fun dispose() {
        if (disposed) return
        disposed = true
        val state = lifecycle
        lifecycle = null
        state?.dispose()
        keyedRenderAnchor = null
        activeRenderKeys = null
        observer.disconnect()
        element.removeCoroutineScope()
    }

    private fun lifecycleOrCreate(): ContainerLifecycle = lifecycle
        ?: ContainerLifecycle().also { lifecycle = it }

    private fun releaseLifecycleIfEmpty(state: ContainerLifecycle) {
        if (lifecycle === state && state.isEmpty) lifecycle = null
    }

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

class ContainerEventHandlers<T : Container<*>> internal constructor(private val container: T) {
    fun enter(handler: suspend T.(Event) -> Unit) {
        container.addEventListener(pointerEnterEventType) { event: Event ->
            container.launchEventHandler { container.handler(event) }
        }
    }

    fun exit(handler: suspend T.(Event) -> Unit) {
        container.addEventListener(pointerLeaveEventType) { event: Event ->
            container.launchEventHandler { container.handler(event) }
        }
    }

    fun click(handler: suspend T.(Event) -> Unit) {
        container.addEventListener(clickEventType) { event: Event ->
            container.launchEventHandler { container.handler(event) }
        }
    }
}

fun <T : Container<*>> T.onEvent(init: ContainerEventHandlers<T>.() -> Unit) {
    ContainerEventHandlers(this).init()
}

