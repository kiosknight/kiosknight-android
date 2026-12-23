package com.kiosknight.app.data

import org.json.JSONArray
import org.json.JSONObject

enum class KioskMode { APP, URL }

/**
 * Everything KioskKnight needs to enter and leave kiosk mode.
 * Stored as JSON in private SharedPreferences.
 */
data class KioskConfig(
    val mode: KioskMode = KioskMode.URL,
    val targetPackage: String = "",
    val targetLabel: String = "",
    val urls: List<String> = emptyList(),
    val rotationIntervalSeconds: Int = DEFAULT_ROTATION_SECONDS,
    val pinHash: String = "",
    val pinSalt: String = "",
    val licenseKey: String = ""
) {
    val hasPin: Boolean get() = pinHash.isNotBlank() && pinSalt.isNotBlank()

    val normalizedUrls: List<String>
        get() = urls.map { normalizeUrl(it) }.filter { it.isNotEmpty() }

    fun validationErrors(): List<String> = buildList {
        if (!hasPin) add("Set a 4–8 digit exit PIN.")
        when (mode) {
            KioskMode.APP -> if (targetPackage.isBlank()) {
                add("Choose an app to keep in the foreground.")
            }

            KioskMode.URL -> {
                val normalized = normalizedUrls
                if (normalized.isEmpty()) add("Add at least one URL for kiosk mode.")
                if (normalized.any { !isHttpUrl(it) }) add("Only http:// and https:// URLs are supported.")
                if (rotationIntervalSeconds !in MIN_ROTATION_SECONDS..MAX_ROTATION_SECONDS) {
                    add("URL rotation interval must be $MIN_ROTATION_SECONDS–$MAX_ROTATION_SECONDS seconds.")
                }
            }
        }
    }

    fun isValid(): Boolean = validationErrors().isEmpty()

    fun toJson(): String = JSONObject().apply {
        put("mode", mode.name)
        put("targetPackage", targetPackage)
        put("targetLabel", targetLabel)
        put("urls", JSONArray(urls))
        put("rotationIntervalSeconds", rotationIntervalSeconds)
        put("pinHash", pinHash)
        put("pinSalt", pinSalt)
        put("licenseKey", licenseKey)
    }.toString()

    companion object {
        const val DEFAULT_ROTATION_SECONDS = 15
        const val MIN_ROTATION_SECONDS = 5
        const val MAX_ROTATION_SECONDS = 3600

        /** Adds https:// when no scheme is given; leaves other schemes alone so validation can reject them. */
        fun normalizeUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.contains("://")) trimmed else "https://$trimmed"
        }

        fun isHttpUrl(url: String): Boolean {
            return try {
                val uri = java.net.URI(url)
                val scheme = uri.scheme?.lowercase()
                (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
            } catch (_: Exception) {
                false
            }
        }

        fun fromJson(json: String): KioskConfig {
            return try {
                val o = JSONObject(json)
                val urls = mutableListOf<String>()
                val array = o.optJSONArray("urls") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val u = array.optString(i, "").trim()
                    if (u.isNotEmpty()) urls.add(u)
                }
                val mode = try {
                    KioskMode.valueOf(o.optString("mode", KioskMode.URL.name))
                } catch (_: Exception) {
                    KioskMode.URL
                }
                KioskConfig(
                    mode = mode,
                    targetPackage = o.optString("targetPackage", ""),
                    targetLabel = o.optString("targetLabel", ""),
                    urls = urls,
                    rotationIntervalSeconds = o.optInt("rotationIntervalSeconds", DEFAULT_ROTATION_SECONDS)
                        .coerceIn(MIN_ROTATION_SECONDS, MAX_ROTATION_SECONDS),
                    pinHash = o.optString("pinHash", ""),
                    pinSalt = o.optString("pinSalt", ""),
                    licenseKey = o.optString("licenseKey", "")
                )
            } catch (_: Exception) {
                KioskConfig()
            }
        }
    }
}
