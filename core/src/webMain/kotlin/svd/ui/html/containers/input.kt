@file:OptIn(ExperimentalWasmJsInterop::class)

package svd.ui.html.containers

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import svd.ui.html.Tag
import web.events.Event
import web.events.EventType
import web.events.addEventListener
import web.events.removeEventListener
import web.html.HTMLInputElement
import web.html.HTMLLabelElement
import web.html.HTMLOptionElement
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

    /**
     * Synchronizes this control's [value] with [values] in both directions.
     *
     * State emissions update the DOM value only when it differs, so the cursor is not moved when the state
     * already reflects what the user typed. User edits invoke [onValueChange] on `input` for [InputContainer]
     * implementations (such as [TextInput] and [TextArea]) and on `change` for other controls (such as [Select]).
     * Older state echoes arriving before [onValueChange] is processed are ignored so in-flight typing is not
     * overwritten, while external state changes (for example applying an AI proposal) still update the control.
     *
     * The binding is reconciled by control identity and event role, so it is safe inside re-running render blocks
     * such as `bindContent`. The receiver must be a [Container].
     */
    fun bindValue(values: Flow<String>, onValueChange: (String) -> Unit) {
        val control = this as? Container<*> ?: error("Two-way value binding requires a Container")
        val eventType = if (this is InputContainer<*>) inputEventType else changeEventType
        control.bindTwoWayValue(values, eventType, { value }, { value = it }, { value }, onValueChange)
    }
}

interface TypedContainer<T: HTMLElement,U: Any> : ValueContainer<T> {
    var typeValue : U
        get() = convertTo(value)?: error("Invalid value")
        set(v) { value = convert(v) }
    fun convertTo(s: String): U?
    fun convert(t: U): String

    fun bindValue(values: Flow<U>)
    fun typedChangeFlow(): Flow<U> = valueChangesFlow().mapNotNull(::convertTo)

    /**
     * Synchronizes this control's typed value with [values] in both directions using [convert] and [convertTo].
     * User edits are sent on `change` events; unparseable intermediate values (where [convertTo] returns `null`)
     * are ignored. The binding is reconciled and must be installed on a [Container].
     */
    fun bindTypedValue(values: Flow<U>, onValueChange: (U) -> Unit) {
        val control = this as? Container<*> ?: error("Two-way value binding requires a Container")
        control.bindTwoWayValue(
            values,
            changeEventType,
            { convertTo(value) },
            { value = convert(it) },
            { convertTo(value) },
            onValueChange,
        )
    }
}

interface InputContainer<T: HTMLElement> : ValueContainer<T> {
    fun valueInputFlow(): Flow<InputEvent>
    fun valueKeyFlow(): Flow<KeyboardEvent>

    /**
     * Two-way value binding that reports edits on `input` events as the user types when [immediate] is true
     * (the default), or on committed `change` events when [immediate] is false.
     */
    fun bindInputValue(values: Flow<String>, onValueChange: (String) -> Unit, immediate: Boolean = true) {
        val control = this as? Container<*> ?: error("Two-way value binding requires a Container")
        control.bindTwoWayValue(
            values,
            if (immediate) inputEventType else changeEventType,
            { value },
            { value = it },
            { value },
            onValueChange,
        )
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

/** A typed HTML label whose [htmlFor] property associates it with a form control. */
class Label(id: String = "") : Container<HTMLLabelElement>(Tag.Label, id) {
    var htmlFor: String
        get() = element.getAttribute("for").orEmpty()
        set(value) {
            element.setAttribute("for", value)
        }
}

/** Adds a managed HTML `<label>` with an optional stable identifier. */
fun <T : HTMLElement> Container<T>.label(id: String = "", init: Label.() -> Unit = {}): Label =
    add(id, Label::class, ::Label, init)

/** A typed HTML option for building dynamic select contents. */
class Option(id: String = "") : Container<HTMLOptionElement>(Tag.Option, id) {
    var value: String
        get() = element.value
        set(value) {
            element.value = value
        }

    var disabled: Boolean
        get() = element.disabled
        set(value) {
            element.disabled = value
        }
}

/** Adds a managed HTML `<option>` to a select. */
fun <T : HTMLElement> Container<T>.option(id: String = "", init: Option.() -> Unit = {}): Option =
    add(id, Option::class, ::Option, init)

class Checkbox(id: String = "") : Input(InputType.CHECKBOX, id) {
    var checked: Boolean
        get() = element.checked
        set(value) {
            element.checked = value
        }
}

fun <T : HTMLElement> Container<T>.checkbox(id: String = "", init: Checkbox.() -> Unit = {}): Checkbox =
    add(id, Checkbox::class, ::Checkbox, init)

/**
 * Synchronizes this checkbox's [Checkbox.checked] state with [values] in both directions, reporting user toggles
 * via [onCheckedChange] on `change` events. The binding is reconciled and must be installed on a [Container].
 */
fun Checkbox.bindChecked(values: Flow<Boolean>, onCheckedChange: (Boolean) -> Unit) {
    bindTwoWayValue(values, changeEventType, { checked }, { checked = it }, { checked }, onCheckedChange)
}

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

/**
 * A select whose options and values are scoped to one enum type.
 *
 * Set [multiple] to use the native multi-select behavior and [selectedValues] to read or update the selected enum
 * values. [typeValue] and [typedChangeFlow] remain convenient for single-selection use.
 */
class EnumSelect<E : Enum<E>> internal constructor(
    id: String,
    values: List<E>,
    multiple: Boolean,
    optionLabel: (E) -> String,
    optionDisabled: (E) -> Boolean,
) : Select(id), TypedContainer<HTMLSelectElement, E> {
    private val optionsByValue = linkedMapOf<E, EnumSelectOption<E>>()

    var multiple: Boolean = multiple
        set(value) {
            require(value || selectedValues.size <= 1) { "A single-select cannot keep multiple selected values" }
            field = value
            element.multiple = value
        }

    /** The enum values currently selected in this control. */
    var selectedValues: Set<E>
        get() = optionsByValue.filterValues { it.element.selected }.keys
        set(values) {
            require(values.all(optionsByValue::containsKey)) { "Selected values must have an option in this select" }
            require(multiple || values.size <= 1) { "A single-select can have at most one selected value" }
            optionsByValue.forEach { (value, option) -> option.element.selected = value in values }
        }

    init {
        require(values.isNotEmpty()) { "An enum select must have at least one option" }
        require(values.distinct().size == values.size) { "Enum select options must be unique" }
        element.multiple = multiple
        values.forEach { value ->
            optionsByValue[value] = add(EnumSelectOption(value, optionLabel(value), optionDisabled(value))) {}
        }
    }

    override fun convertTo(s: String): E? = optionsByValue.keys.firstOrNull { it.name == s }

    override fun convert(t: E): String = t.name

    override fun bindValue(values: Flow<E>) {
        bindValues(values.map(::convert)) { value = it }
    }

    /** Emits the selected set whenever the user commits a selection change. */
    fun selectedValuesChangesFlow(): Flow<Set<E>> = valueChangesFlow().map { selectedValues }

    /** Binds a flow of selected enum sets to this control. */
    fun bindSelectedValues(values: Flow<Set<E>>) = bindValues(values) { selectedValues = it }

    /**
     * Synchronizes [selectedValues] with [values] in both directions, reporting user selection changes via
     * [onSelectionChange] on `change` events. The binding is reconciled.
     */
    fun bindSelectedValues(values: Flow<Set<E>>, onSelectionChange: (Set<E>) -> Unit) {
        bindTwoWayValue(
            values,
            changeEventType,
            { selectedValues },
            { selectedValues = it },
            { selectedValues },
            onSelectionChange,
        )
    }
}

private class EnumSelectOption<E : Enum<E>>(
    value: E,
    label: String,
    disabled: Boolean,
) : Container<web.html.HTMLOptionElement>(Tag.Option, "") {
    init {
        element.value = value.name
        element.textContent = label
        element.disabled = disabled
    }
}

/** Creates an enum select with an option for each value in [values]. */
fun <E : Enum<E>> Container<*>.enumSelect(
    values: List<E>,
    id: String = "",
    multiple: Boolean = false,
    optionLabel: (E) -> String = { it.name },
    optionDisabled: (E) -> Boolean = { false },
    init: EnumSelect<E>.() -> Unit = {},
): EnumSelect<E> = add(EnumSelect(id, values, multiple, optionLabel, optionDisabled), init)

/** Creates an enum select with an option for every value of [E]. */
inline fun <reified E : Enum<E>> Container<*>.enumSelect(
    id: String = "",
    multiple: Boolean = false,
    noinline optionLabel: (E) -> String = { it.name },
    noinline optionDisabled: (E) -> Boolean = { false },
    noinline init: EnumSelect<E>.() -> Unit = {},
): EnumSelect<E> = enumSelect(
    values = enumValues<E>().toList(),
    id = id,
    multiple = multiple,
    optionLabel = optionLabel,
    optionDisabled = optionDisabled,
    init = init,
)

class TypedSelect<T: Any>(id: String = "", val convertFrom: (String) -> T?, val to: (T) -> String={it.toString()}) : Select(id), TypedContainer<HTMLSelectElement,T> {
    override fun convertTo(s: String): T? = convertFrom(s)
    override fun convert(t: T): String = to(t)

    override fun bindValue(values: Flow<T>)  {bindValues(values = values.map { convert(it) } ) {value = it}}
}

fun<T: HTMLElement, U: Any> Container<T>.select(id: String="", convertFrom: (String) -> U?, convertTo: (U) -> String = {it.toString()}, init: Select.() -> Unit): TypedSelect<U> = add(TypedSelect<U>(id, convertFrom, convertTo), init)
fun <T : HTMLElement> Container<T>.select(init: Select.() -> Unit): Select = add(Select(), init)

/** Adds a managed untyped `<select>` with a stable identifier. */
fun <T : HTMLElement> Container<T>.select(id: String, init: Select.() -> Unit = {}): Select =
    add(id, Select::class, ::Select, init)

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

/** Adds a managed HTML `<textarea>` with an optional stable identifier. */
fun <T : HTMLElement> Container<T>.textArea(id: String = "", init: TextArea.() -> Unit = {}): TextArea =
    add(TextArea(id), init)

private data class TwoWayValueRole(val eventType: EventType<Event>)

private fun <C, V : Any> C.bindTwoWayValue(
    values: Flow<V>,
    eventType: EventType<Event>,
    readValue: () -> V?,
    writeValue: (V) -> Unit,
    parseEventValue: () -> V?,
    onValueChange: (V) -> Unit,
) where C : Container<*> {
    registerBinding(
        role = TwoWayValueRole(eventType),
        create = { scope ->
            TwoWayValueBinding(
                scope = scope,
                attach = { listener -> element.addEventListener(eventType, listener) },
                detach = { listener -> element.removeEventListener(eventType, listener) },
                readValue = readValue,
                writeValue = writeValue,
                parseEventValue = parseEventValue,
            ).also { it.bind(values, onValueChange) }
        },
        refresh = { binding ->
            @Suppress("UNCHECKED_CAST")
            (binding as TwoWayValueBinding<V>).bind(values, onValueChange)
        },
    )
}

private class TwoWayValueBinding<V : Any>(
    scope: CoroutineScope,
    attach: (listener: (Event) -> Unit) -> Unit,
    private val detach: (listener: (Event) -> Unit) -> Unit,
    private val readValue: () -> V?,
    private val writeValue: (V) -> Unit,
    private val parseEventValue: () -> V?,
) : BindingHandle {
    private val bindingScope = scope
    private var values: Flow<V> = emptyFlow()
    private var onValueChange: (V) -> Unit = {}
    private var collectJob: Job? = null
    private var hasPending = false
    private var pendingValue: V? = null
    private var hasFlowValue = false
    private var lastFlowValue: V? = null
    private var disposed = false

    private val listener: (Event) -> Unit = {
        if (!disposed) {
            val parsed = parseEventValue()
            if (parsed != null) {
                pendingValue = parsed
                hasPending = true
                onValueChange(parsed)
            }
        }
    }

    init {
        attach(listener)
    }

    fun bind(flow: Flow<V>, onChange: (V) -> Unit) {
        if (disposed) return
        onValueChange = onChange
        if (values !== flow) {
            values = flow
            hasPending = false
            pendingValue = null
            hasFlowValue = false
            lastFlowValue = null
            collectJob?.cancel()
            collectJob = bindingScope.launch {
                flow.collect { incoming ->
                    val previous = lastFlowValue
                    val hadPrevious = hasFlowValue
                    lastFlowValue = incoming
                    hasFlowValue = true
                    when {
                        hasPending && incoming == pendingValue -> {
                            hasPending = false
                            pendingValue = null
                        }
                        hasPending && hadPrevious && incoming == previous -> Unit
                        else -> {
                            hasPending = false
                            pendingValue = null
                            if (readValue() != incoming) writeValue(incoming)
                        }
                    }
                }
            }
        }
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        collectJob?.cancel()
        collectJob = null
        detach(listener)
    }
}

