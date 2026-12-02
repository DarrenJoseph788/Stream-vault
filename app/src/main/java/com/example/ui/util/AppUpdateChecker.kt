package com.example.ui.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface AppUpdateResult {
    val currentVersion: String
    val releaseUrl: String

    data class UpdateAvailable(
        override val currentVersion: String,
        val latestVersion: String,
        override val releaseUrl: String
    ) : AppUpdateResult

    data class UpToDate(
        override val currentVersion: String,
        override val releaseUrl: String
    ) : AppUpdateResult

    data class CheckFailed(
        override val currentVersion: String,
        val message: String,
        override val releaseUrl: String
    ) : AppUpdateResult
}

object AppUpdateChecker {
    const val CONTACT_TELEGRAM_URL = "https://t.me/svtvmovies"
    private const val CHANNEL_WEB_URL = "https://t.me/s/svtvmovies"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val messageBlockRegex = Regex(
        """<div class="tgme_widget_message_text[^"]*"[^>]*>(.*?)</div>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val releaseVersionRegex = Regex(
        """\b(?:svtv|version|ver\.?|update|release)\s*v?(\d+\.\d+(?:\.\d+)?)\b|\bv(\d+\.\d+(?:\.\d+)?)\b""",
        RegexOption.IGNORE_CASE
    )

    suspend fun checkForUpdates(currentVersion: String): AppUpdateResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(CHANNEL_WEB_URL)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                )
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AppUpdateResult.CheckFailed(
                        currentVersion = currentVersion,
                        message = "Update check returned HTTP ${response.code}. Visit Telegram for the latest release.",
                        releaseUrl = CONTACT_TELEGRAM_URL
                    )
                }

                val html = response.body?.string().orEmpty()
                val latest = extractLatestVersionFromHtml(html)
                if (latest != null && compareVersions(latest, currentVersion) > 0) {
                    AppUpdateResult.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = latest,
                        releaseUrl = CONTACT_TELEGRAM_URL
                    )
                } else {
                    AppUpdateResult.UpToDate(
                        currentVersion = currentVersion,
                        releaseUrl = CONTACT_TELEGRAM_URL
                    )
                }
            }
        } catch (e: Exception) {
            AppUpdateResult.CheckFailed(
                currentVersion = currentVersion,
                message = "Unable to check right now. Verify your connection or check our Telegram channel.",
                releaseUrl = CONTACT_TELEGRAM_URL
            )
        }
    }

    fun extractLatestVersionFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val blocks = messageBlockRegex.findAll(html).map { match ->
            htmlTagRegex.replace(match.groupValues[1], " ")
        }.toList()

        val searchTargets = if (blocks.isNotEmpty()) blocks else listOf(htmlTagRegex.replace(html, " "))
        var highest: String? = null

        for (text in searchTargets) {
            for (match in releaseVersionRegex.findAll(text)) {
                val candidate = match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
                if (candidate.isNotEmpty() && (highest == null || compareVersions(candidate, highest) > 0)) {
                    highest = candidate
                }
            }
        }
        return highest
    }

    fun compareVersions(candidate: String, current: String): Int {
        val a = parseVersionParts(candidate)
        val b = parseVersionParts(current)
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').map { part ->
            part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }
}
