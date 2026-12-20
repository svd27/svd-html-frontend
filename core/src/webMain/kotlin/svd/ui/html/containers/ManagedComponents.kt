package svd.ui.html.containers

import kotlin.reflect.KClass

/**
 * Creates or reuses a custom [Container] as a child owned by this container.
 *
 * [id] is a stable managed key, unique among this parent's children (or within the active binding region).
 * Declaring the same key more than once in a single render pass is an error. The factory is called only when no
 * child with this key and type exists, and must return a fresh, detached instance of [componentType]. This
 * overload preserves the tree built by the component's constructor and reuses it without rerendering. The child
 * is disposed with its parent or when it is removed from the managed render.
 *
 * Reusing the key with a different component type is an error. Blank and reserved internal keys are rejected.
 */
fun <C : Container<*>> Container<*>.managedComponent(
    id: String,
    componentType: KClass<out C>,
    create: () -> C,
): C = addManagedComponent(id, componentType, create, init = {}, renderOnReuse = false)

/**
 * Creates or reuses a custom [Container] at this position in the managed render pass, without a stable key.
 * Prefer the keyed overload when the component can be conditionally rendered, reordered, or otherwise needs
 * identity independent of its position.
 */
fun <C : Container<*>> Container<*>.managedComponent(
    componentType: KClass<out C>,
    create: () -> C,
): C = addManagedComponent("", componentType, create, init = {}, renderOnReuse = false, keyRequired = false)

/**
 * Creates or reuses a custom [Container] as a child owned by this container, rerendering its managed content
 * with [init] on each declaration. The factory is called only when no child with this key and type exists, and
 * must return a fresh, detached instance of [componentType].
 *
 * See the factory-only overload when the component builds and owns its child tree in its constructor.
 */
fun <C : Container<*>> Container<*>.managedComponent(
    id: String,
    componentType: KClass<out C>,
    create: () -> C,
    init: C.() -> Unit,
): C = addManagedComponent(id, componentType, create, init, renderOnReuse = true)

/**
 * Creates or reuses an unkeyed custom [Container], rerendering its managed content with [init] on each declaration.
 * Use this overload when the component's identity is tied to its position in the render pass.
 */
fun <C : Container<*>> Container<*>.managedComponent(
    componentType: KClass<out C>,
    create: () -> C,
    init: C.() -> Unit,
): C = addManagedComponent("", componentType, create, init, renderOnReuse = true, keyRequired = false)

private fun <C : Container<*>> Container<*>.addManagedComponent(
    id: String,
    componentType: KClass<out C>,
    create: () -> C,
    init: C.() -> Unit,
    renderOnReuse: Boolean,
    keyRequired: Boolean = true,
): C {
    if (keyRequired) require(id.isNotBlank()) { "Managed component IDs must not be blank" }

    return add(
        id = id,
        containerType = componentType,
        create = {
            create().also { component ->
                check(component::class == componentType) {
                    "The managed component factory must return an instance of the declared component type"
                }
                check(!component.isDisposed && component.managedParent == null && component.element.parentNode == null) {
                    "The managed component factory must return a fresh, detached container"
                }
            }
        },
        init = init,
        renderOnReuse = renderOnReuse,
    )
}