package eu.kanade.tachiyomi.ui.download.preprocess

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessQueueStore
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessScheduler
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessTask
import eu.kanade.tachiyomi.data.download.preprocess.isActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mihon.core.viewmodel.StateViewModel
import tachiyomi.domain.chapter.interactor.GetChapter
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.manga.interactor.GetManga

/** The preprocessing queue as the UI shows it: each task with the names of what it processes. */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class PreprocessQueueViewModel(
    private val store: PreprocessQueueStore,
    private val scheduler: PreprocessScheduler,
    private val downloadPreferences: DownloadPreferences,
    private val getManga: GetManga,
    private val getChapter: GetChapter,
) : StateViewModel<PreprocessQueueViewModel.State>(State()) {

    @Immutable
    data class Item(
        val task: PreprocessTask,
        val mangaTitle: String,
        val chapterName: String,
    )

    @Immutable
    data class State(
        val items: List<Item> = emptyList(),
        val paused: Boolean = false,
        val onlyOnWifi: Boolean = false,
        val onlyWhileCharging: Boolean = false,
    ) {
        val activeCount: Int get() = items.count { it.task.status.isActive }
    }

    init {
        viewModelScope.launch {
            combine(
                store.tasks,
                downloadPreferences.preprocessPaused().changes(),
                downloadPreferences.preprocessOnlyOnWifi().changes(),
                downloadPreferences.preprocessOnlyWhileCharging().changes(),
            ) { tasks, paused, wifi, charging ->
                val items = tasks.map { task ->
                    Item(
                        task = task,
                        mangaTitle = getManga.await(task.mangaId)?.title.orEmpty(),
                        chapterName = getChapter.await(task.chapterId)?.name.orEmpty(),
                    )
                }
                State(items, paused, wifi, charging)
            }.collectLatest { state -> mutableState.update { state } }
        }
    }

    fun setPaused(paused: Boolean) = scheduler.setPaused(paused)

    fun setOnlyOnWifi(value: Boolean) {
        downloadPreferences.preprocessOnlyOnWifi().set(value)
    }

    fun setOnlyWhileCharging(value: Boolean) {
        downloadPreferences.preprocessOnlyWhileCharging().set(value)
    }

    fun retry(task: PreprocessTask) = scheduler.retry(task.kind, task.chapterId)

    fun cancel(task: PreprocessTask) = scheduler.cancel(task.kind, task.chapterId)

    fun clearFinished() = scheduler.clearFinished()
}
