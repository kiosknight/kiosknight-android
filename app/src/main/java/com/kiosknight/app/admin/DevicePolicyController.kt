package com.kiosknight.app.admin

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.util.Log
import androidx.annotation.RequiresApi
import com.kiosknight.app.ui.KioskHomeActivity

/**
 * Thin wrapper around DevicePolicyManager for Device Owner kiosk mode.
 *
 * KioskKnight must be provisioned as Device Owner once per device:
 *   adb shell dpm set-device-owner com.kiosknight.app/.admin.KioskDeviceAdminReceiver
 */
class DevicePolicyController(context: Context) {
    private val appContext = context.applicationContext
    private val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val admin = ComponentName(appContext, KioskDeviceAdminReceiver::class.java)
    private val policyPrefs: SharedPreferences =
        appContext.getSharedPreferences("kiosknight_policy", Context.MODE_PRIVATE)

    fun isDeviceOwner(): Boolean = try {
        dpm.isDeviceOwnerApp(appContext.packageName)
    } catch (_: Exception) {
        false
    }

    /** Allowlist our own WebView kiosk activity and enable lock task features. */
    fun configureUrlKiosk() {
        dpm.setLockTaskPackages(admin, arrayOf(appContext.packageName))
        applyLockTaskFeatures()
        applyUserRestrictions()
        // Notifications require LOCK_TASK_FEATURE_HOME, so intercept Home with our gate too.
        setKioskHome()
        setKioskActive(true)
    }

    /** Allowlist both KioskKnight and the target app so the target can be launched into lock task. */
    fun configureAppKiosk(targetPackage: String) {
        dpm.setLockTaskPackages(admin, arrayOf(appContext.packageName, targetPackage))
        applyLockTaskFeatures()
        applyUserRestrictions()
        setKioskHome()
        setKioskActive(true)
    }

    fun isKioskActive(): Boolean = policyPrefs.getBoolean(KEY_KIOSK_ACTIVE, false)

    private fun setKioskActive(active: Boolean) {
        policyPrefs.edit().putBoolean(KEY_KIOSK_ACTIVE, active).apply()
    }

    private fun homeFilter(): IntentFilter = IntentFilter(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
        addCategory(Intent.CATEGORY_DEFAULT)
    }

    /** First real HOME activity that is not KioskKnight, the framework fallback, or Settings' FallbackHome. */
    private fun findLauncherComponent(): ComponentName? {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val candidates = appContext.packageManager.queryIntentActivities(intent, 0)
                .mapNotNull { it.activityInfo }
                .filter {
                    it.packageName != appContext.packageName &&
                        it.packageName != "android" &&
                        it.packageName != "com.android.settings"
                }
            val chosen = candidates.firstOrNull {
                (it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            } ?: candidates.firstOrNull()
            chosen?.let { ComponentName(it.packageName, it.name) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Called from the main app (before kiosk starts) so we know which launcher to restore after
     * temporarily making KioskHomeActivity the preferred HOME activity. No-op once saved or when
     * KioskKnight already holds the HOME role.
     */
    fun captureOriginalHomeIfNeeded() {
        if (policyPrefs.getString(KEY_ORIGINAL_HOME, null) != null) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val roleManager = appContext.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                if (roleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true) return
            } catch (_: Exception) {
            }
        }
        val launcher = findLauncherComponent() ?: return
        policyPrefs.edit()
            .putString(KEY_ORIGINAL_HOME, launcher.flattenToString())
            .apply()
        Log.d(TAG, "Saved original HOME: $launcher")
    }

    /**
     * Make KioskHomeActivity the persistent preferred HOME activity while app kiosk is active.
     * Pressing the system Home button then opens the KioskKnight gate (Back to app / Exit with PIN)
     * instead of the launcher, without needing overlay permission.
     */
    private fun setKioskHome() {
        captureOriginalHomeIfNeeded()
        try {
            // Remove any previously restored launcher preference first; the policy engine keeps
            // one persistent preferred HOME value per filter.
            policyPrefs.getString(KEY_ORIGINAL_HOME, null)?.let { saved ->
                ComponentName.unflattenFromString(saved)?.let { original ->
                    if (original.packageName != appContext.packageName) {
                        try {
                            dpm.clearPackagePersistentPreferredActivities(
                                admin,
                                original.packageName
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
            }
            try {
                dpm.clearPackagePersistentPreferredActivities(admin, appContext.packageName)
            } catch (_: Exception) {
            }
            dpm.addPersistentPreferredActivity(
                admin,
                homeFilter(),
                ComponentName(appContext, KioskHomeActivity::class.java)
            )
            Log.d(TAG, "Kiosk HOME set")
        } catch (e: Exception) {
            Log.w(TAG, "setKioskHome failed", e)
        }
    }

    private fun clearKioskHome() {
        try {
            dpm.clearPackagePersistentPreferredActivities(admin, appContext.packageName)
        } catch (e: Exception) {
            Log.w(TAG, "clearKioskHome failed", e)
        }
        // Clearing the policy leaves no default HOME on some builds; restore the launcher we saved.
        val saved = policyPrefs.getString(KEY_ORIGINAL_HOME, null) ?: return
        val component = ComponentName.unflattenFromString(saved) ?: return
        if (component.packageName == appContext.packageName) return
        try {
            dpm.addPersistentPreferredActivity(admin, homeFilter(), component)
            Log.d(TAG, "Restored preferred HOME to $component")
        } catch (e: Exception) {
            Log.w(TAG, "restore preferred HOME failed", e)
        }
    }

    private fun applyLockTaskFeatures() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Android requires HOME whenever NOTIFICATIONS is enabled in lock task mode.
            // Notifications are how the PIN-protected exit screen is opened.
            dpm.setLockTaskFeatures(
                admin,
                DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS or
                    DevicePolicyManager.LOCK_TASK_FEATURE_HOME
            )
        }
    }

    private fun applyUserRestrictions() {
        try {
            dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER)
        } catch (_: Exception) {
        }
    }

    private fun clearUserRestrictions() {
        try {
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_ADD_USER)
        } catch (_: Exception) {
        }
    }

    /** Leave lock task mode and remove our device restrictions. PIN verification must happen before calling this. */
    fun exitKiosk(activity: Activity?) {
        setKioskActive(false)
        // Stop lock task while it is still active so SystemUI/Launcher can restore gesture navigation.
        // Clearing the allowlist first can make lockTaskModeState report NONE and skip stopLockTask().
        try {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                activity?.stopLockTask()
            }
        } catch (_: Exception) {
        }
        try {
            if (isDeviceOwner()) dpm.setLockTaskPackages(admin, emptyArray())
        } catch (_: Exception) {
        }
        clearKioskHome()
        clearUserRestrictions()
    }

    /** Pass as the options bundle to Activity.startActivity to launch an allowlisted app in lock task mode. */
    @RequiresApi(Build.VERSION_CODES.P)
    fun lockTaskLaunchOptions(): Bundle {
        return ActivityOptions.makeBasic().setLockTaskEnabled(true).toBundle()
    }

    companion object {
        private const val TAG = "KioskPolicy"
        private const val KEY_ORIGINAL_HOME = "original_home"
        private const val KEY_KIOSK_ACTIVE = "kiosk_active"
    }
}
