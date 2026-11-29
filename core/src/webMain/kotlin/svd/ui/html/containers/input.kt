@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import svd.ui.html.Tag
import web.html.HTMLInputElement
import web.html.HTMLElement
import web.html.InputType as WebInputType
import kotlin.js.toJsString
import kotlin.js.unsafeCast

interface ValueContainer<T: HTMLElement> : IContainer<T> {
    var value: String

    fun valueChangesFlow(): Flow<String> = eventFlow("input").map { value }

    fun bindValue(values: Flow<String>) {
        bindValues(values) { value = it }
    }
}

enum class InputType(val htmlValue: String) {
    BUTTON("button"),
    CHECKBOX("checkbox"),
    COLOR("color"),
    DATE("date"),
    DATETIME_LOCAL("datetime-local"),
    EMAIL("email"),
    FILE("file"),
    HIDDEN("hidden"),
    IMAGE("image"),
    MONTH("month"),
    NUMBER("number"),
    PASSWORD("password"),
    RADIO("radio"),
    RANGE("range"),
    RESET("reset"),
    SEARCH("search"),
    SUBMIT("submit"),
    TEL("tel"),
    TEXT("text"),
    TIME("time"),
    URL("url"),
    WEEK("week")
}

abstract class Input(type: InputType) : Container<HTMLInputElement>(Tag.Input), ValueContainer<HTMLInputElement> {
    var type: InputType = type
        set(value) {
            field = value
            element.type = value.htmlValue.toJsString().unsafeCast<WebInputType>()
        }

    init {
        element.type = type.htmlValue.toJsString().unsafeCast<WebInputType>()
    }

    override var value: String
        get() = element.value
        set(value) {
            element.value = value
        }

}

class TextInput() : Input(InputType.TEXT)

fun <T : HTMLElement> Container<T>.textInput(init: TextInput.() -> Unit): TextInput = TextInput().let { child ->
    add(child, init)
    child
}

class PasswordInput() : Input(InputType.PASSWORD)

fun <T : HTMLElement> Container<T>.passwordInput(init: PasswordInput.() -> Unit): PasswordInput =
    PasswordInput().let { child ->
        add(child, init)
        child
    }

