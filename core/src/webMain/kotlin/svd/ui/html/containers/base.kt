@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import js.array.iterator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import svd.ui.html.Color
import svd.ui.html.LifecycleRegistry
import svd.ui.html.Tag
import svd.ui.html.addChildId
import svd.ui.html.getChildId
import svd.ui.html.mutationObserverInit
import svd.ui.html.nearestCoroutineScope
import svd.ui.html.provideComponentScope
import svd.ui.html.removeCoroutineScope
import web.cssom.ClassName
import web.dom.Node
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

open class Component(val node: Node)

interface IContainer<T: HTMLElement> {
    fun eventFlow(type: String): Flow<Event>

    fun <U> bindValues(values: Flow<U>, applyValue: (U) -> Unit)
}

open class Container<T: HTMLElement>(tag: Tag<T>) : Component(tag.create()), IContainer<T> {
    @Suppress("UNCHECKED_CAST")
    val  element : T = super.node as T
    private var children = 0
    private var inits = LifecycleRegistry()
    private val childContainers = mutableSetOf<Container<*>>()
    private val flowBindingJobs = mutableSetOf<Job>()
    private val eventDisposers = mutableSetOf<() -> Unit>()
    private val eventHandlerJobs = mutableSetOf<Job>()
    private var disposed = false
    protected val observer = MutationObserver { arr, _ ->
        for (element1 in arr) {
            element1.let { mutationRecord ->
                mutationRecord.addedNodes.forEach { node ->
                    if (node is HTMLElement) {
                        node.getChildId()?.let { inits.init(it) }
                    }
                }
                mutationRecord.removedNodes.forEach { node ->
                    if (node is HTMLElement) {
                        node.getChildId()?.let { inits.dispose(it) }
                    }
                }
            }
        }
    }

    protected fun afterRegistry(id: String, initCalls: List<() -> Unit>, disposes: List<() -> Unit>) {
        initCalls.forEach { inits.registerInit(id, it) }
        disposes.forEach { inits.registerDisposers(id, it) }
    }

    init {
        observer.observe(this@Container.element, mutationObserverInit(childList = true))
        element.getChildId()?.let { }
    }

    operator fun String.unaryPlus() = addText(this)

    internal fun <T : Container<*>> add(child: T, init: T.() -> Unit) {
        val id = children++.toString()
        child.element.addChildId(id)
        childContainers.add(child)
        this@Container.afterRegistry(
            id,
            listOf({ child.init() }),
            listOf({
                child.dispose()
                childContainers.remove(child)
            })
        )
        this@Container.element.append(child.element)
    }

    fun addText(text: String) = element.append(text)

    var className: String
        get() = element.className.toString()
        set(value) {
            element.className = value.toJsString().unsafeCast<ClassName>()
        }

    fun hasClass(className: String): Boolean =
        element.classList.contains(className.toJsString().unsafeCast<ClassName>())

    fun addClass(className: String) {
        element.classList.add(className.toJsString().unsafeCast<ClassName>())
    }

    fun removeClass(className: String) {
        element.classList.remove(className.toJsString().unsafeCast<ClassName>())
    }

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
        eventDisposers.add(disposer)
        return { eventDisposers.remove(disposer) }
    }

    internal fun <E : Event> addEventListener(type: EventType<E>, listener: (E) -> Unit) {
        val disposeListener = {
            element.removeEventListener(type, listener)
            Unit
        }
        if (registerEventDisposer(disposeListener) == null) return
        element.addEventListener(type, listener)
    }

    internal fun launchEventHandler(block: suspend () -> Unit) {
        if (disposed) return
        val job = element.nearestCoroutineScope().launch { block() }
        eventHandlerJobs.add(job)
        job.invokeOnCompletion { eventHandlerJobs.remove(job) }
    }

    internal fun provideCoroutineScope(parentScope: CoroutineScope) {
        element.provideComponentScope(parentScope)
    }

    override fun <T> bindValues(values: Flow<T>, applyValue: (T) -> Unit) {
        val job = element.nearestCoroutineScope().launch {
            values.collect(applyValue)
        }
        flowBindingJobs.add(job)
        job.invokeOnCompletion { flowBindingJobs.remove(job) }
    }

    internal fun dispose() {
        if (disposed) return
        disposed = true
        eventDisposers.toList().forEach { it() }
        eventDisposers.clear()
        eventHandlerJobs.toList().forEach { it.cancel() }
        eventHandlerJobs.clear()
        childContainers.toList().forEach { it.dispose() }
        childContainers.clear()
        flowBindingJobs.toList().forEach { it.cancel() }
        flowBindingJobs.clear()
        observer.disconnect()
        element.removeCoroutineScope()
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

