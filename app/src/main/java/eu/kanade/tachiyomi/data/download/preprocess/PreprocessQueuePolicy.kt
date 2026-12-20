package eu.kanade.tachiyomi.data.download.preprocess

/**
 * The queue rules that have no Android dependency, so they run in the offline harness
 * (`PreprocessQueueHarness`).
 */
object PreprocessQueuePolicy {

    /** How many times a task may fail before the queue stops retrying it by itself. */
    const val MAX_ATTEMPTS = 3

    /** Adds [task] unless its chapter+kind is already queued or running. */
    fun enqueue(tasks: List<PreprocessTask>, task: PreprocessTask): List<PreprocessTask> {
        if (tasks.any { it.chapterId == task.chapterId && it.kind == task.kind && it.status.isActive }) {
            return tasks
        }
        // A finished task with the same chapter+kind is replaced: one task per key, so the
        // store's key-based updates always name exactly one.
        return tasks.filterNot { it.chapterId == task.chapterId && it.kind == task.kind } +
            task.copy(status = PreprocessStatus.QUEUED, attempts = 0, error = null)
    }

    /**
     * The next task a worker for [kind] should run: the oldest queued one, or null when paused or
     * when nothing of that kind is waiting.
     */
    fun next(tasks: List<PreprocessTask>, kind: PreprocessKind, paused: Boolean): PreprocessTask? {
        if (paused) return null
        return tasks
            .filter { it.kind == kind && it.status == PreprocessStatus.QUEUED }
            .minByOrNull { it.addedAt }
    }

    /**
     * Records a task's outcome. A failure that has used every attempt stays FAILED; one with
     * attempts left goes back to QUEUED so the worker can pick it up again.
     */
    fun finish(
        tasks: List<PreprocessTask>,
        key: String,
        success: Boolean,
        error: String? = null,
    ): List<PreprocessTask> = tasks.map { task ->
        if (task.key != key) return@map task
        val attempts = task.attempts + 1
        when {
            success -> task.copy(status = PreprocessStatus.DONE, attempts = attempts, error = null)
            attempts < MAX_ATTEMPTS -> task.copy(status = PreprocessStatus.QUEUED, attempts = attempts, error = error)
            else -> task.copy(status = PreprocessStatus.FAILED, attempts = attempts, error = error)
        }
    }

    /** Puts a failed (or cancelled) task back in the queue, with a fresh attempt budget. */
    fun retry(tasks: List<PreprocessTask>, key: String): List<PreprocessTask> = tasks.map { task ->
        if (task.key == key && task.status == PreprocessStatus.FAILED) {
            task.copy(status = PreprocessStatus.QUEUED, attempts = 0, error = null)
        } else {
            task
        }
    }

    /** Removes a queued or running task; a finished one is left for clear-finished. */
    fun cancel(tasks: List<PreprocessTask>, key: String): List<PreprocessTask> =
        tasks.filterNot { it.key == key && it.status.isActive }

    /** Removes everything that finished, successfully or not. */
    fun clearFinished(tasks: List<PreprocessTask>): List<PreprocessTask> =
        tasks.filter { it.status.isActive }

    /**
     * A worker that starts owns the queue: no task of its kind can still be running, so one
     * left RUNNING by a cancelled or killed run goes back to the queue.
     */
    fun resetRunning(tasks: List<PreprocessTask>): List<PreprocessTask> =
        tasks.map { if (it.status == PreprocessStatus.RUNNING) it.copy(status = PreprocessStatus.QUEUED) else it }

    /**
     * Whether a worker may run right now: it is not paused, and the network/charging constraints
     * the user asked for hold.
     */
    fun canRun(
        paused: Boolean,
        unmetered: Boolean,
        charging: Boolean,
        onlyOnWifi: Boolean,
        onlyWhileCharging: Boolean,
    ): Boolean = !paused &&
        (!onlyOnWifi || unmetered) &&
        (!onlyWhileCharging || charging)
}

/** A task that is still waiting or being processed, as opposed to done or failed. */
val PreprocessStatus.isActive: Boolean
    get() = this == PreprocessStatus.QUEUED || this == PreprocessStatus.RUNNING
