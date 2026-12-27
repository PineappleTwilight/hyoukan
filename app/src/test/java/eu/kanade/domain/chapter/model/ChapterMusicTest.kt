package eu.kanade.domain.chapter.model

import eu.kanade.tachiyomi.data.database.models.toDomainChapter
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter

class ChapterMusicTest {

    @Test
    fun `the reader's chapter knows that it has music`() {
        val chapter = Chapter.create().copy(id = 1, mangaId = 1, url = "/1", name = "1", hasMusic = true)

        chapter.toDbChapter().hasMusic shouldBe true
        chapter.toDbChapter().toDomainChapter()?.hasMusic shouldBe true
    }
}
