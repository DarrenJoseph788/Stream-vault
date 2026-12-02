package com.example.data.model

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class CustomHeaderConfig(
    val referer: String = "",
    val userAgent: String = MOBILE_CHROME_UA,
    val extraHeadersRaw: String = ""
) {
    fun toHeaderMap(): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        if (referer.isNotBlank()) {
            headers["Referer"] = referer.trim()
        }
        if (userAgent.isNotBlank()) {
            headers["User-Agent"] = userAgent.trim()
        }
        extraHeadersRaw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            val idx = trimmed.indexOf(':')
            if (idx > 0 && idx < trimmed.length - 1) {
                val key = trimmed.substring(0, idx).trim()
                val value = trimmed.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    headers[key] = value
                }
            }
        }
        return headers
    }

    fun toJson(): String = adapter.toJson(this)

    companion object {
        const val MOBILE_CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        private val adapter = moshi.adapter(CustomHeaderConfig::class.java)

        fun fromJson(raw: String?): CustomHeaderConfig {
            if (raw.isNullOrBlank()) return CustomHeaderConfig()
            return runCatching { adapter.fromJson(raw) }.getOrNull() ?: CustomHeaderConfig()
        }
    }
}
