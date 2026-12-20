import eu.kanade.tachiyomi.data.download.preprocess.PreprocessKind
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessQueuePolicy
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessStatus
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessTask

// The preprocessing queue's Android-free rules, linked from the real source (see run-harness.sh).

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    if (actual == expected) {
        println("ok: $name")
    } else {
        println("FAIL: $name (expected=$expected actual=$actual)")
        failures++
    }
}

private fun task(
    chapter: Long,
    kind: PreprocessKind = PreprocessKind.TRANSLATE,
    addedAt: Long = 0,
) = PreprocessTask(mangaId = 1L, chapterId = chapter, kind = kind, addedAt = addedAt)

fun main() {
    var tasks = PreprocessQueuePolicy.enqueue(emptyList(), task(1))
    tasks = PreprocessQueuePolicy.enqueue(tasks, task(1))
    check("re-enqueueing an active chapter is a no-op", tasks.size, 1)

    tasks = PreprocessQueuePolicy.enqueue(tasks, task(1, PreprocessKind.UPSCALE))
    check("another kind is a different task", tasks.size, 2)

    tasks = PreprocessQueuePolicy.enqueue(tasks, task(2, addedAt = 10))
    check("a new chapter is added", tasks.size, 3)

    check(
        "next is the oldest queued of the kind",
        PreprocessQueuePolicy.next(tasks, PreprocessKind.TRANSLATE, paused = false)?.chapterId,
        1L,
    )
    check("paused has no next", PreprocessQueuePolicy.next(tasks, PreprocessKind.TRANSLATE, paused = true), null)
    check(
        "a kind with nothing queued has no next",
        PreprocessQueuePolicy.next(listOf(task(1)), PreprocessKind.UPSCALE, paused = false),
        null,
    )

    val done = PreprocessQueuePolicy.finish(tasks, task(1).key, success = true)
    check(
        "success marks the task done",
        done.first { it.chapterId == 1L && it.kind == PreprocessKind.TRANSLATE }.status,
        PreprocessStatus.DONE,
    )
    check(
        "enqueueing a finished chapter replaces its task",
        PreprocessQueuePolicy.enqueue(done, task(1)).count { it.chapterId == 1L && it.kind == PreprocessKind.TRANSLATE },
        1,
    )

    val once = PreprocessQueuePolicy.finish(tasks, task(2).key, success = false, error = "boom")
    check(
        "one failure goes back to the queue",
        once.first { it.chapterId == 2L }.status,
        PreprocessStatus.QUEUED,
    )
    check("its attempt is counted", once.first { it.chapterId == 2L }.attempts, 1)

    var failing = tasks
    repeat(PreprocessQueuePolicy.MAX_ATTEMPTS) {
        failing = PreprocessQueuePolicy.finish(failing, task(2).key, success = false, error = "boom")
    }
    check(
        "a failure that used every attempt is failed",
        failing.first { it.chapterId == 2L }.status,
        PreprocessStatus.FAILED,
    )
    check(
        "retry requeues a failed task",
        PreprocessQueuePolicy.retry(failing, task(2).key).first { it.chapterId == 2L }.status,
        PreprocessStatus.QUEUED,
    )
    check(
        "retry resets the attempt budget",
        PreprocessQueuePolicy.retry(failing, task(2).key).first { it.chapterId == 2L }.attempts,
        0,
    )

    check(
        "cancel removes an active task",
        PreprocessQueuePolicy.cancel(tasks, task(2).key).any { it.chapterId == 2L },
        false,
    )
    check(
        "cancel keeps a finished task",
        PreprocessQueuePolicy.cancel(done, task(1).key).any { it.chapterId == 1L },
        true,
    )
    check(
        "clear finished removes done",
        PreprocessQueuePolicy.clearFinished(done).any { it.status == PreprocessStatus.DONE },
        false,
    )
    check("clear finished keeps queued", PreprocessQueuePolicy.clearFinished(tasks).size, tasks.size)

    val running = listOf(
        task(3).copy(status = PreprocessStatus.RUNNING),
        task(4),
    )
    check(
        "a task left running goes back to the queue",
        PreprocessQueuePolicy.resetRunning(running).first().status,
        PreprocessStatus.QUEUED,
    )

    check("paused cannot run", PreprocessQueuePolicy.canRun(true, true, true, false, false), false)
    check("wifi-only needs an unmetered network", PreprocessQueuePolicy.canRun(false, false, true, true, false), false)
    check("wifi-only on wifi runs", PreprocessQueuePolicy.canRun(false, true, false, true, false), true)
    check("charging-only off the charger does not run", PreprocessQueuePolicy.canRun(false, true, false, false, true), false)
    check("no constraints runs", PreprocessQueuePolicy.canRun(false, false, false, false, false), true)

    if (failures > 0) {
        println("FAIL: PreprocessQueueHarness ($failures failed)")
        kotlin.system.exitProcess(1)
    }
    println("PASS: PreprocessQueueHarness")
}
