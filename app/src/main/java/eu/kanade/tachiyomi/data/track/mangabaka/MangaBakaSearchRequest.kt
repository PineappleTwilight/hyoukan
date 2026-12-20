package eu.kanade.tachiyomi.data.track.mangabaka

import okhttp3.HttpUrl.Companion.toHttpUrl

/** The public MangaBaka series-search request, separated from the Android-bound API client. */
internal fun mangaBakaSearchUrl(baseUrl: String, query: String): String = baseUrl.toHttpUrl().newBuilder()
    .addQueryParameter("q", query)
    .build()
    .toString()

// KMK --> Discovery: the same public search endpoint, ordered and paged. `sort_by` values are
// MangaBaka's own (trending_7d, popularity_desc, score_desc, relevance_desc). Each filter sends
// its included values as the plain parameter and its excluded ones as the `_not` variant.
internal fun mangaBakaDiscoveryUrl(
    baseUrl: String,
    sortBy: String,
    query: String?,
    page: Int,
    limit: Int = 30,
    tags: List<String> = emptyList(),
    tagsExcluded: List<String> = emptyList(),
    genres: List<String> = emptyList(),
    genresExcluded: List<String> = emptyList(),
    types: List<String> = emptyList(),
    typesExcluded: List<String> = emptyList(),
    statuses: List<String> = emptyList(),
    statusesExcluded: List<String> = emptyList(),
): String = baseUrl.toHttpUrl().newBuilder().apply {
    if (!query.isNullOrBlank()) addQueryParameter("q", query)
    addQueryParameter("sort_by", sortBy)
    addQueryParameter("page", page.toString())
    addQueryParameter("limit", limit.toString())
    tags.forEach { addQueryParameter("tag", it) }
    tagsExcluded.forEach { addQueryParameter("tag_not", it) }
    genres.forEach { addQueryParameter("genre", it) }
    genresExcluded.forEach { addQueryParameter("genre_not", it) }
    types.forEach { addQueryParameter("type", it) }
    typesExcluded.forEach { addQueryParameter("type_not", it) }
    statuses.forEach { addQueryParameter("status", it) }
    statusesExcluded.forEach { addQueryParameter("status_not", it) }
}.build().toString()
// KMK <--
