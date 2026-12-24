import eu.kanade.tachiyomi.ui.browse.feed.FeedEnhancements
import tachiyomi.domain.manga.model.Manga

private fun check(condition: Boolean, message: String) {
    if (!condition) error(message)
}

private fun manga(id: Long, title: String, genre: List<String> = emptyList()): Manga =
    Manga.create().copy(id = id, ogTitle = title, ogGenre = genre, source = 1L + (id % 7))

fun main() {
    // Normalization semantics must stay intact: Unicode letters/digits, case folding and punctuation.
    val keys = listOf(
        manga(1, "One Piece!") to manga(2, "one   piece"),
        manga(3, "Boku no Hero — Academia") to manga(4, "BOKU NO HERO ACADEMIA"),
        manga(5, "Hmm Ⅳ: ½") to manga(6, "hmm Ⅳ ½"),
    )
    for ((left, right) in keys) {
        check(
            FeedEnhancements.identityKey(left) == FeedEnhancements.identityKey(right),
            "normalization diverged for ${left.title} vs ${right.title}",
        )
    }
    check(
        FeedEnhancements.identityKey(manga(7, "One Piece")) !=
            FeedEnhancements.identityKey(manga(8, "One Punch Man")),
        "distinct titles collapsed",
    )

    // The 2026-12-23 ANR: FeedViewModel.recomputeEnhancementLists ran on the main looper and
    // compiled a fresh ICU regex for every normalization in Suggestions.build. A large library plus
    // a multi-feed page made the number of compilations quadratic in the page/seeds; with one
    // compiled pattern and precomputed seed tokens this is several times faster on a desktop JVM
    // (and far more on Android's ICU regex engine).
    FeedEnhancements.Suggestions.build(
        listOf(manga(1L, "Warmup Story")),
        listOf(manga(2L, "Warmup Library")),
        listOf("Warmup History"),
    )
    val library = (0 until 1200).map { i ->
        manga(i.toLong(), "Library Series $i Vol $i", genre = listOf("Action", "Fantasy"))
    }
    val history = (0 until 600).map { i -> "Read Title $i Chapter $i" }
    val candidates = (0 until 600).map { i ->
        manga(10000L + i, "Feed Candidate $i: The Story of $i!", genre = listOf("Action"))
    }

    val start = System.nanoTime()
    val sections = FeedEnhancements.Suggestions.build(candidates, library, history)
    val elapsedMs = (System.nanoTime() - start) / 1_000_000L
    val suggestionCount = sections.flatMap { it.suggestions }.size
    println("ok: Suggestions.build(600 candidates, 1800 seeds) = ${elapsedMs}ms, $suggestionCount suggestions")
    check(elapsedMs < 1_200L, "Suggestions.build took ${elapsedMs}ms; regex-per-call ANR regression")
    check(suggestionCount == 8, "expected 8 source-affinity suggestions, got $suggestionCount")
}
