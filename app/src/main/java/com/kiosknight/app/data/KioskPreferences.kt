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

    /** True once the first-launch onboarding (including setting an exit PIN) has been finished. */
    fun isOnboardingComplete(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)

    fun setOnboardingComplete(complete: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, complete).apply()
    }

    companion object {
        private const val PREFS_NAME = "kiosknight_config"
        private const val KEY_CONFIG = "kiosk_config"
        private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
    }
}
