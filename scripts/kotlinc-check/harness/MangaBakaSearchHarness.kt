// Assertions for MangaBaka's public series-search and discovery requests.
import eu.kanade.tachiyomi.data.track.mangabaka.mangaBakaDiscoveryUrl
import eu.kanade.tachiyomi.data.track.mangabaka.mangaBakaSearchUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "PASS" else "FAIL"}  $name: expected=$expected actual=$actual")
}

fun main() {
    val url = mangaBakaSearchUrl("https://api.mangabaka.org/v1/series/search", "Apothecary Diaries")
    val parsed = url.toHttpUrl()

    check("query is preserved", parsed.queryParameter("q"), "Apothecary Diaries")
    check("novels are not excluded", parsed.queryParameter("type_not"), null)
    check("no media-type filter is added", parsed.queryParameter("type"), null)
    check("path stays on series search", parsed.encodedPath, "/v1/series/search")

    val encoded = mangaBakaSearchUrl("https://api.mangabaka.org/v1/series/search", "薬屋のひとりごと & Kusuriya").toHttpUrl()
    check("non-ASCII and reserved characters round-trip", encoded.queryParameter("q"), "薬屋のひとりごと & Kusuriya")

    val discovery = mangaBakaDiscoveryUrl(
        baseUrl = "https://api.mangabaka.org/v1/series/search",
        sortBy = "score_desc",
        query = null,
        page = 2,
        tags = listOf("6"),
        tagsExcluded = listOf("7"),
        genres = listOf("comedy"),
        genresExcluded = listOf("horror"),
        types = listOf("manga"),
        typesExcluded = listOf("novel"),
        statuses = listOf("releasing"),
        statusesExcluded = listOf("hiatus"),
    ).toHttpUrl()

    check("discovery keeps the sort", discovery.queryParameter("sort_by"), "score_desc")
    check("discovery keeps the page", discovery.queryParameter("page"), "2")
    check("a blank query sends no q", discovery.queryParameter("q"), null)
    check("included tags use tag", discovery.queryParameter("tag"), "6")
    check("excluded tags use tag_not", discovery.queryParameter("tag_not"), "7")
    check("included genres use genre", discovery.queryParameter("genre"), "comedy")
    check("excluded genres use genre_not", discovery.queryParameter("genre_not"), "horror")
    check("included types use type", discovery.queryParameter("type"), "manga")
    check("excluded types use type_not", discovery.queryParameter("type_not"), "novel")
    check("included statuses use status", discovery.queryParameter("status"), "releasing")
    check("excluded statuses use status_not", discovery.queryParameter("status_not"), "hiatus")

    println(if (failures == 0) "\nALL PASS" else "\n$failures FAILURES")
    if (failures > 0) kotlin.system.exitProcess(1)
}
