package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

data class CustomHeaderConfig(
    val referer: String = "",
    val userAgent: String = "",
    val extraHeadersRaw: String = ""
) {
    val isEmpty: Boolean
        get() = referer.isBlank() && userAgent.isBlank() && extraHeadersRaw.isBlank()

    fun toHeaderMap(): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        sanitizeHeaderValue(referer)?.let { headers["Referer"] = it }
        sanitizeHeaderValue(userAgent)?.let { headers["User-Agent"] = it }

        extraHeadersRaw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) {
                val colonIndex = trimmed.indexOf(':')
                if (colonIndex > 0) {
                    val rawKey = trimmed.substring(0, colonIndex).trim()
                    val rawVal = trimmed.substring(colonIndex + 1).trim()
                    val safeKey = sanitizeHeaderName(rawKey)
                    val safeVal = sanitizeHeaderValue(rawVal)
                    if (safeKey != null && safeVal != null) {
                        headers[safeKey] = safeVal
                    }
                }
            }
        }
        return headers
    }

    fun toJsonString(): String {
        return JSONObject().apply {
            put("referer", referer)
            put("userAgent", userAgent)
            put("extraHeadersRaw", extraHeadersRaw)
        }.toString()
    }

    fun summaryLabel(): String {
        val map = toHeaderMap()
        if (map.isEmpty()) return "Default headers"
        return map.keys.joinToString(", ")
    }

    companion object {
        const val MOBILE_CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        const val DESKTOP_CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        fun fromJsonString(raw: String?): CustomHeaderConfig {
            if (raw.isNullOrBlank()) return CustomHeaderConfig()
            return try {
                val obj = JSONObject(raw)
                CustomHeaderConfig(
                    referer = obj.optString("referer", ""),
                    userAgent = obj.optString("userAgent", ""),
                    extraHeadersRaw = obj.optString("extraHeadersRaw", "")
                )
            } catch (_: Exception) {
                CustomHeaderConfig()
            }
        }

        private fun sanitizeHeaderName(name: String): String? {
            val cleaned = name.trim().filter { c -> c in '\u0021'..'\u007E' && c != ':' }
            return cleaned.takeIf { it.isNotEmpty() }
        }

        private fun sanitizeHeaderValue(value: String): String? {
            val cleaned = value.trim().replace("\r", "").replace("\n", "")
            return cleaned.takeIf { it.isNotEmpty() }
        }
    }
}

data class CustomHeaderPreset(
    val id: String,
    val label: String,
    val config: CustomHeaderConfig
) {
    companion object {
        fun listFromJson(raw: String?): List<CustomHeaderPreset> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            CustomHeaderPreset(
                                id = obj.optString("id"),
                                label = obj.optString("label"),
                                config = CustomHeaderConfig(
                                    referer = obj.optString("referer", ""),
                                    userAgent = obj.optString("userAgent", ""),
                                    extraHeadersRaw = obj.optString("extraHeadersRaw", "")
                                )
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun listToJson(presets: List<CustomHeaderPreset>): String {
            val arr = JSONArray()
            presets.forEach { preset ->
                arr.put(
                    JSONObject().apply {
                        put("id", preset.id)
                        put("label", preset.label)
                        put("referer", preset.config.referer)
                        put("userAgent", preset.config.userAgent)
                        put("extraHeadersRaw", preset.config.extraHeadersRaw)
                    }
                )
            }
            return arr.toString()
        }
    }
}
