package com.example

import android.app.DownloadManager
import com.example.data.model.DownloadQuality
import com.example.data.model.SampleStreamCatalog
import com.example.data.remote.ArchiveClient
import com.example.data.remote.ArchiveFile
import com.example.data.remote.ArchiveStringValue
import com.example.data.repository.DownloadRepository
import com.example.ui.util.AppUpdateChecker
import com.example.ui.util.DownloadFilenameFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun archiveClient_buildSearchQuery_handlesBlankAndSearchTerms() {
        assertEquals(
            "collection:feature_films AND mediatype:movies",
            ArchiveClient.buildSearchQuery(null)
        )
        assertEquals(
            "collection:feature_films AND mediatype:movies",
            ArchiveClient.buildSearchQuery("   ")
        )
        assertEquals(
            "collection:feature_films AND mediatype:movies AND title:(Night of the Living Dead)",
            ArchiveClient.buildSearchQuery("Night (of) the Living Dead")
        )
    }

    @Test
    fun archiveClient_buildUrls_formatsPosterAndDirectDownload() {
        assertEquals(
            "https://archive.org/services/img/night_of_the_living_dead",
            ArchiveClient.buildPosterUrl("night_of_the_living_dead")
        )
        assertEquals(
            "https://archive.org/download/night_of_the_living_dead/Night%20of%20the%20Living%20Dead.mp4",
            ArchiveClient.buildDirectDownloadUrl(
                "night_of_the_living_dead",
                "Night of the Living Dead.mp4"
            )
        )
    }

    @Test
    fun archiveClient_selectBestMp4File_prefersSmallestAbove100MbThenFirstMatch() {
        val largeFiles = listOf(
            ArchiveFile(name = "movie.ogv", format = "Ogg Video", size = ArchiveStringValue("200000000")),
            ArchiveFile(name = "preview.mp4", format = "MPEG4", size = ArchiveStringValue("25000000")),
            ArchiveFile(name = "movie_hd.mp4", format = "h.264", size = ArchiveStringValue("950000000")),
            ArchiveFile(name = "movie_sd.mp4", format = "MPEG4", size = ArchiveStringValue("220000000"))
        )
        assertEquals("movie_sd.mp4", ArchiveClient.selectBestMp4File(largeFiles)?.name)

        val smallOnly = listOf(
            ArchiveFile(name = "meta.xml", format = "Metadata", size = ArchiveStringValue("1024")),
            ArchiveFile(name = "short_a.mp4", format = "h.264", size = ArchiveStringValue("40000000")),
            ArchiveFile(name = "short_b.mp4", format = "MPEG4", size = ArchiveStringValue("30000000"))
        )
        assertEquals("short_a.mp4", ArchiveClient.selectBestMp4File(smallOnly)?.name)

        val noMp4 = listOf(
            ArchiveFile(name = "movie.mkv", format = "Matroska", size = ArchiveStringValue("500000000")),
            ArchiveFile(name = "movie.avi", format = "MPEG4", size = ArchiveStringValue("300000000"))
        )
        assertNull(ArchiveClient.selectBestMp4File(noMp4))
    }

    @Test
    fun formatArchiveFilename_savesUnderArchivePrefix() {
        assertEquals(
            "archive_night_of_the_living_dead.mp4",
            DownloadFilenameFormatter.formatArchiveFilename("night_of_the_living_dead")
        )
    }

    @Test
    fun formatTvEpisodeAndMovieFilename_matchesExpectedUnderscoreConvention() {
        assertEquals(
            "The_Agency_2024_S01E05_SVTV.mp4",
            DownloadFilenameFormatter.format(
                mediaType = "tv",
                title = "The Agency",
                releaseYear = "2024",
                season = 1,
                episode = 5,
                quality = DownloadQuality.HD_720
            )
        )
        assertEquals(
            "The_Hunger_Games_Sunrise_on_the_Reaping_2026_720p_SVTV.mp4",
            DownloadFilenameFormatter.format(
                mediaType = "movie",
                title = "The Hunger Games: Sunrise on the Reaping",
                releaseYear = "2026-11-20",
                quality = DownloadQuality.HD_720
            )
        )
    }

    @Test
    fun sampleStreamUrl_usesBigBuckBunny320x180WithAsciiX() {
        assertEquals(
            "https://download.blender.org/peach/bigbuckbunny_movies/BigBuckBunny_320x180.mp4",
            SampleStreamCatalog.DEFAULT_SAMPLE_MP4
        )
        assertFalse(SampleStreamCatalog.DEFAULT_SAMPLE_MP4.contains("×"))
    }

    @Test
    fun isDirectMp4Url_acceptsMp4AndRejectsEmbedPages() {
        assertTrue(DownloadRepository.isDirectMp4Url(SampleStreamCatalog.DEFAULT_SAMPLE_MP4))
        assertTrue(DownloadRepository.isDirectMp4Url("https://archive.org/download/test/film.mp4?dl=1"))
        assertFalse(DownloadRepository.isDirectMp4Url("https://archive.org/details/night_of_the_living_dead"))
        assertFalse(DownloadRepository.isDirectMp4Url("https://www.youtube.com/watch?v=abc"))
        assertFalse(DownloadRepository.isDirectMp4Url("ftp://example.com/film.mp4"))
    }

    @Test
    fun formatDownloadManagerReason_surfacesSpecificColumnReason() {
        val msg403 = DownloadRepository.formatDownloadManagerReason(403)
        assertTrue(msg403.contains("403"))

        val msg404 = DownloadRepository.formatDownloadManagerReason(404)
        assertTrue(msg404.contains("404"))
        assertFalse(msg404.contains("403"))

        val msgSpace = DownloadRepository.formatDownloadManagerReason(DownloadManager.ERROR_INSUFFICIENT_SPACE)
        assertTrue(msgSpace.contains(DownloadManager.ERROR_INSUFFICIENT_SPACE.toString()))

        val msgFileError = DownloadRepository.formatDownloadManagerReason(DownloadManager.ERROR_FILE_ERROR)
        assertTrue(msgFileError.contains(DownloadRepository.DOWNLOAD_SUBFOLDER))
    }

    @Test
    fun appUpdateChecker_comparesVersionsAndExtractsLatestRelease() {
        assertTrue(AppUpdateChecker.compareVersions("1.1", "1.0") > 0)
        assertTrue(AppUpdateChecker.compareVersions("1.0.2", "1.0.1") > 0)
        assertTrue(AppUpdateChecker.compareVersions("2.0", "1.9.9") > 0)
        assertEquals(0, AppUpdateChecker.compareVersions("v1.0.0", "1.0"))
        assertTrue(AppUpdateChecker.compareVersions("1.0", "1.2") < 0)

        val sampleHtml = """
            <div class="tgme_widget_message_text js-message_text" dir="auto">
                SVTV v1.2 is out now!
            </div>
            <div class="tgme_widget_message_text js-message_text" dir="auto">
                Update v1.3.1 available for download.
            </div>
        """.trimIndent()
        assertEquals("1.3.1", AppUpdateChecker.extractLatestVersionFromHtml(sampleHtml))
        assertNull(AppUpdateChecker.extractLatestVersionFromHtml("<div class=\"tgme_widget_message_text\">Welcome to SVTV Movies!</div>"))
    }
}
