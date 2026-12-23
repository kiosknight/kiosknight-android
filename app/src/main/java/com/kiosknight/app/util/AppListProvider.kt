package com.kiosknight.app.util

import android.content.Context
import android.content.Intent

data class LaunchableApp(
    val label: String,
    val packageName: String
)

object AppListProvider {
    /** Returns launchable apps on this device, excluding KioskKnight itself. Call off the main thread. */
    fun load(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(intent, 0)
        val result = ArrayList<LaunchableApp>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName) continue
            result.add(
                LaunchableApp(
                    label = info.loadLabel(pm).toString().ifBlank { pkg },
                    packageName = pkg
                )
            )
        }
        return result
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
}
