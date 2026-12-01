@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import js.reflect.Reflect
import js.string.JsStrings.toKotlinString
import web.cssom.ClassName
import web.dom.DOMStringMap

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

val Container<*>.data : DOMStringMap
  get() = element.dataset

fun Container<*>.setData(name: String, value: String) {
    element.dataset[name.toJsString()] = value.toJsString()
}

fun Container<*>.getData(name: String): String? = element.dataset[name.toJsString()]?.toKotlinString()

fun Container<*>.removeData(name: String) = run { Reflect.deleteProperty(data, name)}

fun Container<*>.hasData(name: String) : Boolean = run { getData(name) != null}