package eu.kanade.tachiyomi.data.download

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MusicDownloaderTest {

    @Test
    fun `whole images keep the source's pages`() {
        sourcePagesOf(listOf("003.png", "001.jpg", "002.webp")) shouldBe listOf(0, 1, 2)
    }

    @Test
    fun `every part of a split image belongs to its page`() {
        val files = listOf("001.jpg", "002__001.jpg", "002__002.jpg", "002__003.jpg", "003.jpg")

        sourcePagesOf(files) shouldBe listOf(0, 1, 1, 1, 2)
    }

    @Test
    fun `other files in the folder aren't pages`() {
        sourcePagesOf(listOf(".nomedia", "001.jpg", "002.tmp", "ComicInfo.xml", "music_01.mp3")) shouldBe listOf(0)
    }
}
