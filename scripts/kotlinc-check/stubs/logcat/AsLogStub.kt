package logcat

/**
 * Offline stub for the logcat facade's `Throwable.asLog()`.
 *
 * `FilterSerializer.deserialize()` logs a failed saved-filter entry with `e.asLog()`, and the
 * harness that runs it has no Android logcat. Real logcat renders the stack; the harness only
 * needs the call to resolve. Never compiled into the app.
 */
fun Throwable.asLog(): String = toString()
