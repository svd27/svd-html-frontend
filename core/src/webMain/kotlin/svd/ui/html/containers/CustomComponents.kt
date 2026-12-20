package svd.ui.html.containers

import kotlinx.coroutines.CoroutineScope
import kotlin.reflect.KClass
import svd.ui.html.Tag
import web.html.HTMLElement

/**
 * Public base class for application-defined containers with a fixed, component-owned child structure.
 * Use the regular container DSL in the constructor, and [managedComponent] when composing another custom type.
 */
abstract class CustomComponent<T : HTMLElement> protected constructor(
    tag: Tag<T>,
    id: String = "",
) : Container<T>(tag, id) {
    /** Provides a child scope for this component without taking ownership of [parentScope]. */
    protected fun provideComponentCoroutineScope(parentScope: CoroutineScope) {
        provideCoroutineScope(parentScope)
    }

    /** Launches asynchronous component work in a scope canceled when this component is disposed. */
    protected fun launchComponentEventHandler(block: suspend () -> Unit) {
        launchEventHandler(block = block)
    }
}

/**
 * A [CustomComponent] that owns a dynamic set of child containers.
 *
 * Add only fresh, detached children with a unique, nonblank key. Added children survive render reconciliation and
 * are disposed by [removeChild] or when this container is disposed. [addChild], [getChild], and [removeChild] must
 * be called outside this container's render pass; use [renderChild] for dynamic slots that update during rendering.
 */
abstract class CustomContainer<T : HTMLElement> protected constructor(
    tag: Tag<T>,
    id: String = "",
) : CustomComponent<T>(tag, id) {
    /** Adds [child] as a dynamically owned child under a stable key local to this container. */
    fun <C : Container<*>> addChild(id: String, child: C): C = addImperativeChild(id, child)

    /** Returns the dynamically owned child registered under [id], or `null` when no such child exists. */
    fun getChild(id: String): Container<*>? = imperativeChild(id)

    /** Removes and disposes the dynamically owned child with [id], returning whether a child was removed. */
    fun removeChild(id: String): Boolean = removeImperativeChild(id)

    /**
     * Creates or updates a persistent dynamic child under [id], rendering its managed content with [render].
     * Unlike ordinary render-owned children, the slot remains owned until [removeChild] is called, even if a later
     * render pass omits it. Call this from a custom container's slot builder when the slot may be declared during
     * the parent's render pass.
     */
    fun <C : Container<*>> renderChild(
        id: String,
        componentType: KClass<out C>,
        create: () -> C,
        render: C.() -> Unit,
    ): C {
        val child = getChild(id)?.let { existing ->
            check(componentType.isInstance(existing)) {
                "Custom container child $id is already occupied by a different container type"
            }
            @Suppress("UNCHECKED_CAST")
            existing as C
        } ?: create().also { child ->
            check(componentType.isInstance(child)) {
                "The custom container child factory must return an instance of the declared container type"
            }
            addImperativeChild(id, child, allowDuringRender = true)
        }
        child.renderBindingPass { render(child) }
        return child
    }
}