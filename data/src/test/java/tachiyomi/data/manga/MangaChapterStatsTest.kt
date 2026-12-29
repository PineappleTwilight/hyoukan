package tachiyomi.data.manga

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.data.BlacklistColumnAdapter
import tachiyomi.data.Chapter
import tachiyomi.data.Custom_manga_info
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.ExternalLinksColumnAdapter
import tachiyomi.data.ExtraInfoColumnAdapter
import tachiyomi.data.History
import tachiyomi.data.Manga
import tachiyomi.data.MangaRatingColumnAdapter
import tachiyomi.data.MangaStatsColumnAdapter
import tachiyomi.data.MangaTrackersColumnAdapter
import tachiyomi.data.Manga_recommendations
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.StringListJsonColumnAdapter
import tachiyomi.data.UpdateStrategyColumnAdapter

/**
 * The cached aggregates must agree with the live libraryView aggregation, and every write
 * that can change the aggregates must drop the cached row (the library query then
 * aggregates that entry live until the next refill).
 */
@Execution(ExecutionMode.CONCURRENT)
class MangaChapterStatsTest {

    private lateinit var driver: SqlDriver
    private lateinit var db: Database

    @BeforeEach
    fun setUp() {
        driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        Database.Schema.create(driver).value
        driver.execute(null, "PRAGMA foreign_keys = ON", 0, null).value
        db = Database(
            driver = driver,
            historyAdapter = History.Adapter(
                read_atAdapter = DateColumnAdapter,
            ),
            mangaAdapter = Manga.Adapter(
                remote_genreAdapter = StringListColumnAdapter,
                remote_update_strategyAdapter = UpdateStrategyColumnAdapter,
                remote_memoAdapter = MemoColumnAdapter,
                remote_alt_titlesAdapter = StringListJsonColumnAdapter,
                remote_ratingAdapter = MangaRatingColumnAdapter,
                remote_external_linksAdapter = ExternalLinksColumnAdapter,
                remote_extra_infoAdapter = ExtraInfoColumnAdapter,
                remote_trackersAdapter = MangaTrackersColumnAdapter,
                remote_statsAdapter = MangaStatsColumnAdapter,
                scanlator_priorityAdapter = StringListColumnAdapter,
                blacklisted_chaptersAdapter = BlacklistColumnAdapter,
                scanlator_range_rulesAdapter = StringListColumnAdapter,
            ),
            chapterAdapter = Chapter.Adapter(
                remote_scanlatorsAdapter = StringListJsonColumnAdapter,
                remote_unlock_atAdapter = tachiyomi.data.InstantColumnAdapter,
                remote_thumbnailAdapter = tachiyomi.data.ChapterThumbnailColumnAdapter,
                remote_statsAdapter = tachiyomi.data.ChapterStatsColumnAdapter,
                remote_memoAdapter = MemoColumnAdapter,
            ),
            manga_recommendationsAdapter = Manga_recommendations.Adapter(
                resultsAdapter = MemoColumnAdapter,
            ),
            custom_manga_infoAdapter = Custom_manga_info.Adapter(
                genreAdapter = StringListColumnAdapter,
            ),
        )
        seedManga()
        seedChapters()
    }

    @AfterEach
    fun tearDown() {
        driver.close()
    }

    private fun exec(sql: String) {
        driver.execute(null, sql, 0, null).value
    }

    private fun seedManga() {
        exec(
            """
            INSERT INTO manga(id, source_id, remote_url, remote_title, remote_status,
                remote_update_strategy, user_reader_flags, user_chapter_flags,
                state_cover_last_modified, state_initialized, user_favorite_at)
            VALUES(1, 1000, 'm1', 'Title 1', 1, 0, 0, 0, 0, 1, 1700000000000)
            """.trimIndent(),
        )
    }

    private fun seedChapters() {
        // num1 read (A), num1 unread (B), num2 bookmarked+read (A), num0 unread extra (A)
        exec("INSERT INTO chapter(id, manga_id, remote_url, remote_name, remote_chapter_number, remote_date_upload, remote_order, user_read, user_bookmark, user_last_page_read, state_date_fetch, remote_scanlator) VALUES(1, 1, 'u1', 'n1', 1.0, 1000, 1, 1, 0, 0, 5000, 'A')")
        exec("INSERT INTO chapter(id, manga_id, remote_url, remote_name, remote_chapter_number, remote_date_upload, remote_order, user_read, user_bookmark, user_last_page_read, state_date_fetch, remote_scanlator) VALUES(2, 1, 'u2', 'n1b', 1.0, 2000, 2, 0, 0, 0, 6000, 'B')")
        exec("INSERT INTO chapter(id, manga_id, remote_url, remote_name, remote_chapter_number, remote_date_upload, remote_order, user_read, user_bookmark, user_last_page_read, state_date_fetch, remote_scanlator) VALUES(3, 1, 'u3', 'n2', 2.0, 3000, 3, 1, 1, 0, 7000, 'A')")
        exec("INSERT INTO chapter(id, manga_id, remote_url, remote_name, remote_chapter_number, remote_date_upload, remote_order, user_read, user_bookmark, user_last_page_read, state_date_fetch, remote_scanlator) VALUES(4, 1, 'u4', 'extra', 0.0, 4000, 4, 0, 0, 0, 8000, 'A')")
        exec("INSERT INTO history(id, manga_id, chapter_id, read_at, read_duration) VALUES(1, 1, 1, 555, 60)")
    }

    private fun queryLongs(sql: String, columns: Int): List<Long?> {
        return driver.executeQuery(
            identifier = null,
            sql = sql,
            parameters = 0,
            mapper = { cursor ->
                QueryResult.Value(
                    if (cursor.next().value) {
                        (0 until columns).map { cursor.getLong(it) }
                    } else {
                        emptyList()
                    },
                )
            },
        ).value
    }

    private fun statsRow(): List<Long?>? {
        return queryLongs(
            "SELECT total_count, total_uploads, read_count, read_uploads, bookmark_count, bookmark_uploads, bookmark_read_count, bookmark_read_uploads, latest_upload, chapter_fetched_at, last_read FROM manga_chapter_stats WHERE manga_id = 1",
            11,
        ).takeIf { it.isNotEmpty() }
    }

    private fun refill(): Long {
        return db.manga_chapter_statsQueries.refill().value
    }

    @Test
    fun `refill stores both bases and the library view reads them back`() {
        db.manga_chapter_statsQueries.hasMissing().executeAsOne() shouldBe true

        refill() shouldBe 1L

        // Distinct numbers: total 3 (1, 2, extra), read 2, bookmarked 1, bookmark+read 1.
        // Uploads: 4 chapters, 2 read, 1 bookmarked.
        statsRow() shouldBe listOf(3L, 4L, 2L, 2L, 1L, 1L, 1L, 1L, 4000L, 8000L, 555L)

        queryLongs(
            "SELECT totalCount, totalUploads, readCount, readUploads, bookmarkCount, bookmarkUploads, bookmarkedReadCount, bookmarkedReadUploads, latestUpload, chapterFetchedAt, lastRead FROM libraryView WHERE id = 1",
            11,
        ) shouldBe statsRow()
    }

    @Test
    fun `chapter writes invalidate, unrelated writes do not`() {
        refill()
        statsRow() shouldBe listOf(3L, 4L, 2L, 2L, 1L, 1L, 1L, 1L, 4000L, 8000L, 555L)

        exec("UPDATE chapter SET remote_name = 'renamed' WHERE id = 1")
        statsRow() shouldBe listOf(3L, 4L, 2L, 2L, 1L, 1L, 1L, 1L, 4000L, 8000L, 555L)

        exec("UPDATE chapter SET user_read = 0 WHERE id = 1")
        statsRow() shouldBe null

        refill()
        exec("INSERT INTO chapter(id, manga_id, remote_url, remote_name, remote_chapter_number, remote_date_upload, remote_order, user_read, user_bookmark, user_last_page_read, state_date_fetch, remote_scanlator) VALUES(5, 1, 'u5', 'n3', 3.0, 5000, 5, 0, 0, 0, 9000, 'A')")
        statsRow() shouldBe null
    }

    @Test
    fun `excluded scanlators, blacklist and history writes invalidate`() {
        refill()

        exec("INSERT INTO excluded_scanlator(manga_id, scanlator) VALUES(1, 'B')")
        statsRow() shouldBe null
        refill()
        // B's upload of chapter 1 no longer counts on either basis.
        statsRow() shouldBe listOf(3L, 3L, 2L, 2L, 1L, 1L, 1L, 1L, 4000L, 8000L, 555L)

        exec("""UPDATE manga SET blacklisted_chapters = '["2.0@A"]' WHERE id = 1""")
        statsRow() shouldBe null
        refill()
        // Chapter 2 is blacklisted: distinct total drops to num1 + extra.
        statsRow() shouldBe listOf(2L, 2L, 1L, 1L, 0L, 0L, 0L, 0L, 4000L, 8000L, 555L)

        exec("INSERT INTO history(id, manga_id, chapter_id, read_at, read_duration) VALUES(2, 1, 3, 777, 60)")
        statsRow() shouldBe null
    }
}
