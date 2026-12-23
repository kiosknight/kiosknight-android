package com.kiosknight.app.admin

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import androidx.annotation.RequiresApi

/**
 * Thin wrapper around DevicePolicyManager for Device Owner kiosk mode.
 *
 * KioskKnight must be provisioned as Device Owner once per tablet:
 *   adb shell dpm set-device-owner com.kiosknight.app/.admin.KioskDeviceAdminReceiver
 */
class DevicePolicyController(context: Context) {
    private val appContext = context.applicationContext
    private val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val admin = ComponentName(appContext, KioskDeviceAdminReceiver::class.java)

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
    }

    /** Allowlist both KioskKnight and the target app so the target can be launched into lock task. */
    fun configureAppKiosk(targetPackage: String) {
        dpm.setLockTaskPackages(admin, arrayOf(appContext.packageName, targetPackage))
        applyLockTaskFeatures()
        applyUserRestrictions()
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
        try {
            if (isDeviceOwner()) dpm.setLockTaskPackages(admin, emptyArray())
        } catch (_: Exception) {
        }
        clearUserRestrictions()
        try {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                activity?.stopLockTask()
            }
        } catch (_: Exception) {
        }
    }

    /** Pass as the options bundle to Activity.startActivity to launch an allowlisted app in lock task mode. */
    @RequiresApi(Build.VERSION_CODES.P)
    fun lockTaskLaunchOptions(): Bundle {
        return ActivityOptions.makeBasic().setLockTaskEnabled(true).toBundle()
    }
}
