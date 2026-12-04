@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html

import js.collections.WeakMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.coroutines.CoroutineContext
import kotlin.js.JsReference
import kotlin.js.toJsReference
import web.dom.Node
import web.html.HTMLElement

private fun CoroutineScope.createComponentScope(): CoroutineScope {
    val parentJob = coroutineContext[Job]
    return CoroutineScope(coroutineContext + SupervisorJob(parentJob) + BoundCollection())
}

/**
 * Marks a coroutine context as owning event-flow collections: binding scopes and container
 * component scopes carry it, and the flow-style event APIs reject collectors without it.
 */
internal class BoundCollection : CoroutineContext.Element {
    companion object Key : CoroutineContext.Key<BoundCollection>
    override val key: CoroutineContext.Key<BoundCollection>
        get() = Key
}

private val scopesByElement = WeakMap<HTMLElement, JsReference<CoroutineScope>>()

internal fun HTMLElement.provideComponentScope(parentScope: CoroutineScope) {
    removeCoroutineScope()
    scopesByElement.set(this, parentScope.createComponentScope().toJsReference())
}

internal fun HTMLElement.removeCoroutineScope() = scopesByElement.get(this)?.get()?.let { scope ->
    scopesByElement.delete(this)
    scope.cancel()
}

internal fun HTMLElement.nearestCoroutineScopeOrNull(): CoroutineScope? {
    var current: Node? = this
    while (current != null) {
        if (current is HTMLElement) {
            scopesByElement.get(current)?.let { return it.get() }
        }
        current = current.parentNode
    }
    return null
}

internal fun HTMLElement.nearestCoroutineScope(): CoroutineScope =
    nearestCoroutineScopeOrNull() ?: error("No CoroutineScope found in this element's DOM ancestors")

private const val HTMLId = "svdId"
private const val HTMLManagedKey = "svdManagedKey"

fun HTMLElement.addChildId(id: String) = run {
    dataset[HTMLId.toJsString()] = id.toJsString()
    dataset[HTMLManagedKey.toJsString()] = id.toJsString()
}

fun HTMLElement.getChildId(): String? = dataset[HTMLId.toJsString()]?.toString()
internal fun HTMLElement.addManagedChildKey(key: String) {
    dataset[HTMLManagedKey.toJsString()] = key.toJsString()
}

internal fun HTMLElement.getManagedChildKey(): String? = dataset[HTMLManagedKey.toJsString()]?.toString()


class LifecycleRegistry {
    private val inits = mutableMapOf<String, List<() -> Unit>>()
    private val disposers = mutableMapOf<String, List<() -> Unit>>()

    fun registerInit(id: String, init: () -> Unit) {
        inits[id] = inits[id]?.let { it + init } ?: listOf(init)
    }

    fun registerDisposers(id: String, init: () -> Unit) {
        disposers[id] = disposers[id]?.let { it + init } ?: listOf(init)
    }

    fun init(id: String) = inits.remove(id)?.forEach { it() }

    fun dispose(id: String) = disposers.remove(id)?.forEach { it() }
}