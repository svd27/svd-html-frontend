package svd.ui.html

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import svd.ui.html.containers.Container
import svd.ui.html.containers.Div
import web.dom.ElementId
import web.dom.Node
import web.dom.document
import web.mutation.MutationObserver
import web.mutation.MutationObserverInit

@ExperimentalWasmJsInterop
class Application(id: String, init: suspend Container<*>.() -> Unit) {
    init {
        val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        coroutineScope.launch {
            val root = document.getElementById(ElementId(id))
            root?.let {
                Div().apply {
                    element.addChildId("root")
                    root.appendChild(this.element)
                    provideCoroutineScope(coroutineScope)

                    this.init()
                }
            }
        }
    }
}

@OptIn(ExperimentalWasmJsInterop::class)
private fun emptyMutationObserverInit(): MutationObserverInit = js("{}")

fun mutationObserverInit(
    childList: Boolean = false,
    subtree: Boolean = false,
    attributes: Boolean? = null,
    characterData: Boolean? = null
): MutationObserverInit {
    val options = emptyMutationObserverInit()
    options.childList = childList
    options.subtree = subtree
    if (attributes != null) options.attributes = attributes
    if (characterData != null) options.characterData = characterData
    return options
}

