package svd.ui.html.commands

/** Platform used to resolve [KeyModifier.PRIMARY] to Command on macOS and Control elsewhere. */
enum class KeymapPlatform {
    MACOS,
    WINDOWS,
    LINUX,
}

enum class KeyModifier {
    CTRL,
    META,
    ALT,
    SHIFT,
    PRIMARY,
}

/** A normalized key and the modifiers that must be held with it. */
data class KeyStroke(
    val key: String,
    val modifiers: Set<KeyModifier> = emptySet(),
) {
    init {
        require(key.isNotBlank()) { "A key cannot be blank" }
    }
}

/** Browser-independent keyboard event data consumed by the keymap dispatcher. */
data class KeyInput(
    val key: String,
    val ctrl: Boolean = false,
    val meta: Boolean = false,
    val alt: Boolean = false,
    val shift: Boolean = false,
)

data class KeymapBinding(val id: String, val sequence: List<KeyStroke>, val summary: String = "") {
    init {
        require(id.isNotBlank()) { "A keymap binding ID cannot be blank" }
        require(sequence.isNotEmpty()) { "A keymap sequence cannot be empty" }
    }
}

sealed interface KeymapDispatch {
    data object Pending : KeymapDispatch
    data class Execute(val id: String) : KeymapDispatch
}

/** Returns true when this keystroke matches [input] after resolving [KeyModifier.PRIMARY] for [platform]. */
fun KeyStroke.matches(input: KeyInput, platform: KeymapPlatform): Boolean =
    input.toStroke()?.let { normalized(platform) == it } ?: false

private fun KeyInput.toStroke(): KeyStroke? {
    if (key.isBlank()) return null
    val modifiers = buildSet {
        if (ctrl) add(KeyModifier.CTRL)
        if (meta) add(KeyModifier.META)
        if (alt) add(KeyModifier.ALT)
        if (shift) add(KeyModifier.SHIFT)
    }
    return KeyStroke(key.lowercase(), modifiers)
}

private fun KeyStroke.normalized(platform: KeymapPlatform): KeyStroke {
    val normalizedModifiers = modifiers.mapTo(mutableSetOf()) { modifier ->
        when {
            modifier == KeyModifier.PRIMARY && platform == KeymapPlatform.MACOS -> KeyModifier.META
            modifier == KeyModifier.PRIMARY -> KeyModifier.CTRL
            else -> modifier
        }
    }
    return copy(key = key.lowercase(), modifiers = normalizedModifiers)
}

/** Mutable keymap registry with primary-modifier normalization and multi-stroke sequences. */
class KeymapRegistry {
    private val bindings = linkedMapOf<String, KeymapBinding>()
    private var pending = emptyList<KeyStroke>()

    /** Snapshot of registered interactions in their declaration order. */
    val registeredBindings: List<KeymapBinding>
        get() = bindings.values.toList()

    fun register(binding: KeymapBinding): KeymapRegistry {
        pending = emptyList()
        bindings[binding.id] = binding
        return this
    }

    fun unregister(id: String): Boolean {
        pending = emptyList()
        return bindings.remove(id) != null
    }

    /** Returns null for an unbound stroke, [KeymapDispatch.Pending] for a sequence prefix, or its action. */
    fun dispatch(input: KeyInput, platform: KeymapPlatform): KeymapDispatch? {
        val actual = input.toStroke() ?: return null
        val attempted = pending + actual
        val matching = bindings.values.filter { binding ->
            binding.sequence.size >= attempted.size && binding.sequence.take(attempted.size)
                .map { it.normalized(platform) } == attempted
        }

        if (matching.isEmpty() && pending.isNotEmpty()) {
            pending = emptyList()
            return dispatch(input, platform)
        }
        if (matching.isEmpty()) return null

        val exact = matching.firstOrNull { it.sequence.size == attempted.size }
        if (exact != null) {
            pending = emptyList()
            return KeymapDispatch.Execute(exact.id)
        }

        pending = attempted
        return KeymapDispatch.Pending
    }

    fun clearPending() {
        pending = emptyList()
    }
}