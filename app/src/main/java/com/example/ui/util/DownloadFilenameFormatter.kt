package com.example.ui.util

import com.example.data.model.DownloadQuality
import java.text.Normalizer

object DownloadFilenameFormatter {

    private val NON_ALNUM_REGEX = Regex("[^A-Za-z0-9]+")
    private val MULTI_UNDERSCORE_REGEX = Regex("_+")
    private val YEAR_REGEX = Regex("\\b(19\\d{2}|20\\d{2})\\b")

    fun format(
        mediaType: String,
        title: String,
        releaseYear: String?,
        season: Int? = null,
        episode: Int? = null,
        quality: DownloadQuality = DownloadQuality.HD_720
    ): String {
        val cleanTitle = sanitizeToken(title).ifBlank { "SVTV_Media" }
        val cleanYear = extractYear(releaseYear)

        val parts = mutableListOf(cleanTitle)
        if (cleanYear.isNotEmpty()) {
            parts.add(cleanYear)
        }

        if (mediaType.equals("tv", ignoreCase = true) && season != null && episode != null) {
            val s = season.coerceAtLeast(0).toString().padStart(2, '0')
            val e = episode.coerceAtLeast(0).toString().padStart(2, '0')
            parts.add("S${s}E${e}")
        } else {
            val qualityToken = sanitizeToken(quality.label.substringBefore(" "))
                .ifBlank { "720p" }
            parts.add(qualityToken)
        }

        parts.add("SVTV")

        val base = MULTI_UNDERSCORE_REGEX.replace(parts.joinToString("_"), "_").trim('_')
        return "$base.mp4"
    }

    fun formatArchiveFilename(identifier: String): String {
        val safeId = identifier.trim()
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .ifBlank { "movie" }
        return "archive_${safeId}.mp4"
    }

    fun sanitizeToken(raw: String): String {
        if (raw.isBlank()) return ""
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace("'", "")
            .replace("\u2019", "")
        return NON_ALNUM_REGEX.replace(normalized, "_")
            .let { MULTI_UNDERSCORE_REGEX.replace(it, "_") }
            .trim('_')
    }

    fun extractYear(raw: String?): String {
        val trimmed = raw.orEmpty().trim()
        if (trimmed.isEmpty()) return ""
        YEAR_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it }
        val fourDigits = trimmed.take(4)
        return if (fourDigits.length == 4 && fourDigits.all { it.isDigit() }) fourDigits else ""
    }
}
