package svd.ui.html.containers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import svd.ui.html.nearestCoroutineScope

interface BindingHandle {
    fun dispose()
}

fun Container<*>.registerBinding(
    role: Any,
    create: (CoroutineScope) -> BindingHandle,
    refresh: (BindingHandle) -> Unit
) {
    if (isDisposed) return
    nearestBindingScopeOrCreate().register(this, role, create, refresh)
}

fun Container<*>.registerPinnedBinding(
    role: Any,
    description: String,
    create: (CoroutineScope) -> BindingHandle
) {
    if (isDisposed) return
    val bindingScope = nearestBindingScopeOrCreate()
    check(bindingScope.activePass == null) {
        "$description installs once and must not be called from a bind or item render block. " +
            "Install it in setup code, or use a reconciled binding such as bindTo or bindItems."
    }
    bindingScope.registerPinned(this, role, description, create)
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
        refresh: (BindingHandle) -> Unit
    ) {
        if (disposed || control.isDisposed) return
        val request = BindingRequest(control, role, create, refresh)
        val pass = currentPass
        if (pass != null) {
            pass.stage(request)
        } else {
            upsert(request)
        }
    }

    fun registerPinned(
        control: Container<*>,
        role: Any,
        description: String,
        create: (CoroutineScope) -> BindingHandle
    ) {
        if (disposed || control.isDisposed) return
        check(entries.none { it.matches(control, role) }) {
            "$description is already installed on this control with this flow. " +
                "Reactive bindings install once per control; do not re-install them from a re-run render block."
        }
        entries.add(Entry(control, role, create(scope()), renderOwned = false))
    }

    fun removeControl(control: Container<*>) {
        latestPass?.removeControl(control)
        val removed = entries.filter { it.control === control }
        entries.removeAll(removed.toSet())
        removed.forEach { it.handle.dispose() }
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
        if (disposed || owner.isDisposed || latestPass !== pass || !pass.isActive) return

        val created = mutableListOf<Entry>()
        try {
            requests.forEach { request ->
                if (request.control.isDisposed) return@forEach
                val existing = entries.firstOrNull { it.matches(request.control, request.role) }
                if (existing != null) {
                    request.refresh(existing.handle)
                    existing.renderOwned = true
                } else {
                    val entry = Entry(request.control, request.role, request.create(scope()), renderOwned = true)
                    entries.add(entry)
                    created.add(entry)
                }
            }
        } catch (error: Throwable) {
            created.forEach { entry ->
                entries.remove(entry)
                entry.handle.dispose()
            }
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
        val existing = entries.firstOrNull { it.matches(request.control, request.role) }
        if (existing != null) {
            request.refresh(existing.handle)
            existing.renderOwned = false
        } else {
            entries.add(Entry(request.control, request.role, request.create(scope()), renderOwned = false))
        }
    }

    private fun scope(): CoroutineScope = childScope ?: run {
        val parent = owner.element.nearestCoroutineScope()
        val job = SupervisorJob(parent.coroutineContext[Job])
        CoroutineScope(parent.coroutineContext + job).also { childScope = it }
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
    private var pendingInitializers = 0
    private var renderCompleted = false
    private var failed = false
    private var stale = false

    val isActive: Boolean
        get() = !stale && !failed

    fun stage(request: BindingRequest) {
        if (!isActive) return
        require(requests.none { it.control === request.control && it.role == request.role }) {
            "A control registered the same binding role more than once in one render pass"
        }
        requests.add(request)
    }

    fun deferInitializer(): DeferredBindingInitialization {
        pendingInitializers++
        return DeferredBindingInitialization(this)
    }

    fun renderFinished(success: Boolean) {
        renderCompleted = true
        if (!success) fail()
        commitIfReady()
    }

    fun runDeferredInitializer(block: () -> Unit) {
        if (isActive) bindingScope.withPass(this, block)
    }

    fun onCommit(action: () -> Unit) {
        if (isActive) reconciliation.add(action)
    }

    fun invalidate() {
        stale = true
        requests.clear()
        reconciliation.clear()
    }

    fun removeControl(control: Container<*>) {
        requests.removeAll { it.control === control }
    }

    internal fun initializerFinished(success: Boolean) {
        if (!success) fail()
        pendingInitializers--
        commitIfReady()
    }

    private fun fail() {
        failed = true
        requests.clear()
        reconciliation.clear()
    }

    private fun commitIfReady() {
        if (!renderCompleted || pendingInitializers != 0 || !isActive) return
        reconciliation.toList().forEach { it() }
        reconciliation.clear()
        bindingScope.complete(this, requests.toList())
        requests.clear()
    }
}

internal class DeferredBindingInitialization(private val pass: BindingPass) {
    private var completed = false

    fun finish(success: Boolean) {
        if (completed) return
        completed = true
        pass.initializerFinished(success)
    }
}

internal data class BindingRequest(
    val control: Container<*>,
    val role: Any,
    val create: (CoroutineScope) -> BindingHandle,
    val refresh: (BindingHandle) -> Unit
)