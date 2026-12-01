@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlinx.coroutines.flow.Flow
import svd.ui.html.Color
import web.cssom.ClassName
import web.html.HTMLElement

var Container<*>.className: String
    get() = element.className.toString()
    set(value) {
        element.className = value.toJsString().unsafeCast<ClassName>()
    }

fun Container<*>.hasClass(className: String): Boolean =
    element.classList.contains(className.toJsString().unsafeCast<ClassName>())

fun Container<*>.addClass(vararg className: String) =
    className.forEach { element.classList.add(it.toJsString().unsafeCast<ClassName>()) }

fun Container<*>.removeClass(vararg className: String) =
    className.forEach { element.classList.remove(it.toJsString().unsafeCast<ClassName>()) }

fun <T : HTMLElement, U> Container<T>.bindAttribute(
    name: String,
    values: Flow<U>,
    valueToString: Container<T>.(U) -> String? = { value -> value?.toString() }
) {
    bindValues(values) { value ->
        valueToString(value)?.let { element.setAttribute(name, it) }
            ?: element.removeAttribute(name)
    }
}

fun <T : HTMLElement, U> Container<T>.bindStyle(
    property: String,
    values: Flow<U>,
    valueToString: (U) -> String? = { value -> value?.toString() }
) {
    bindValues(values) { value ->
        valueToString(value)?.let { element.style.setProperty(property, it) }
            ?: element.style.removeProperty(property)
    }
}

fun Container<*>.bindBackgroundColor(values: Flow<Color?>) {
    bindStyle("background-color", values) { color -> color?.cssValue }
}