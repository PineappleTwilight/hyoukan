package eu.kanade.tachiyomi.data.download.preprocess

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import exh.log.xLogE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The persisted preprocessing queue, shared by the workers and the UI as one [StateFlow].
 *
 * Stored as one JSON file, written to a temporary file and renamed into place under a mutex, so
 * a process death mid-write leaves the previous queue rather than half of one.
 */
@Inject
@SingleIn(AppScope::class)
class PreprocessQueueStore(context: Context) {

    private val file = File(context.filesDir, FILE_NAME)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(PreprocessTask.serializer())
    private val mutex = Mutex()

    private val _tasks = MutableStateFlow(load())
    val tasks: StateFlow<List<PreprocessTask>> = _tasks.asStateFlow()

    val value: List<PreprocessTask> get() = _tasks.value

    /** Applies [transform] and persists the result, all under one lock. */
    suspend fun update(transform: (List<PreprocessTask>) -> List<PreprocessTask>) {
        mutex.withLock {
            val next = transform(_tasks.value)
            if (next == _tasks.value) return
            write(next)
            _tasks.value = next
        }
    }

    private fun load(): List<PreprocessTask> {
        return try {
            if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
        } catch (e: Exception) {
            xLogE("Preprocess queue unreadable, starting empty", e)
            emptyList()
        }
    }

    private fun write(tasks: List<PreprocessTask>) {
        val text = json.encodeToString(serializer, tasks)
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private companion object {
        const val FILE_NAME = "preprocess_queue.json"
    }
}
