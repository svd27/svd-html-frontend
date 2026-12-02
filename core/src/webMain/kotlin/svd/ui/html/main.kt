package svd.ui.html

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import svd.ui.html.containers.Container
import svd.ui.html.containers.Div
import web.dom.ElementId
import web.dom.document
import web.mutation.MutationObserverInit

@ExperimentalWasmJsInterop
class Application private constructor(
    id: String,
    rootFactory: () -> Container<*>,
    initializeRoot: suspend (Container<*>) -> Unit
) {
    constructor(id: String, init: suspend Container<*>.() -> Unit) : this(id, ::Div, { it.init() })

    init {
        val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

        coroutineScope.launch {
            val root = document.getElementById(ElementId(id))
            root?.let {
                rootFactory().apply {
                    element.addChildId("root")
                    it.appendChild(element)
                    provideCoroutineScope(coroutineScope)

                    initializeRoot(this)
                }
            }
        }
    }

    companion object {
        internal fun <T : Container<*>> withRoot(
            id: String,
            rootFactory: () -> T,
            init: suspend T.() -> Unit
        ): Application {
            val initializeRoot: suspend (Container<*>) -> Unit = { root ->
                @Suppress("UNCHECKED_CAST")
                init(root as T)
            }
            return Application(id, { rootFactory() }, initializeRoot)
        }
    }
}

@ExperimentalWasmJsInterop
fun <T : Container<*>> Application(
    id: String,
    rootFactory: () -> T,
    init: suspend T.() -> Unit
): Application = Application.withRoot(id, rootFactory, init)

@OptIn(ExperimentalWasmJsInterop::class)
private fun emptyMutationObserverInit(): MutationObserverInit = js("({})")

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

