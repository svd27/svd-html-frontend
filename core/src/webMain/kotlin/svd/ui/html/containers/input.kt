@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import svd.ui.html.Tag
import web.html.HTMLInputElement
import web.html.HTMLSelectElement
import web.html.HTMLTextAreaElement
import web.html.HTMLElement
import web.input.InputEvent
import web.keyboard.KeyboardEvent
import web.html.InputType as WebInputType
import kotlin.js.toJsString
import kotlin.js.unsafeCast

interface ValueContainer<T: HTMLElement> {
    var value: String

    fun constraintValidationError(): String? = null

    fun valueChangesFlow(): Flow<String>

    fun bindValue(values: Flow<String>)
}

interface TypedContainer<T: HTMLElement,U: Any> : ValueContainer<T> {
    var typeValue : U
        get() = convertTo(value)?: error("Invalid value")
        set(v) { value = convert(v) }
    fun convertTo(s: String): U?
    fun convert(t: U): String

    fun bindValue(values: Flow<U>)
    fun typedChangeFlow(): Flow<U> = valueChangesFlow().mapNotNull(::convertTo)
}

interface InputContainer<T: HTMLElement> : ValueContainer<T> {
    fun valueInputFlow(): Flow<InputEvent>
    fun valueKeyFlow(): Flow<KeyboardEvent>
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

abstract class Input(type: InputType, id: String = "") : Container<HTMLInputElement>(Tag.Input, id),
    InputContainer<HTMLInputElement> {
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

    override fun constraintValidationError(): String? =
        if (element.checkValidity()) null else element.validationMessage

    override fun valueChangesFlow(): Flow<String> = mappedEventFlow("change") { value }

    override  fun valueInputFlow(): Flow<InputEvent> = mappedEventFlow("input") {
        it as? InputEvent?: error("Input event is not a KeyboardEvent")
    }

    override fun valueKeyFlow(): Flow<KeyboardEvent> = mappedEventFlow("keydown") {
        it as? KeyboardEvent?: error("Input event is not a KeyboardEvent")
    }

    override fun bindValue(values: Flow<String>) {
        bindValues(values) { value = it }
    }

}

class TextInput(id: String = "") : Input(InputType.TEXT, id)

fun <T : HTMLElement> Container<T>.textInput(id: String = "", init: TextInput.() -> Unit = {}): TextInput =
    add(id, TextInput::class, ::TextInput, init)

class PasswordInput(id: String = "") : Input(InputType.PASSWORD, id)

fun <T : HTMLElement> Container<T>.passwordInput(init: PasswordInput.() -> Unit): PasswordInput =
    add(PasswordInput(), init)

open class Select(id: String = "") : Container<HTMLSelectElement>(Tag.Select, id), ValueContainer<HTMLSelectElement> {
    override var value: String
        get() = element.value
        set(value) {
            element.value = value
        }

    override fun constraintValidationError(): String? =
        if (element.checkValidity()) null else element.validationMessage

    override fun valueChangesFlow(): Flow<String> = mappedEventFlow("change") { value }

    override fun bindValue(values: Flow<String>) = bindValues(values) { value = it }
}

class TypedSelect<T: Any>(id: String = "", val convertFrom: (String) -> T?, val to: (T) -> String={it.toString()}) : Select(id), TypedContainer<HTMLSelectElement,T> {
    override fun convertTo(s: String): T? = convertFrom(s)
    override fun convert(t: T): String = to(t)

    override fun bindValue(values: Flow<T>)  {bindValues(values = values.map { convert(it) } ) {value = it}}
}

fun<T: HTMLElement, U: Any> Container<T>.select(id: String="", convertFrom: (String) -> U?, convertTo: (U) -> String = {it.toString()}, init: Select.() -> Unit): TypedSelect<U> = add(TypedSelect<U>(id, convertFrom, convertTo), init)
fun <T : HTMLElement> Container<T>.select(init: Select.() -> Unit): Select = add(Select(), init)

class TextArea(id: String = "") : Container<HTMLTextAreaElement>(Tag.Textarea, id),
    InputContainer<HTMLTextAreaElement> {
    override var value: String
        get() = element.value
        set(value) {
            element.value = value
        }

    override fun constraintValidationError(): String? =
        if (element.checkValidity()) null else element.validationMessage

    override fun valueInputFlow(): Flow<InputEvent> = eventFlow("input").mapNotNull { it as? InputEvent? }

    override fun valueKeyFlow(): Flow<KeyboardEvent> = eventFlow("keydown").mapNotNull { it as? KeyboardEvent? }

    override fun valueChangesFlow(): Flow<String> = mappedEventFlow("change") { value }

    override fun bindValue(values: Flow<String>) = bindValues(values) { value = it }
}

fun <T : HTMLElement> Container<T>.textArea(init: TextArea.() -> Unit): TextArea = add(TextArea(), init)

