package tachiyomi.domain.manga.model

import eu.kanade.tachiyomi.source.model.UpdateStrategy
import kotlinx.serialization.json.JsonObject

data class MangaUpdate(
    val id: Long,
    val source: Long? = null,
    val favorite: Boolean? = null,
    val lastUpdate: Long? = null,
    val nextUpdate: Long? = null,
    val fetchInterval: Int? = null,
    val dateAdded: Long? = null,
    val viewerFlags: Long? = null,
    val chapterFlags: Long? = null,
    val coverLastModified: Long? = null,
    val url: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val author: String? = null,
    val description: String? = null,
    val genre: List<String>? = null,
    val status: Long? = null,
    val thumbnailUrl: String? = null,
    val updateStrategy: UpdateStrategy? = null,
    val initialized: Boolean? = null,
    val version: Long? = null,
    val notes: String? = null,
    val memo: JsonObject? = null,
    // KMK --> tachiyomix 1.7 source metadata
    val altTitles: List<String>? = null,
    val banner: String? = null,
    val language: String? = null,
    val originalLanguage: String? = null,
    val contentRating: ContentRating? = null,
    val rating: MangaRating? = null,
    val preferredReadingMode: PreferredReadingMode? = null,
    val externalLinks: List<ExternalLink>? = null,
    val extraInfo: List<ExtraInfo>? = null,
    val trackers: Map<MangaTracker, String>? = null,
    val stats: MangaStats? = null,
    // KMK <--
    // KMK -->
    val scanlatorPriority: List<String>? = null,
    val blacklistedChapters: List<String>? = null,
    val rereadCount: Int? = null,
    val rereading: Boolean? = null,
    val rereadStartedAt: Long? = null,
    val scanlatorRangeRules: List<String>? = null,
    val isLightNovel: Boolean? = null,
    // KMK <--
)

fun Manga.toMangaUpdate(): MangaUpdate {
    return MangaUpdate(
        id = id,
        source = source,
        favorite = favorite,
        lastUpdate = lastUpdate,
        nextUpdate = nextUpdate,
        fetchInterval = fetchInterval,
        dateAdded = dateAdded,
        viewerFlags = viewerFlags,
        chapterFlags = chapterFlags,
        coverLastModified = coverLastModified,
        url = url,
        // SY -->
        title = ogTitle,
        artist = ogArtist,
        author = ogAuthor,
        thumbnailUrl = ogThumbnailUrl,
        description = ogDescription,
        genre = ogGenre,
        status = ogStatus,
        // SY <--
        updateStrategy = updateStrategy,
        initialized = initialized,
        version = version,
        notes = notes,
        memo = memo,
        // KMK --> tachiyomix 1.7 source metadata
        altTitles = altTitles,
        banner = banner,
        language = language,
        originalLanguage = originalLanguage,
        contentRating = contentRating,
        rating = rating,
        preferredReadingMode = preferredReadingMode,
        externalLinks = externalLinks,
        extraInfo = extraInfo,
        trackers = trackers,
        stats = stats,
        // KMK <--
    )
}
