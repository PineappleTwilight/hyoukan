package exh.eh

/**
 * Which duplicate chain to accept when several entries share a chapter url.
 *
 * The oldest entry (lowest manga id) wins. An empty list means none of the urls is shared with
 * another entry, so the caller's own manga is the only candidate; [currentMangaId] stands in for
 * it then, and the answer is null only when that entry is gone too.
 *
 * Split out from [EHentaiUpdateHelper] because the empty-list rule is exactly what used to throw
 * `NoSuchElementException` from `minBy`, aborting the whole update/redirect for the entry.
 */
internal fun acceptedMangaId(chainMangaIds: List<Long>, currentMangaId: Long?): Long? {
    return chainMangaIds.minOrNull() ?: currentMangaId
}
