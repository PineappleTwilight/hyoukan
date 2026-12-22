package eu.kanade.tachiyomi.data.library

// KMK -->
/**
 * The releases a library-update notification should mention, in their original order.
 *
 * Two complaints from issue #205 shape this rule:
 *
 * 1. **One chapter number is one release.** When two scanlators both upload chapter 5, the
 *    notification said "Chapter 5 and 1 more" - the same chapter twice. A number is kept once,
 *    the first upload in the caller's order winning, so a deduplicated list stays in the order
 *    the update produced (newest first).
 * 2. **Decimal releases stay quiet.** A 10.5 upload is usually a split or an extra; it still
 *    lands in the library and the updates list, it just does not raise a notification.
 *
 * Chapters without a recognised number are kept as-is: they are neither decimals nor
 * deduplicable by number, and dropping them would hide real releases.
 *
 * Generic over the item so the rule stays free of Android and of the Chapter model: the notifier
 * passes the two Chapter properties, and the offline harness can assert it with a plain fake.
 */
fun <T> List<T>.notifiableReleases(
    chapterNumber: (T) -> Double,
    isRecognizedNumber: (T) -> Boolean,
): List<T> {
    val seenNumbers = mutableSetOf<Double>()
    return filter { release ->
        if (!isRecognizedNumber(release)) {
            true
        } else {
            val number = chapterNumber(release)
            number % 1.0 == 0.0 && seenNumbers.add(number)
        }
    }
}
// KMK <--
