package eu.kanade.tachiyomi.data.download

import com.hippo.unifile.UniFile
import tachiyomi.core.common.storage.extension
import tachiyomi.core.common.storage.nameWithoutExtension
import upscale.batch.DownloadScratch

/**
 * The chapter name a download child stands for, or null when it is not a chapter.
 *
 * One rule for [DownloadCache]'s rescan and the storage overview, so the chapter count a user
 * sees in storage is the count the downloader itself reports. Incomplete downloads and upscale
 * scratch/backup siblings live in the same manga directory but are not chapters.
 */
internal fun chapterDirNameOf(file: UniFile): String? = when {
    file.name?.endsWith(Downloader.TMP_DIR_SUFFIX) == true -> null
    DownloadScratch.isArtifactName(file.name.orEmpty()) -> null
    file.isDirectory -> file.name
    file.isFile && file.extension == "cbz" -> file.nameWithoutExtension
    else -> null
}
