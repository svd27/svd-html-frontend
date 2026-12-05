package svd.ui.html.containers

import svd.ui.html.Tag
import web.html.HTMLElement

/**
 * Public base class for application-defined containers with a fixed, component-owned child structure.
 * Use the regular container DSL in the constructor, and [managedComponent] when composing another custom type.
 */
abstract class CustomComponent<T : HTMLElement> protected constructor(
    tag: Tag<T>,
    id: String = "",
) : Container<T>(tag, id)

/**
 * A [CustomComponent] that owns a dynamic set of child containers.
 *
 * Add only fresh, detached children with a unique, nonblank key. Added children survive render reconciliation and
 * are disposed by [removeChild] or when this container is disposed. These methods must be called outside this
 * container's render pass; use the normal DSL for render-owned children.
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
}