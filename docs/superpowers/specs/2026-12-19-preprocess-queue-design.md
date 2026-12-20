# Preprocessing queue for downloads

Date: 2026-12-19
Status: approved design, implemented
Area: `app` (`data/download/preprocess`, settings, downloads screen), `i18n-kmk`

Implements issue #192 on top of the hooks that already existed: a finished download
enqueues `TranslationWork` while `autoTranslateOnDownload` is on and `DownloadUpscaleWork`
while `upscaleDownloads` is on. What was missing is a queue with control and visibility.

## Goals

- One persisted queue of preprocessing tasks (translate, upscale), drained by one worker per
  feature, so chapters are processed in order and the queue survives a restart.
- See the queue in Downloads and control it: pause/resume, cancel a task, retry a failed one,
  clear finished ones.
- Wi-Fi-only and charging-only constraints.
- Cache budget respected: expired entries swept and least-recently-used ones evicted before a
  task runs, never the chapter the reader has open.
- Failure is per task: a chapter that fails is kept with its error and can be retried; pages it
  already produced stay.

## Non-goals

- New translation or upscale engines. The existing workers' processing is reused.
- Parallel inference. The native gate still serializes.
- Per-page controls. Progress is per chapter.

## Design

### Model and storage

`PreprocessTask(mangaId, chapterId, kind, status, attempts, error, addedAt)` in
`data/download/preprocess/`, with `PreprocessKind` (TRANSLATE, UPSCALE) and
`PreprocessStatus` (QUEUED, RUNNING, DONE, FAILED). One task per (chapter, kind) at a time;
re-enqueueing an existing chapter is a no-op.

`PreprocessQueueStore` persists the list as JSON in `filesDir/preprocess_queue.json`, written
temp-file-then-rename under a mutex (the pattern `ImportSessionStore` already uses), and exposes
it as a `StateFlow` so the Downloads screen and the workers read one source of truth.

### Workers

`TranslateQueueWorker` and `UpscaleQueueWorker` are unique WorkManager jobs (one per kind).
Each loops: take the oldest QUEUED task of its kind, mark RUNNING, run the extracted processor
(`ChapterTranslationRunner`, `ChapterUpscaleRunner` - the bodies of the existing workers),
record DONE or FAILED, repeat until the queue is empty, paused, or stopped.

- Pause sets a preference and cancels the work; resume re-enqueues it.
- The reader has priority: a task waits while the reader is processing the same kind.
- Enqueue replaces the per-chapter enqueue calls in `Downloader`.

### Constraints

Wi-Fi only and charging only are WorkManager `Constraints` on the queue workers, read from new
preferences beside the existing toggles.

### Cache budget

The caches keep their own limits (the upscale cache's size cap and TTL, the chapter cache's
retention); the queue adds no eviction of its own and must never make the reader's open chapter an
eviction victim.

### UI

- Downloads: a Preprocessing section listing each task with its entry, chapter and state, a
  pause/resume header, cancel, retry and clear-finished.
- Settings → Downloads: the existing toggles, pause, Wi-Fi only, charging only.

New strings are Komikku-only and go to `i18n-kmk` with `KMR`.

### Testing

The queue rules (`PreprocessQueuePolicy`, Android-free): ordering (FIFO), one task per
chapter+kind, next-task selection, pause, retry, constraint predicate and eviction victim
choice. Asserted by a kotlinc-check harness and unit tests. The workers and the UI are covered
by the real build.
