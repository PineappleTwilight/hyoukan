package eu.kanade.tachiyomi.data.track.mangabaka

import android.net.Uri
import androidx.core.net.toUri
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.DiscoveryFilterOption
import eu.kanade.tachiyomi.data.track.DiscoveryFilterSelection
import eu.kanade.tachiyomi.data.track.DiscoveryPage
import eu.kanade.tachiyomi.data.track.core.TrackerId
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaItem
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaItemResult
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaListResult
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaOAuth
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaSearchResult
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaTagResult
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaUserProfile
import eu.kanade.tachiyomi.data.track.mangabaka.dto.MangaBakaUserProfileResponse
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.DELETE
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.PUT
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import mihon.app.di.globalAppGraph
import okhttp3.FormBody
import okhttp3.Headers.Companion.headersOf
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import java.math.RoundingMode
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import tachiyomi.domain.track.model.Track as DomainTrack

class MangaBakaApi(
    private val trackId: Long,
    baseClient: OkHttpClient,
    interceptor: MangaBakaInterceptor,
) {

    private val json: Json by lazy { globalAppGraph.json }

    private val client = baseClient.newBuilder().addInterceptor {
        it.request().newBuilder()
            .header(
                "User-Agent",
                buildString {
                    append("Hyoukan/v${BuildConfig.VERSION_NAME} ")
                    append("(${BuildConfig.APPLICATION_ID} ${BuildConfig.COMMIT_SHA}) ")
                    append("(Android) (https://github.com/PineappleTwilight/hyoukan)")
                },
            )
            .build()
            .let(it::proceed)
    }.build()

    private val authClient = client.newBuilder().addInterceptor(interceptor).build()

    suspend fun addLibManga(track: Track): Track {
        return withIOContext {
            val url = "$LIBRARY_API_URL/${track.remote_id}"
            val body = buildJsonObject {
                put("is_private", track.private)
                put("state", track.toApiStatus())
                if (track.last_chapter_read > 0.0) {
                    put("progress_chapter", track.last_chapter_read)
                }
                if (track.score > 0) {
                    put("rating", track.score.coerceIn(0.0, 100.0))
                }
                if (track.started_reading_date > 0) {
                    put("start_date", epochMillisToLocalDate(track.started_reading_date))
                }
                if (track.finished_reading_date > 0) {
                    put("finish_date", epochMillisToLocalDate(track.finished_reading_date))
                }
            }
                .toString()
                .toRequestBody()

            authClient
                .newCall(POST(url, body = body, headers = headersOf("Content-Type", APP_JSON)))
                .awaitSuccess()

            track
        }
    }

    suspend fun deleteLibManga(track: DomainTrack) {
        withIOContext {
            val url = "$LIBRARY_API_URL/${track.remoteId}"

            authClient
                .newCall(DELETE(url))
                .awaitSuccess()
        }
    }

    suspend fun findLibManga(track: Track): Track? {
        return withIOContext {
            with(json) {
                try {
                    val url = "$LIBRARY_API_URL/${track.remote_id}"
                    val userData = authClient.newCall(GET(url))
                        .awaitSuccess()
                        .parseAs<MangaBakaListResult>()
                        .data

                    val additionalData = client.newCall(GET("$API_BASE_URL/v1/series/${track.remote_id}"))
                        .awaitSuccess()
                        .parseAs<MangaBakaItemResult>()
                        .data

                    Track.create(TrackerId.MANGABAKA).apply {
                        remote_id = track.remote_id
                        title = additionalData.chooseBestTitle()
                        status = userData.getStatus()
                        score = userData.rating ?: 0.0
                        started_reading_date = parseIsoDateAsLocalStartOfDay(userData.startDate) ?: 0
                        finished_reading_date = parseIsoDateAsLocalStartOfDay(userData.finishDate) ?: 0
                        last_chapter_read = userData.progressChapter ?: 0.0
                        private = userData.isPrivate
                        // KMK --> the series detail is already fetched here; its chapter count is
                        // the "last chapter" the tracker row and the completion rule both need.
                        total_chapters = additionalData.totalChaptersCount()
                        // KMK <--
                    }
                } catch (e: HttpException) {
                    if (e.code == 404) {
                        null
                    } else {
                        throw e
                    }
                }
            }
        }
    }

    suspend fun updateLibManga(track: Track): Track {
        return withIOContext {
            val url = "$LIBRARY_API_URL/${track.remote_id}"
            val body = buildJsonObject {
                put("state", track.toApiStatus())
                put("is_private", track.private)
                if (track.last_chapter_read > 0.0) {
                    put("progress_chapter", track.last_chapter_read)
                } else {
                    put("progress_chapter", null)
                }
                if (track.score > 0) {
                    put("rating", track.score.coerceIn(0.0, 100.0))
                } else {
                    put("rating", null)
                }
                if (track.started_reading_date > 0) {
                    put("start_date", epochMillisToLocalDate(track.started_reading_date))
                } else {
                    put("start_date", null)
                }
                if (track.finished_reading_date > 0) {
                    put("finish_date", epochMillisToLocalDate(track.finished_reading_date))
                } else {
                    put("finish_date", null)
                }
            }
                .toString()
                .toRequestBody()

            authClient
                .newCall(PUT(url, body = body, headers = headersOf("Content-Type", APP_JSON)))
                .awaitSuccess()

            track
        }
    }

    suspend fun search(search: String): List<TrackSearch> {
        return withIOContext {
            val url = mangaBakaSearchUrl("$API_BASE_URL/v1/series/search", search)
            with(json) {
                client.newCall(GET(url))
                    .awaitSuccess()
                    .parseAs<MangaBakaSearchResult>()
                    .data
                    .map { parseSearchItem(it) }
            }
        }
    }

    // KMK -->
    /**
     * One page of the catalogue ordered by [sortBy], or of the search when [query] is set.
     */
    suspend fun discovery(sortBy: String, query: String?, page: Int, filters: Map<String, DiscoveryFilterSelection>): DiscoveryPage {
        return withIOContext {
            val tag = filters[FILTER_TAG] ?: DiscoveryFilterSelection()
            val genre = filters[FILTER_GENRE] ?: DiscoveryFilterSelection()
            val type = filters[FILTER_TYPE] ?: DiscoveryFilterSelection()
            val status = filters[FILTER_STATUS] ?: DiscoveryFilterSelection()
            val url = mangaBakaDiscoveryUrl(
                baseUrl = "$API_BASE_URL/v1/series/search",
                sortBy = sortBy,
                query = query,
                page = page,
                tags = tag.included,
                tagsExcluded = tag.excluded,
                genres = genre.included,
                genresExcluded = genre.excluded,
                types = type.included,
                typesExcluded = type.excluded,
                statuses = status.included,
                statusesExcluded = status.excluded,
            )
            with(json) {
                val result = client.newCall(GET(url))
                    .awaitSuccess()
                    .parseAs<MangaBakaSearchResult>()
                DiscoveryPage(
                    entries = result.data.map { parseSearchItem(it) },
                    hasNextPage = result.pagination?.next != null,
                )
            }
        }
    }

    /**
     * Tag values for the filter sheet. With neither [query] nor [parentId] this is the root of
     * the tag tree, the categories. [parentId] opens one node and returns its whole subtree,
     * each tag linked to its parent, so a drawer's nested drawers need no second request.
     * [query] ranks matching tags across the whole tree instead - a category alone is not a
     * usable filter.
     *
     * Values are tag ids, not names: the series search's `tag` parameter matches ids (an id
     * matches its whole subtree) and returns nothing for a name.
     */
    suspend fun tagOptions(
        query: String?,
        parentId: Long? = null,
        ids: List<Long> = emptyList(),
    ): List<DiscoveryFilterOption> {
        // The endpoint resolves at most 100 ids per request; a large selection is split so
        // every chosen value still gets a name instead of the rest being dropped.
        if (ids.size > TAG_ID_LIMIT) {
            return ids.chunked(TAG_ID_LIMIT).flatMap { tagOptions(query = null, ids = it) }
        }
        return withIOContext {
            val url = "$API_BASE_URL/v1/tags".toHttpUrl().newBuilder().apply {
                when {
                    ids.isNotEmpty() -> ids.forEach { addQueryParameter("id", it.toString()) }
                    !query.isNullOrBlank() -> {
                        addQueryParameter("q", query)
                        addQueryParameter("limit", "50")
                    }
                    parentId != null -> {
                        addQueryParameter("parent", parentId.toString())
                        // 6 is the API's maximum depth, so this is as much of the subtree as
                        // one answer can carry - today the whole tree fits inside it.
                        addQueryParameter("depth", "6")
                    }
                    else -> {
                        addQueryParameter("depth", "1")
                        addQueryParameter("limit", "100")
                    }
                }
            }.build()
            with(json) {
                val tags = client.newCall(GET(url.toString()))
                    .awaitSuccess()
                    .parseAs<MangaBakaTagResult>()
                    .data
                when {
                    // The parent itself is part of the answer; the drawer already names it.
                    parentId != null -> tags.filter { it.id != parentId }
                        .map { tag ->
                            DiscoveryFilterOption(
                                value = tag.id.toString(),
                                label = tag.name,
                                parent = tag.parentId?.toString(),
                                hasChildren = tags.any { it.parentId == tag.id },
                            )
                        }
                    // Exact ids, resolved only for their names: they are chosen values whose
                    // list is gone, and the sheet shows them as chips, not as tree rows.
                    ids.isNotEmpty() -> tags.map { tag ->
                        DiscoveryFilterOption(value = tag.id.toString(), label = tag.name)
                    }
                    else -> tags.map { tag ->
                        DiscoveryFilterOption(
                            value = tag.id.toString(),
                            label = tag.namePath,
                            parent = tag.parentId?.toString(),
                            // The depth=1 answer carries no child count, but a root always has
                            // a subtree worth opening, and a childless one just opens empty.
                            hasChildren = tag.parentId == null,
                        )
                    }
                }
            }
        }
    }
    // KMK <--

    private fun parseSearchItem(item: MangaBakaItem): TrackSearch {
        return TrackSearch.create(trackId).apply {
            remote_id = item.id
            title = item.chooseBestTitle()
            summary = item.description?.trim().orEmpty()
            score = item.rating?.toBigDecimal()?.setScale(2, RoundingMode.HALF_UP)?.toDouble() ?: -1.0
            cover_url = item.cover.bestUrl() ?: ""
            tracking_url = "$BASE_URL/${item.id}"
            start_date = item.published.startDate.orEmpty()
            publishing_status = item.status
            publishing_type = item.type.replaceFirstChar { c ->
                if (c.isLowerCase()) c.titlecase(Locale.getDefault()) else c.toString()
            }
            authors = item.authors.orEmpty()
            artists = item.artists.orEmpty()
            tags = item.tags.orEmpty()
            // KMK --> search results carry the series' chapter count too; the entry a reader
            // binds is the one this becomes, and without it "x / y" and the completion rule
            // both fall back to unknown.
            total_chapters = item.totalChaptersCount()
            // KMK <--
        }
    }

    suspend fun getMangaDetails(id: Int): TrackSearch? {
        return getSeriesItem(id.toLong())?.let { parseSearchItem(it) }
    }

    // KMK --> raw series-detail fetch for relations; unauthenticated like getMangaDetails
    suspend fun getSeriesItem(id: Long): MangaBakaItem? {
        return withIOContext {
            val url = "$API_BASE_URL/v1/series".toUri().buildUpon()
                .appendPath(id.toString())
                .build()
            with(json) {
                try {
                    client.newCall(GET(url.toString()))
                        .awaitSuccess()
                        .parseAs<MangaBakaItemResult>()
                        .data
                } catch (e: HttpException) {
                    if (e.code == 404) {
                        return@with null
                    }
                    throw e
                }
            }
        }
    }
    // KMK <--

    suspend fun getCurrentUser(): MangaBakaUserProfile {
        return withIOContext {
            with(json) {
                authClient.newCall(GET("$API_BASE_URL/v1/my/profile"))
                    .awaitSuccess()
                    .parseAs<MangaBakaUserProfileResponse>()
                    .data
            }
        }
    }

    suspend fun getAccessToken(code: String): MangaBakaOAuth {
        return withIOContext {
            val verifier = persistedCodeVerifier().ifBlank { codeVerifier }
            val formBody = FormBody.Builder()
                .add("client_id", CLIENT_ID)
                .add("code", code)
                .add("code_verifier", verifier)
                .add("code_challenge_method", "S256")
                .add("grant_type", "authorization_code")
                .add("redirect_uri", REDIRECT_URI)
                .add("scope", SCOPES)
                .build()

            with(json) {
                client.newCall(POST("${OAUTH_URL}/token", body = formBody))
                    .awaitSuccess().parseAs()
            }
        }
    }

    fun verifyOAuthState(state: String): Boolean {
        val expected = persistedState().ifBlank { oauthStateParam }
        return state == expected && expected.isNotBlank()
    }

    private fun parseIsoDateAsLocalStartOfDay(isoDate: String?): Long? {
        return try {
            isoDate
                ?.substringBefore("T")
                ?.let { java.time.LocalDate.parse(it) }
                ?.atStartOfDay(java.time.ZoneId.systemDefault())
                ?.toInstant()
                ?.toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val CLIENT_ID = "KGYevUxfQRNJcAuYZARthnRYIVIhNAGP"

        /**
         * The site's public host, and the prefix of every `tracking_url` this tracker writes.
         *
         * Public because [MangaBaka.parseRelatedEntryId] has to recognise its own urls to read a
         * series id back out of one. That used to take the text after the last slash and read it
         * as a number, which matched *any* url ending in digits - other services' included - and
         * then fetched those series' relations for an unrelated manga.
         */
        const val BASE_URL = "https://mangabaka.org"
        private const val API_BASE_URL = "https://api.mangabaka.org"

        // KMK --> Discovery section keys, the API's `sort_by` values.
        const val SECTION_TRENDING = "trending_7d"
        const val SECTION_POPULAR = "popularity_desc"
        const val SECTION_TOP_RATED = "score_desc"
        const val SECTION_SEARCH = "relevance_desc"

        // KMK --> Discovery filter keys, and the media types a filter can pick.
        const val FILTER_TAG = "tag"
        const val FILTER_GENRE = "genre"
        const val FILTER_TYPE = "type"
        const val FILTER_STATUS = "status"

        /** The tag endpoint's maximum number of ids one request can resolve. */
        private const val TAG_ID_LIMIT = 100

        val TYPES = listOf("manga", "manhwa", "manhua", "novel", "oel", "other")
        val GENRES = listOf(
            "action", "adult", "adventure", "avant_garde", "award_winning", "boys_love", "comedy",
            "doujinshi", "drama", "ecchi", "erotica", "fantasy", "gender_bender", "girls_love",
            "gourmet", "harem", "hentai", "historical", "horror", "josei", "lolicon", "mahou_shoujo",
            "martial_arts", "mature", "mecha", "music", "mystery", "psychological", "romance",
            "school_life", "sci-fi", "seinen", "shotacon", "shoujo", "shoujo_ai", "shounen",
            "shounen_ai", "slice_of_life", "smut", "sports", "supernatural", "suspense", "thriller",
            "tragedy", "yaoi", "yuri",
        )
        val STATUSES = listOf("cancelled", "completed", "hiatus", "releasing", "unknown", "upcoming")
        // KMK <--
        private const val LIBRARY_API_URL = "$API_BASE_URL/v1/my/library"
        private const val OAUTH_URL = "$BASE_URL/auth/oauth2"
        private const val SCOPES = "library.read library.write offline_access openid"

        private const val REDIRECT_URI = "houri://mangabaka-auth"

        private const val APP_JSON = "application/json"

        private var codeVerifier: String = ""
        private var oauthStateParam: String = ""

        private const val PREF_CODE_VERIFIER = "mangabaka_code_verifier"
        private const val PREF_OAUTH_STATE = "mangabaka_oauth_state"

        private fun preferenceStore() = try {
            mihon.app.di.globalAppGraph.preferenceStore
        } catch (_: Exception) {
            null
        }

        fun authUrl(): Uri = "$OAUTH_URL/authorize".toUri().buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("code_challenge", getPkceS256ChallengeCode())
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("state", getOAuthStateParam())
            .build()

        fun refreshTokenRequest(token: String) = POST(
            "$OAUTH_URL/token",
            body = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("client_id", CLIENT_ID)
                .add("refresh_token", token)
                .add("redirect_uri", REDIRECT_URI)
                .build(),
        )

        private fun getOAuthStateParam(): String {
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            oauthStateParam = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes)
            preferenceStore()?.getString(PREF_OAUTH_STATE, "")?.set(oauthStateParam)
            return oauthStateParam
        }

        fun persistedState(): String {
            if (oauthStateParam.isNotBlank()) return oauthStateParam
            return preferenceStore()?.getString(PREF_OAUTH_STATE, "")?.get().orEmpty()
        }

        fun persistedCodeVerifier(): String {
            if (codeVerifier.isNotBlank()) return codeVerifier
            return preferenceStore()?.getString(PREF_CODE_VERIFIER, "")?.get().orEmpty()
        }

        private fun getPkceS256ChallengeCode(): String {
            codeVerifier = eu.kanade.tachiyomi.util.PkceUtil.generateCodeVerifier()
            preferenceStore()?.getString(PREF_CODE_VERIFIER, "")?.set(codeVerifier)
            val bytes = codeVerifier.toByteArray()
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
        }
    }

    private fun epochMillisToLocalDate(epochMillis: Long): String {
        return java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(java.time.ZoneId.systemDefault())
            .toLocalDate()
            .toString()
    }
}
