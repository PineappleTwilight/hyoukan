package eu.kanade.tachiyomi.data.track.anilist.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ALSearchResult(
    val data: ALSearchPage,
)

@Serializable
data class ALSearchPage(
    @SerialName("Page")
    val page: ALSearchMedia,
)

@Serializable
data class ALSearchMedia(
    val media: List<ALSearchItem>,
    // KMK --> Discovery asks for it; the older queries don't, and default to one page.
    val pageInfo: ALPageInfo = ALPageInfo(),
    // KMK <--
)

// KMK -->
@Serializable
data class ALPageInfo(
    val hasNextPage: Boolean = false,
    val currentPage: Int = 1,
)
// KMK <--

// SY -->
@Serializable
data class ALIdSearchResult(
    val data: ALIdSearchMedia,
)

@Serializable
data class ALIdSearchMedia(
    @SerialName("Media")
    val media: ALSearchItem,
)
// SY <--

// KMK --> the catalogue filter values
@Serializable
data class ALGenreCollectionResult(
    val data: ALGenreCollection,
)

@Serializable
data class ALGenreCollection(
    @SerialName("GenreCollection")
    val genres: List<String>,
)

@Serializable
data class ALTagCollectionResult(
    val data: ALTagCollection,
)

@Serializable
data class ALTagCollection(
    @SerialName("MediaTagCollection")
    val tags: List<ALTag>,
)
// KMK <--
