package com.kiosknight.app.data

import android.content.Context

class KioskPreferences(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): KioskConfig {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return KioskConfig()
        return KioskConfig.fromJson(raw)
    }

    fun save(config: KioskConfig) {
        prefs.edit().putString(KEY_CONFIG, config.toJson()).apply()
    }

    companion object {
        private const val PREFS_NAME = "kiosknight_config"
        private const val KEY_CONFIG = "kiosk_config"
    }
}
