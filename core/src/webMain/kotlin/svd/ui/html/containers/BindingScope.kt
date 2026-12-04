package svd.ui.html.containers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import svd.ui.html.BoundCollection
import svd.ui.html.nearestCoroutineScopeOrNull

interface BindingHandle {
    fun dispose()
}

fun Container<*>.registerBinding(
    role: Any,
    create: (CoroutineScope) -> BindingHandle,
    refresh: (BindingHandle) -> Unit
) = registerBinding(role, create, refresh, null)

internal fun Container<*>.registerBinding(
    role: Any,
    create: (CoroutineScope) -> BindingHandle,
    refresh: (BindingHandle) -> Unit,
    onAbandoned: (() -> Unit)?
) {
    if (isDisposed) {
        onAbandoned?.invoke()
        return
    }
    nearestBindingScopeOrCreate().register(this, role, create, refresh, onAbandoned)
}

internal class JobBindingHandle(private val job: Job) : BindingHandle {
    override fun dispose() {
        job.cancel()
    }
}

internal class BindingScope(private val owner: Container<*>) {
    private val entries = mutableListOf<Entry>()
    private var childScope: CoroutineScope? = null
    private var latestPass: BindingPass? = null
    private var currentPass: BindingPass? = null
    private var disposed = false

    val activePass: BindingPass?
        get() = currentPass

    fun beginPass(): BindingPass {
        latestPass?.invalidate()
        return BindingPass(this).also { latestPass = it }
    }

    fun withPass(pass: BindingPass, block: () -> Unit) {
        val previous = currentPass
        currentPass = pass
        try {
            block()
        } finally {
            currentPass = previous
        }
    }

    fun register(
        control: Container<*>,
        role: Any,
        create: (CoroutineScope) -> BindingHandle,
        refresh: (BindingHandle) -> Unit,
        onAbandoned: (() -> Unit)?
    ) {
        val request = BindingRequest(control, role, create, refresh, onAbandoned)
        if (disposed || control.isDisposed) {
            request.abandon()
            return
        }
        val pass = currentPass
        if (pass != null) {
            pass.stage(request)
        } else {
            upsert(request)
        }
    }

    fun removeControl(control: Container<*>) {
        latestPass?.removeControl(control)
        val removed = entries.filter { it.control === control }
        entries.removeAll(removed.toSet())
        removed.forEach { it.handle.dispose() }
    }

    fun removeBinding(control: Container<*>, role: Any, handle: BindingHandle) {
        entries.removeAll { it.matches(control, role) && it.handle === handle }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        latestPass?.invalidate()
        latestPass = null
        currentPass = null
        val activeEntries = entries.toList()
        entries.clear()
        activeEntries.forEach { it.handle.dispose() }
        childScope?.cancel()
        childScope = null
    }

    internal fun complete(pass: BindingPass, requests: List<BindingRequest>) {
        if (disposed || owner.isDisposed || latestPass !== pass || !pass.isActive) {
            requests.forEach(BindingRequest::abandon)
            return
        }

        val created = mutableListOf<Entry>()
        try {
            requests.forEach { request ->
                if (request.control.isDisposed) {
                    request.abandon()
                    return@forEach
                }
                val existing = entries.firstOrNull { it.matches(request.control, request.role) }
                if (existing != null) {
                    request.refresh(existing.handle)
                    existing.renderOwned = true
                    request.abandon()
                } else {
                    val entry = Entry(request.control, request.role, request.create(scope()), renderOwned = true)
                    request.accept()
                    entries.add(entry)
                    created.add(entry)
                }
            }
        } catch (error: Throwable) {
            created.forEach { entry ->
                entries.remove(entry)
                entry.handle.dispose()
            }
            requests.forEach(BindingRequest::abandon)
            throw error
        }

        val retained = requests.filterNot { it.control.isDisposed }
        val removed = entries.filter { entry ->
            entry.renderOwned && retained.none { entry.matches(it.control, it.role) }
        }
        entries.removeAll(removed.toSet())
        removed.forEach { it.handle.dispose() }
    }

    private fun upsert(request: BindingRequest) {
        try {
            val existing = entries.firstOrNull { it.matches(request.control, request.role) }
            if (existing != null) {
                request.refresh(existing.handle)
                existing.renderOwned = false
                request.abandon()
            } else {
                val entry = Entry(request.control, request.role, request.create(scope()), renderOwned = false)
                request.accept()
                entries.add(entry)
            }
        } catch (error: Throwable) {
            request.abandon()
            throw error
        }
    }

    private fun scope(): CoroutineScope = childScope ?: run {
        val parent = owner.element.nearestCoroutineScopeOrNull()
        val job = SupervisorJob(parent?.coroutineContext?.get(Job))
        val context = parent?.coroutineContext ?: Dispatchers.Default
        CoroutineScope(context + job + BoundCollection()).also { childScope = it }
    }

    private data class Entry(
        val control: Container<*>,
        val role: Any,
        val handle: BindingHandle,
        var renderOwned: Boolean
    ) {
        fun matches(control: Container<*>, role: Any): Boolean = this.control === control && this.role == role
    }
}

internal class BindingPass(private val bindingScope: BindingScope) {
    private val requests = mutableListOf<BindingRequest>()
    private val reconciliation = mutableListOf<() -> Unit>()
    private var renderCompleted = false
    private var failed = false
    private var stale = false

    val isActive: Boolean
        get() = !stale && !failed

    fun stage(request: BindingRequest) {
        if (!isActive) {
            request.abandon()
            return
        }
        if (requests.any { it.control === request.control && it.role == request.role }) {
            request.abandon()
            require(false) { "A control registered the same binding role more than once in one render pass" }
        }
        requests.add(request)
    }

    fun renderFinished(success: Boolean) {
        renderCompleted = true
        if (!success) fail()
        commitIfReady()
    }

    fun onCommit(action: () -> Unit) {
        if (isActive) reconciliation.add(action)
    }

    fun invalidate() {
        stale = true
        requests.forEach(BindingRequest::abandon)
        requests.clear()
        reconciliation.clear()
    }

    fun removeControl(control: Container<*>) {
        requests.filter { it.control === control }.forEach(BindingRequest::abandon)
        requests.removeAll { it.control === control }
    }

    private fun fail() {
        failed = true
        requests.forEach(BindingRequest::abandon)
        requests.clear()
        reconciliation.clear()
    }

    private fun commitIfReady() {
        if (!renderCompleted || !isActive) return
        reconciliation.toList().forEach { it() }
        reconciliation.clear()
        bindingScope.complete(this, requests.toList())
        requests.clear()
    }
}

internal class BindingRequest(
    val control: Container<*>,
    val role: Any,
    val create: (CoroutineScope) -> BindingHandle,
    val refresh: (BindingHandle) -> Unit,
    private val onAbandoned: (() -> Unit)?
) {
    private var finished = false

    fun accept() {
        finished = true
    }

    fun abandon() {
        if (finished) return
        finished = true
        onAbandoned?.invoke()
    }
}