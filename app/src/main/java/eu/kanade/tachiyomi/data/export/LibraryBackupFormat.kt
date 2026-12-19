package eu.kanade.tachiyomi.data.export

import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber

/**
 * Writes the library as a `.tachibk` backup that Mihon or Komikku can restore (issue #194).
 *
 * The three apps share the backup format's ancestry, but not its field numbers any more: Mihon
 * gave 114/115 (and the chapter's 14) to alt titles, banner and volume, which this app still
 * writes as next update, fetch interval and bookmark colour. A Hyoukan backup therefore decodes
 * as a wire-type error in Mihon ("backup is corrupted"). This schema is the intersection that
 * decodes everywhere: every field below has the same number *and* type in Mihon and Komikku, and
 * the fields only one of them knows are written only for that target.
 *
 * Deliberately free of Android and database types, so the wire contract can be asserted in a
 * JVM test against independent copies of both apps' schemas.
 */
object LibraryBackupFormat {

    /** Which app's restore the file is meant for. */
    enum class Target(val fileName: String) {
        MIHON("hyoukan_mihon.tachibk"),
        KOMIKKU("hyoukan_komikku.tachibk"),
    }

    /**
     * Everything except the library entries: those are streamed one record at a time by the
     * caller, exactly like a native backup (#129).
     */
    @Serializable
    data class Backup(
        @ProtoNumber(1) val backupManga: List<Manga> = emptyList(),
        @ProtoNumber(2) val backupCategories: List<Category> = emptyList(),
        @ProtoNumber(101) val backupSources: List<Source> = emptyList(),
    )

    /**
     * One library entry, carrying only fields both apps decode.
     *
     * Fields without a default are the ones the receiving apps declare as required: a field
     * whose value equals its default is not written at all in proto3, so a required field must
     * have no default here either, or an empty url would vanish and the restore would reject
     * the entry as incomplete.
     */
    @Serializable
    data class Manga(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(3) val title: String = "",
        @ProtoNumber(4) val artist: String? = null,
        @ProtoNumber(5) val author: String? = null,
        @ProtoNumber(6) val description: String? = null,
        @ProtoNumber(7) val genre: List<String> = emptyList(),
        @ProtoNumber(8) val status: Int = 0,
        @ProtoNumber(9) val thumbnailUrl: String? = null,
        @ProtoNumber(13) val dateAdded: Long = 0,
        @ProtoNumber(14) val viewer: Int = 0,
        @ProtoNumber(16) val chapters: List<Chapter> = emptyList(),
        @ProtoNumber(17) val categories: List<Long> = emptyList(),
        @ProtoNumber(18) val tracking: List<Tracking> = emptyList(),
        @ProtoNumber(100) val favorite: Boolean = true,
        @ProtoNumber(101) val chapterFlags: Int = 0,
        @ProtoNumber(103) val viewerFlags: Int? = null,
        @ProtoNumber(104) val history: List<History> = emptyList(),
        @ProtoNumber(105) val updateStrategy: Int = 0,
        // 106 and 109 are Komikku-only: Mihon leaves both unassigned (they were "artifacts of
        // the abandoned sync attempt"). Written for Komikku only, so a future Mihon field at
        // one of these numbers cannot be mistaken for them.
        @ProtoNumber(106) val lastModifiedAt: Long? = null,
        @ProtoNumber(107) val favoriteModifiedAt: Long? = null,
        @ProtoNumber(108) val excludedScanlators: List<String> = emptyList(),
        @ProtoNumber(109) val version: Long? = null,
        @ProtoNumber(110) val notes: String = "",
        @ProtoNumber(111) val initialized: Boolean = false,
        @ProtoNumber(112) val memo: ByteArray? = null,
        // Mihon's next update. Written for Mihon only: Komikku does not know 113.
        @ProtoNumber(113) val nextUpdate: Long? = null,
        // Komikku's SY/J2K metadata: custom info and the edited-metadata fields.
        @ProtoNumber(602) val customStatus: Int? = null,
        @ProtoNumber(603) val customThumbnailUrl: String? = null,
        @ProtoNumber(800) val customTitle: String? = null,
        @ProtoNumber(801) val customArtist: String? = null,
        @ProtoNumber(802) val customAuthor: String? = null,
        @ProtoNumber(804) val customDescription: String? = null,
        @ProtoNumber(805) val customGenre: List<String>? = null,
    ) {
        /**
         * Drops the fields [target] does not declare, so the file never carries a number one app
         * assigns to something else.
         */
        fun forTarget(target: Target): Manga = when (target) {
            Target.MIHON -> copy(
                lastModifiedAt = null,
                version = null,
                customStatus = null,
                customThumbnailUrl = null,
                customTitle = null,
                customArtist = null,
                customAuthor = null,
                customDescription = null,
                customGenre = null,
                chapters = chapters.map(Chapter::forMihon),
            )

            Target.KOMIKKU -> copy(
                nextUpdate = null,
                chapters = chapters.map(Chapter::forKomikku),
            )
        }
    }

    @Serializable
    data class Chapter(
        @ProtoNumber(1) val url: String,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val scanlator: String? = null,
        @ProtoNumber(4) val read: Boolean = false,
        @ProtoNumber(5) val bookmark: Boolean = false,
        @ProtoNumber(6) val lastPageRead: Long = 0,
        @ProtoNumber(7) val dateFetch: Long = 0,
        @ProtoNumber(8) val dateUpload: Long = 0,
        @ProtoNumber(9) val chapterNumber: Float = 0F,
        @ProtoNumber(10) val sourceOrder: Long = 0,
        // Komikku knows these; Mihon leaves 11/12 unassigned and uses 14 for volume.
        @ProtoNumber(11) val lastModifiedAt: Long? = null,
        @ProtoNumber(12) val version: Long? = null,
        @ProtoNumber(13) val memo: ByteArray? = null,
    ) {
        fun forMihon(): Chapter = copy(lastModifiedAt = null, version = null)

        fun forKomikku(): Chapter = this
    }

    @Serializable
    data class Tracking(
        @ProtoNumber(1) val syncId: Int,
        @ProtoNumber(2) val libraryId: Long,
        @ProtoNumber(3) val mediaIdInt: Int = 0,
        @ProtoNumber(4) val trackingUrl: String = "",
        @ProtoNumber(5) val title: String = "",
        @ProtoNumber(6) val lastChapterRead: Float = 0F,
        @ProtoNumber(7) val totalChapters: Int = 0,
        @ProtoNumber(8) val score: Float = 0F,
        @ProtoNumber(9) val status: Int = 0,
        @ProtoNumber(10) val startedReadingDate: Long = 0,
        @ProtoNumber(11) val finishedReadingDate: Long = 0,
        @ProtoNumber(12) val private: Boolean = false,
        @ProtoNumber(100) val mediaId: Long = 0,
    )

    @Serializable
    data class History(
        @ProtoNumber(1) val url: String,
        @ProtoNumber(2) val lastRead: Long,
        @ProtoNumber(3) val readDuration: Long = 0,
    )

    @Serializable
    data class Category(
        @ProtoNumber(1) val name: String,
        @ProtoNumber(2) val order: Long = 0,
        @ProtoNumber(3) val id: Long = 0,
        @ProtoNumber(100) val flags: Long = 0,
    )

    @Serializable
    data class Source(
        @ProtoNumber(1) val name: String = "",
        @ProtoNumber(2) val sourceId: Long,
    )

    fun encodeEntry(target: Target, manga: Manga): ByteArray =
        ProtoBuf.encodeToByteArray(Manga.serializer(), manga.forTarget(target))

    fun encodeRest(categories: List<Category>, sources: List<Source>): ByteArray =
        ProtoBuf.encodeToByteArray(
            Backup.serializer(),
            Backup(backupCategories = categories, backupSources = sources),
        )
}
