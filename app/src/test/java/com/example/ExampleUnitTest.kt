package com.example

import com.example.data.ads.AdMobController
import com.example.data.local.JellyfinConfig
import com.example.data.model.AdMobSettings
import com.example.data.model.AdMobTestIds
import com.example.data.model.CustomHeaderConfig
import com.example.data.model.DownloadQuality
import com.example.data.model.SampleStreamCatalog
import com.example.data.model.StreamServer
import com.example.data.remote.ArchiveIdentifierMapper
import com.example.data.remote.ArchiveMetadataFile
import com.example.data.remote.ArchiveMetadataResponse
import com.example.data.remote.ArchiveSearchDoc
import com.example.data.remote.DirectMediaResolver
import com.example.data.remote.MediaStreamResolver
import com.example.data.remote.StreamKind
import com.example.data.remote.StreamResolutionResult
import com.example.data.remote.StreamUrlClassifier
import com.example.data.repository.DownloadRepository
import com.example.ui.util.AppUpdateChecker
import com.example.ui.util.DownloadFilenameFormatter
import com.streamvault.downloads.DownloadOutcome
import com.streamvault.downloads.JellyfinConfig as StreamVaultJellyfinConfig
import com.streamvault.downloads.MediaDownloadRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ExampleUnitTest {

    @Test
    fun streamServer_buildsValidVidlinkUrlsAndPrunedSupportedList() {
        assertEquals(listOf(StreamServer.VIDLINK), StreamServer.entries)

        val movieUrl = StreamServer.VIDLINK.buildEmbedUrl("movie", 550)
        assertTrue(movieUrl.startsWith("https://vidlink.pro/movie/550"))

        val tvUrl = StreamServer.VIDLINK.buildEmbedUrl("tv", 1396, season = 2, episode = 5)
        assertTrue(tvUrl.startsWith("https://vidlink.pro/tv/1396/2/5"))
    }

    @Test
    fun formatTvEpisodeFilename_matchesExpectedUnderscoreConvention() {
        val result = DownloadFilenameFormatter.format(
            mediaType = "tv",
            title = "The Agency",
            releaseYear = "2024",
            season = 1,
            episode = 5,
            quality = DownloadQuality.HD_720
        )
        assertEquals("The_Agency_2024_S01E05_kimoiTV.com.mkv", result)
    }

    @Test
    fun formatMovieFilename_matchesExpectedUnderscoreConvention() {
        val result = DownloadFilenameFormatter.format(
            mediaType = "movie",
            title = "The Hunger Games: Sunrise on the Reaping",
            releaseYear = "2026-11-20",
            quality = DownloadQuality.HD_720
        )
        assertEquals("The_Hunger_Games_Sunrise_on_the_Reaping_2026_720p_SVTV.mp4", result)
    }

    @Test
    fun formatFilename_stripsSpecialCharsAndCollapsesUnderscores() {
        val result = DownloadFilenameFormatter.format(
            mediaType = "movie",
            title = "Café & Don't Look — Up!!!",
            releaseYear = "—",
            quality = DownloadQuality.FHD_1080
        )
        assertEquals("Cafe_Dont_Look_Up_1080p_SVTV.mp4", result)
    }

    @Test
    fun isValidDirectMediaUrl_rejectsEmbedPagesAndNonHttps() {
        assertTrue(
            MediaStreamResolver.isValidDirectMediaUrl(
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
            )
        )
        assertFalse(MediaStreamResolver.isValidDirectMediaUrl("http://example.com/video.mp4"))
        assertFalse(MediaStreamResolver.isValidDirectMediaUrl("https://vidlink.pro/movie/12345"))
        assertFalse(MediaStreamResolver.isValidDirectMediaUrl("https://vidlink.pro/tv/123/1/1"))
        assertFalse(MediaStreamResolver.isValidDirectMediaUrl("https://www.youtube.com/watch?v=abc"))
    }

    @Test
    fun isMediaContentType_rejectsHtmlAndAcceptsVideo() {
        assertTrue(MediaStreamResolver.isMediaContentType("video/mp4", "https://cdn.example.com/a.mp4"))
        assertTrue(MediaStreamResolver.isMediaContentType("application/vnd.apple.mpegurl", "https://cdn.example.com/master.m3u8"))
        assertTrue(MediaStreamResolver.isMediaContentType("application/x-mpegurl", "https://cdn.example.com/playlist"))
        assertTrue(MediaStreamResolver.isMediaContentType("application/octet-stream", "https://cdn.example.com/stream"))
        assertTrue(MediaStreamResolver.isMediaContentType(null, "https://cdn.example.com/video.mp4"))
        assertFalse(MediaStreamResolver.isMediaContentType("text/html; charset=utf-8", "https://cdn.example.com/video.mp4"))
        assertFalse(MediaStreamResolver.isMediaContentType("application/json", "https://cdn.example.com/api"))
    }

    @Test
    fun streamUrlClassifier_distinguishesMp4HlsAndAds() {
        assertEquals(
            StreamKind.DIRECT_VIDEO,
            StreamUrlClassifier.classifyStreamUrl("https://cdn.example.com/movies/file.mp4?token=abc")
        )
        assertEquals(
            StreamKind.HLS_MANIFEST,
            StreamUrlClassifier.classifyStreamUrl("https://edge.cdn.net/hls/master.m3u8?sig=xyz")
        )
        assertEquals(
            StreamKind.NONE,
            StreamUrlClassifier.classifyStreamUrl("https://doubleclick.net/pixel.mp4")
        )
        assertEquals(
            StreamKind.NONE,
            StreamUrlClassifier.classifyStreamUrl("https://cdn.example.com/seg-001.ts")
        )
    }

    @Test
    fun formatHttpFailureReason_andSampleMp4_matchRequirements() {
        assertEquals(
            "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            SampleStreamCatalog.DEFAULT_SAMPLE_MP4
        )

        val msg403 = DownloadRepository.formatHttpFailureReason(403)
        assertFalse(msg403.contains("check URL"))
        assertTrue(msg403.contains("403"))

        val msg404 = DownloadRepository.formatHttpFailureReason(404)
        assertTrue(msg404.contains("404"))
        assertFalse(msg404.contains("403"))

        val msg500 = DownloadRepository.formatHttpFailureReason(502, "Bad Gateway")
        assertTrue(msg500.contains("502"))
        assertTrue(msg500.contains("Bad Gateway"))

        val excMsg = DownloadRepository.formatExceptionReason(IOException("Connection reset"))
        assertEquals("IOException: Connection reset", excMsg)
    }

    @Test
    fun streamResolutionMessageAndHeaders_matchArchitectureRequirements() {
        assertEquals(
            "Offline download unavailable for this title",
            StreamResolutionResult.DEFAULT_UNAVAILABLE_MESSAGE
        )
        val headers = CustomHeaderConfig(
            referer = "https://vidlink.pro/",
            userAgent = CustomHeaderConfig.MOBILE_CHROME_UA,
            extraHeadersRaw = "Origin: https://vidlink.pro\nCookie: session=abc"
        ).toHeaderMap()
        assertEquals("https://vidlink.pro/", headers["Referer"])
        assertEquals(CustomHeaderConfig.MOBILE_CHROME_UA, headers["User-Agent"])
        assertEquals("https://vidlink.pro", headers["Origin"])
        assertEquals("session=abc", headers["Cookie"])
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
                SVTV v1.2 is out now with faster stream extraction!
            </div>
            <div class="tgme_widget_message_text js-message_text" dir="auto">
                Update v1.3.1 available for download.
            </div>
        """.trimIndent()
        assertEquals("1.3.1", AppUpdateChecker.extractLatestVersionFromHtml(sampleHtml))
        assertNull(AppUpdateChecker.extractLatestVersionFromHtml("<div class=\"tgme_widget_message_text\">Welcome to SVTV Movies!</div>"))
    }

    @Test
    fun archiveResolver_filtersZeroSizeAndBuildsPrimaryAndServerFallbackUrls() {
        val metadata = ArchiveMetadataResponse(
            server = "ia800201.us.archive.org",
            dir = "/17/items/night_living_dead",
            files = listOf(
                ArchiveMetadataFile(name = "empty.mp4", format = "MPEG4", size = "0"),
                ArchiveMetadataFile(name = "poster.jpg", format = "JPEG", size = "50000"),
                ArchiveMetadataFile(name = "clip (1968).webm", format = "WebM", size = "12000000"),
                ArchiveMetadataFile(name = "sub/Feature Film (1968).mp4", format = "MPEG4", size = 350000000L)
            )
        )
        val urls = DirectMediaResolver.selectBestArchiveMediaUrls("Night_1968", metadata)
        assertEquals(
            listOf(
                "https://archive.org/download/Night_1968/sub/Feature%20Film%20%281968%29.mp4",
                "https://ia800201.us.archive.org/17/items/night_living_dead/sub/Feature%20Film%20%281968%29.mp4",
                "https://archive.org/download/Night_1968/clip%20%281968%29.webm",
                "https://ia800201.us.archive.org/17/items/night_living_dead/clip%20%281968%29.webm"
            ),
            urls
        )
        assertEquals("Night_of_the_Living_Dead_1968", ArchiveIdentifierMapper.findIdentifier(10331, "movie", "Night of the Living Dead"))
        assertNull(ArchiveIdentifierMapper.findIdentifier(10331, "tv", "Night of the Living Dead"))
        assertNull(ArchiveIdentifierMapper.findIdentifier(999999, "movie", "Clayface"))

        val searchDocs = listOf(
            ArchiveSearchDoc(identifier = "unrelated_doc", title = "Something Else", year = 2020, downloads = 99999L),
            ArchiveSearchDoc(identifier = "charade_wrong_year", title = "Charade (2002)", year = 2002, downloads = 50000L),
            ArchiveSearchDoc(identifier = "charade_1963_hd", title = "Charade (1963)", year = 1963, downloads = 12000L)
        )
        assertEquals(
            listOf("charade_1963_hd", "charade_wrong_year"),
            DirectMediaResolver.selectMatchingArchiveIdentifiers(searchDocs, "Charade", "1963")
        )
    }

    @Test
    fun jellyfinConfig_andStreamVaultDownloadModels_matchSpecification() {
        assertNull(JellyfinConfig.normalizeServerUrl(""))
        assertNull(JellyfinConfig.normalizeServerUrl("MY_JELLYFIN_SERVER_URL"))
        assertEquals("http://192.168.1.50:8096", JellyfinConfig.normalizeServerUrl("http://192.168.1.50:8096/"))
        assertEquals("https://media.example.com/jf", JellyfinConfig.normalizeServerUrl("media.example.com/jf/"))
        assertEquals("", JellyfinConfig.normalizeApiKey("MY_JELLYFIN_API_KEY"))
        assertEquals("secret123", JellyfinConfig.normalizeApiKey(" secret123 "))

        val jfConfig = StreamVaultJellyfinConfig(
            serverUrl = "https://jellyfin.example.com",
            apiKey = "secret123"
        )
        assertEquals("https://jellyfin.example.com", jfConfig.serverUrl)
        assertEquals("secret123", jfConfig.apiKey)

        val request = MediaDownloadRequest(
            title = "The Agency",
            year = "2024",
            season = 1,
            episode = 5,
            tmdbId = "12345",
            isSeries = true
        )
        assertTrue(request.isSeries)
        assertEquals("720p", request.quality)
        assertEquals(
            "Offline download unavailable for this title",
            DownloadOutcome.Unavailable().reason
        )
    }

    @Test
    fun adMobPolicy_cooldownAndTestIdResolution_workAsExpected() {
        assertFalse(AdMobController.isWithinInterstitialCooldown(0L, 1_000L))
        assertTrue(AdMobController.isWithinInterstitialCooldown(10_000L, 15_000L))
        assertFalse(AdMobController.isWithinInterstitialCooldown(10_000L, 20_000L))
        assertFalse(AdMobController.isWithinInterstitialCooldown(10_000L, 25_000L))

        val testSettings = AdMobSettings(
            testMode = true,
            bannerAdUnitId = "ca-app-pub-111/222",
            interstitialAdUnitId = "ca-app-pub-111/333"
        )
        assertEquals(AdMobTestIds.TEST_BANNER_UNIT_ID, testSettings.effectiveBannerUnitId)
        assertEquals(AdMobTestIds.TEST_INTERSTITIAL_UNIT_ID, testSettings.effectiveInterstitialUnitId)

        val liveSettings = testSettings.copy(testMode = false)
        assertEquals("ca-app-pub-111/222", liveSettings.effectiveBannerUnitId)
        assertEquals("ca-app-pub-111/333", liveSettings.effectiveInterstitialUnitId)
    }
}
