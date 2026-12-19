package eu.kanade.tachiyomi.ui.deeplink

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.UriType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import mihon.core.viewmodel.StateViewModel
import mihon.domain.manga.model.toDomainManga
import mihon.domain.source.interactor.UpdateMangaFromRemote
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.chapter.interactor.GetChapterByUrlAndMangaId
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import eu.kanade.tachiyomi.source.ResolvableSource as NewResolvableSource
import eu.kanade.tachiyomi.source.online.ResolvableSource as LegacyResolvableSource

@AssistedInject
class DeepLinkViewModel(
    @Assisted query: String,
    private val sourceManager: SourceManager,
    private val networkToLocalManga: NetworkToLocalManga,
    private val getChapterByUrlAndMangaId: GetChapterByUrlAndMangaId,
    private val updateMangaFromRemote: UpdateMangaFromRemote,
) : StateViewModel<DeepLinkViewModel.State>(State.Loading) {

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(query: String): DeepLinkViewModel
    }

    init {
        viewModelScope.launchIO {
            val sources = sourceManager.getAll()
            val source = sources.firstOrNull { it is NewResolvableSource && it.isResolvable(query) }
            val resource = (source as? NewResolvableSource)?.let {
                try {
                    it.resolve(query)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    null
                }
            }
            if (source != null && resource is NewResolvableSource.Resource.Manga) {
                val manga = networkToLocalManga(resource.manga.toDomainManga(source.id))
                val chapter = resource.chapter?.let { getChapterFromSChapter(it, manga, source) }
                mutableState.update { State.Result(manga, chapter?.id) }
                return@launchIO
            }

            // KMK --> Sources built before tachiyomix 1.7 resolve through the legacy interface.
            val legacySource = sources
                .filterIsInstance<LegacyResolvableSource>()
                .firstOrNull { it.getUriType(query) != UriType.Unknown }

            val manga = legacySource?.getManga(query)?.let {
                networkToLocalManga(it.toDomainManga(legacySource.id))
            }

            val chapter = if (legacySource?.getUriType(query) == UriType.Chapter && manga != null) {
                legacySource.getChapter(query)?.let { getChapterFromSChapter(it, manga, legacySource) }
            } else {
                null
            }

            mutableState.update {
                if (manga == null) {
                    State.NoResults
                } else {
                    if (chapter == null) {
                        State.Result(manga)
                    } else {
                        State.Result(manga, chapter.id)
                    }
                }
            }
            // KMK <--
        }
    }

    private suspend fun getChapterFromSChapter(sChapter: SChapter, manga: Manga, source: Source): Chapter? {
        val localChapter = getChapterByUrlAndMangaId.await(sChapter.url, manga.id)

        return localChapter
            ?: updateMangaFromRemote(manga = manga, fetchChapters = true)
                .getOrElse { return null }
                .newChapters
                .find { it.url == sChapter.url }
    }

    sealed interface State {
        @Immutable
        data object Loading : State

        @Immutable
        data object NoResults : State

        @Immutable
        data class Result(val manga: Manga, val chapterId: Long? = null) : State
    }
}
