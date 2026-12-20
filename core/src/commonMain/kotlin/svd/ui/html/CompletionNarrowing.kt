package svd.ui.html

/** The best kind of match found for a completion candidate. Earlier entries have higher ranking. */
enum class CompletionMatchKind {
    PREFIX,
    WORD_START,
    SUBSTRING,
    SUBSEQUENCE,
}

/** A candidate returned by [narrowCompletionItems], including its stable key and match rank. */
data class NarrowedCompletion<T>(
    val item: T,
    val key: String,
    val label: String,
    val group: String?,
    val matchKind: CompletionMatchKind,
)

/** A ranked section of completion candidates. A `null` label represents the ungrouped section. */
data class CompletionGroup<T>(
    val label: String?,
    val items: List<NarrowedCompletion<T>>,
)

/**
 * The active text range to replace when a completion is selected. [endExclusive] follows Kotlin's usual
 * half-open range convention, and [query] is the text used to narrow the candidates.
 */
data class CompletionSpan(
    val start: Int,
    val endExclusive: Int,
    val query: String,
)

/**
 * Narrows [items] by label and optional keywords, then groups and caps the results. Matching is case-insensitive
 * and ranked by label/keyword prefix, word start, substring, and finally fuzzy subsequence. Ties preserve source
 * order within each group, and groups follow the order of their highest-ranked match. [keyOf] must return a unique
 * stable key for each item.
 * An empty query returns the first [maxResults] items in source order.
 */
fun <T> narrowCompletionItems(
    items: Iterable<T>,
    query: String,
    keyOf: (T) -> String,
    labelOf: (T) -> String,
    groupOf: (T) -> String? = { null },
    keywordsOf: (T) -> Iterable<String> = { emptyList() },
    maxResults: Int = 10,
): List<CompletionGroup<T>> {
    require(maxResults >= 0) { "The maximum completion result count cannot be negative" }

    val seenKeys = mutableSetOf<String>()
    val candidates = items.mapIndexedNotNull { index, item ->
        val key = keyOf(item)
        require(seenKeys.add(key)) { "Completion keys must be unique: $key" }

        val label = labelOf(item)
        val group = groupOf(item)
        val searchableText = sequenceOf(label).plus(keywordsOf(item).asSequence()).toList()
        val matchKind = completionMatchKind(searchableText, query) ?: return@mapIndexedNotNull null

        IndexedCompletion(
            index = index,
            result = NarrowedCompletion(item, key, label, group, matchKind),
        )
    }

    val grouped = linkedMapOf<String?, MutableList<NarrowedCompletion<T>>>()
    candidates
        .sortedWith(compareBy<IndexedCompletion<T>> { it.result.matchKind.ordinal }.thenBy { it.index })
        .take(maxResults)
        .forEach { candidate ->
            grouped.getOrPut(candidate.result.group) { mutableListOf() }.add(candidate.result)
        }

    return grouped.map { (label, groupItems) -> CompletionGroup(label, groupItems) }
}

/** Moves an active completion index by one item, wrapping or clamping at the list boundary. */
fun moveCompletionActiveIndex(
    activeIndex: Int,
    itemCount: Int,
    direction: Int,
    wrap: Boolean = true,
): Int? {
    require(direction == -1 || direction == 1) { "Completion movement direction must be -1 or 1" }
    if (itemCount <= 0) return null

    val currentIndex = activeIndex.takeIf { it in 0 until itemCount }
        ?: return if (direction > 0) 0 else itemCount - 1
    val nextIndex = currentIndex + direction

    return when {
        nextIndex in 0 until itemCount -> nextIndex
        wrap && direction > 0 -> 0
        wrap -> itemCount - 1
        else -> currentIndex
    }
}

private data class IndexedCompletion<T>(
    val index: Int,
    val result: NarrowedCompletion<T>,
)

private fun completionMatchKind(searchableText: List<String>, query: String): CompletionMatchKind? {
    if (query.isEmpty()) return CompletionMatchKind.PREFIX
    if (searchableText.any { it.startsWith(query, ignoreCase = true) }) return CompletionMatchKind.PREFIX
    if (searchableText.any { it.hasWordStartingWith(query) }) return CompletionMatchKind.WORD_START
    if (searchableText.any { it.contains(query, ignoreCase = true) }) return CompletionMatchKind.SUBSTRING
    if (searchableText.any { it.containsAsSubsequence(query) }) return CompletionMatchKind.SUBSEQUENCE
    return null
}

private fun String.hasWordStartingWith(query: String): Boolean = indices.any { index ->
    (index == 0 || !this[index - 1].isLetterOrDigit()) &&
        regionMatches(index, query, 0, query.length, ignoreCase = true)
}

private fun String.containsAsSubsequence(query: String): Boolean {
    var queryIndex = 0
    for (character in this) {
        if (character.equals(query[queryIndex], ignoreCase = true)) {
            queryIndex++
            if (queryIndex == query.length) return true
        }
    }
    return false
}