package svd.ui.html

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private data class Candidate(
    val key: String,
    val label: String,
    val group: String,
    val keywords: List<String> = emptyList(),
)

class CompletionNarrowingTest : FunSpec({
    val candidates = listOf(
        Candidate("prefix", "Alpine", "Places"),
        Candidate("word", "Fresh Alpha", "People"),
        Candidate("substring", "Coralpine", "Places"),
        Candidate("subsequence", "a-x-l-x-p", "People"),
        Candidate("keyword", "Sea", "Places", listOf("Alpaca")),
    )

    fun narrow(query: String, maxResults: Int = 10) = narrowCompletionItems(
        items = candidates,
        query = query,
        keyOf = Candidate::key,
        labelOf = Candidate::label,
        groupOf = Candidate::group,
        keywordsOf = Candidate::keywords,
        maxResults = maxResults,
    )

    test("ranks prefix, word-start, substring, and fuzzy subsequence matches") {
        val results = narrowCompletionItems(
            items = candidates,
            query = "alp",
            keyOf = Candidate::key,
            labelOf = Candidate::label,
            keywordsOf = Candidate::keywords,
        ).flatMap { it.items }

        results.map { it.key } shouldContainExactly listOf("prefix", "keyword", "word", "substring", "subsequence")
        results.map { it.matchKind } shouldContainExactly listOf(
            CompletionMatchKind.PREFIX,
            CompletionMatchKind.PREFIX,
            CompletionMatchKind.WORD_START,
            CompletionMatchKind.SUBSTRING,
            CompletionMatchKind.SUBSEQUENCE,
        )
    }

    test("keeps input order for equal ranks and orders groups by their first ranked result") {
        val values = listOf(
            Candidate("first", "Alpha", "People"),
            Candidate("second", "Alpine", "People"),
            Candidate("third", "Almanac", "Places"),
        )

        val groups = narrowCompletionItems(values, "al", Candidate::key, Candidate::label, Candidate::group)

        groups.map { it.label } shouldContainExactly listOf("People", "Places")
        groups.flatMap { it.items }.map { it.key } shouldContainExactly listOf("first", "second", "third")
    }

    test("caps visible results across grouped sections") {
        val results = narrowCompletionItems(
            items = candidates,
            query = "alp",
            keyOf = Candidate::key,
            labelOf = Candidate::label,
            keywordsOf = Candidate::keywords,
            maxResults = 3,
        )

        results.flatMap { it.items }.map { it.key } shouldContainExactly listOf("prefix", "keyword", "word")
    }

    test("empty queries preserve source order and zero results are supported") {
        narrow("").map { group -> group.items.map { it.key } } shouldContainExactly listOf(
            listOf("prefix", "substring", "keyword"),
            listOf("word", "subsequence"),
        )
        narrow("alp", maxResults = 0) shouldBe emptyList()
    }

    test("requires unique keys and a nonnegative result limit") {
        shouldThrow<IllegalArgumentException> {
            narrowCompletionItems(listOf("one", "two"), "", { "same" }, { it })
        }
        shouldThrow<IllegalArgumentException> {
            narrowCompletionItems(listOf("one"), "", { it }, { it }, maxResults = -1)
        }
    }

    test("moves active indices with wrap and clamp behavior") {
        moveCompletionActiveIndex(-1, 3, 1) shouldBe 0
        moveCompletionActiveIndex(-1, 3, -1) shouldBe 2
        moveCompletionActiveIndex(2, 3, 1) shouldBe 0
        moveCompletionActiveIndex(0, 3, -1) shouldBe 2
        moveCompletionActiveIndex(2, 3, 1, wrap = false) shouldBe 2
        moveCompletionActiveIndex(0, 3, -1, wrap = false) shouldBe 0
        moveCompletionActiveIndex(0, 0, 1) shouldBe null
        shouldThrow<IllegalArgumentException> { moveCompletionActiveIndex(0, 1, 0) }
    }
})