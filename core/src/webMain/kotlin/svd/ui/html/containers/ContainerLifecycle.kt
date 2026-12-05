package svd.ui.html.containers

import kotlinx.coroutines.Job
import web.dom.Node
import web.html.HTMLElement

internal const val generatedChildIdPrefix = "\uE000"
internal const val renderChildIdPrefix = "\uE001"
internal const val renderTextIdPrefix = "\uE002"
internal const val renderRegionIdPrefix = "\uE003"

internal fun isReservedChildId(id: String): Boolean =
    id.startsWith(generatedChildIdPrefix) ||
        id.startsWith(renderChildIdPrefix) ||
        id.startsWith(renderTextIdPrefix) ||
        id.startsWith(renderRegionIdPrefix)

internal class ManagedChild(
    val container: Container<*>,
    initialize: () -> Unit,
    val collectionManaged: Boolean,
    val imperativeManaged: Boolean,
) {
    private var initialize: (() -> Unit)? = initialize

    fun initialize() {
        val initialize = initialize ?: return
        this.initialize = null
        initialize()
    }

    fun cancelInitialization() {
        initialize = null
    }
}

internal class ContainerLifecycle {
    private var childrenById: MutableMap<String, ManagedChild>? = null
    private var renderedTextNodes: MutableMap<String, Node>? = null
    private var jobs: MutableSet<Job>? = null
    private var eventDisposers: MutableSet<() -> Unit>? = null
    private var contentDisposers: MutableSet<() -> Unit>? = null
    private var bindingScope: BindingScope? = null

    val isEmpty: Boolean
        get() = childrenById == null && renderedTextNodes == null && jobs == null && eventDisposers == null &&
            contentDisposers == null && bindingScope == null

    fun addChild(
        id: String,
        container: Container<*>,
        initialize: () -> Unit,
        collectionManaged: Boolean = false,
        imperativeManaged: Boolean = false,
    ) {
        val children = childrenById ?: linkedMapOf<String, ManagedChild>().also { childrenById = it }
        check(id !in children) { "A managed child with ID $id already exists" }
        children[id] = ManagedChild(container, initialize, collectionManaged, imperativeManaged)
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
        if (children.isEmpty()) childrenById = null
        child.cancelInitialization()
        child.container.dispose()
    }

    fun child(id: String): Container<*>? = childrenById?.get(id)?.container

    fun renderedTextNode(id: String): Node? = renderedTextNodes?.get(id)

    fun addRenderedTextNode(id: String, node: Node) {
        val textNodes = renderedTextNodes ?: linkedMapOf<String, Node>().also { renderedTextNodes = it }
        check(id !in textNodes) { "A rendered text node with ID $id already exists" }
        textNodes[id] = node
    }

    fun removeRenderedTextNodesExcept(
        ids: Set<String>,
        regionPrefix: String? = null
    ): List<Pair<String, Node>> {
        val textNodes = renderedTextNodes ?: return emptyList()
        val removed = textNodes.filter { (id, _) ->
            when {
                regionPrefix != null -> id.startsWith(regionPrefix) && id !in ids
                id.startsWith(renderRegionIdPrefix) -> false
                else -> id !in ids
            }
        }.toList()
        removed.forEach { (id, node) ->
            if (textNodes[id] === node) textNodes.remove(id)
        }
        if (renderedTextNodes?.isEmpty() == true) renderedTextNodes = null
        return removed
    }

    fun removeRenderedTextNodes(): List<Pair<String, Node>> {
        val textNodes = renderedTextNodes?.toList().orEmpty()
        renderedTextNodes = null
        return textNodes
    }

    fun isCollectionManaged(id: String): Boolean = childrenById?.get(id)?.collectionManaged == true

    fun isImperativeManaged(id: String): Boolean = childrenById?.get(id)?.imperativeManaged == true

    fun removeKeyedChildrenExcept(
        keys: Set<String>,
        regionPrefix: String? = null
    ): List<Pair<String, ManagedChild>> {
        val children = childrenById ?: return emptyList()
        val removed = children
            .filter { (id, managed) ->
                !managed.collectionManaged &&
                    !managed.imperativeManaged &&
                    !id.startsWith(generatedChildIdPrefix) &&
                    when {
                        regionPrefix != null -> id.startsWith(regionPrefix) && id !in keys
                        id.startsWith(renderRegionIdPrefix) -> false
                        else -> id !in keys
                    }
            }
            .map { (id, managed) -> id to managed }
        removed.forEach { (id, managed) ->
            if (children[id] === managed) {
                children.remove(id)
                managed.cancelInitialization()
            }
        }
        if (childrenById?.isEmpty() == true) childrenById = null
        return removed
    }

    fun removeManagedChildren(): List<Pair<String, ManagedChild>> {
        val children = childrenById?.toList().orEmpty()
        childrenById = null
        children.forEach { (_, managed) -> managed.cancelInitialization() }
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

    fun bindingScope(owner: Container<*>): BindingScope = bindingScope
        ?: BindingScope(owner).also { bindingScope = it }

    fun existingBindingScope(): BindingScope? = bindingScope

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
        bindingScope?.dispose()
        bindingScope = null
        val disposers = eventDisposers?.toList().orEmpty()
        eventDisposers = null
        disposers.forEach { it() }

        val activeJobs = jobs?.toList().orEmpty()
        jobs = null
        activeJobs.forEach { it.cancel() }

        val children = childrenById?.values?.toList().orEmpty()
        childrenById = null
        children.forEach {
            it.cancelInitialization()
            it.container.dispose()
        }
        renderedTextNodes = null
    }
}