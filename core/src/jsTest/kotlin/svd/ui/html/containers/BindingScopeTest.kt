@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.*

class BindingScopeTest : FunSpec({
    test("render passes reuse bindings, preserve failed passes, and dispose omitted controls") {
        val root = Div()
        val parentJob = currentCoroutineContext()[Job]
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val role = Any()
        var creations = 0
        var refreshes = 0
        var disposals = 0
        var bindingJob: Job? = null

        fun register(control: Div) = control.registerBinding(
            role = role,
            create = { scope ->
                creations++
                bindingJob = scope.coroutineContext[Job]
                object : BindingHandle {
                    override fun dispose() {
                        disposals++
                    }
                }
            },
            refresh = {
                refreshes++
            }
        )

        root.renderBindingPass {
            root.div(id = "input") { register(this) }
        }
        creations shouldBe 1
        refreshes shouldBe 0

        root.renderBindingPass {
            root.div(id = "input") { register(this) }
        }
        creations shouldBe 1
        refreshes shouldBe 1

        shouldThrow<IllegalStateException> {
            root.renderBindingPass {
                root.div(id = "input") { register(this) }
                error("render failed")
            }
        }
        creations shouldBe 1
        refreshes shouldBe 1
        disposals shouldBe 0

        shouldThrow<IllegalArgumentException> {
            root.renderBindingPass {
                root.div(id = "input") {
                    register(this)
                    register(this)
                }
            }
        }
        creations shouldBe 1
        refreshes shouldBe 1
        disposals shouldBe 0

        root.renderBindingPass {}
        disposals shouldBe 1
        root.dispose()
        bindingJob?.isCancelled shouldBe true
        parentJob?.isActive shouldBe true
    }

    test("deferred initializers from stale passes cannot commit bindings") {
        val root = Div()
        val parentJob = currentCoroutineContext()[Job]
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val role = Any()
        var creations = 0

        fun register(control: Div) = control.registerBinding(
            role = role,
            create = {
                creations++
                object : BindingHandle {
                    override fun dispose() = Unit
                }
            },
            refresh = {}
        )

        root.renderBindingPass {
            root.div { register(this) }
        }
        root.renderBindingPass {
            root.div { register(this) }
        }

        creations shouldBe 0
        withContext(Dispatchers.Main) { delay(1) }
        creations shouldBe 1

        root.dispose()
        parentJob?.isActive shouldBe true
    }

    test("nested render boundaries reconcile independently") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val rootRole = Any()
        val nestedRole = Any()
        var rootDisposals = 0
        var nestedDisposals = 0

        fun register(control: Div, role: Any, onDispose: () -> Unit) = control.registerBinding(
            role = role,
            create = {
                object : BindingHandle {
                    override fun dispose() = onDispose()
                }
            },
            refresh = {}
        )

        lateinit var nested: Div
        root.renderBindingPass {
            register(root, rootRole) { rootDisposals++ }
            nested = root.div(id = "nested") {}
            nested.renderBindingPass {
                register(nested, nestedRole) { nestedDisposals++ }
            }
        }

        root.renderBindingPass {
            register(root, rootRole) { rootDisposals++ }
            nested = root.div(id = "nested") {}
            nested.activeBindingPassForDescendants() shouldBe null
            nested.renderBindingPass {}
        }

        rootDisposals shouldBe 0
        nestedDisposals shouldBe 1
        root.dispose()
        rootDisposals shouldBe 1
        nestedDisposals shouldBe 1
    }

    test("a failed outer render does not prune bindings omitted in a nested render") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        var disposals = 0
        val role = Any()
        root.renderBindingPass {
            root.div(id = "outer") {
                div(id = "field") {
                    registerBinding(role, {
                        object : BindingHandle {
                            override fun dispose() {
                                disposals++
                            }
                        }
                    }, {})
                }
            }
        }
        shouldThrow<IllegalStateException> {
            root.renderBindingPass {
                root.div(id = "outer") {}
                error("failed after nested render")
            }
        }
        disposals shouldBe 0
        root.dispose()
        disposals shouldBe 1
    }

    test("a binding installed outside a render pass is not pruned by later renders") {
        val root = Div()
        root.provideCoroutineScope(CoroutineScope(currentCoroutineContext()))
        val control = root.div {}
        var disposals = 0
        root.renderBindingPass {}
        control.registerBinding(Any(), {
            object : BindingHandle {
                override fun dispose() {
                    disposals++
                }
            }
        }, {})
        root.renderBindingPass {}
        disposals shouldBe 0
        root.dispose()
        disposals shouldBe 1
    }
})