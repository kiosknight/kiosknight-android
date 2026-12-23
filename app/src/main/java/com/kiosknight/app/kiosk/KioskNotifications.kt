package com.kiosknight.app.kiosk

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.kiosknight.app.R
import com.kiosknight.app.ui.KioskActivity

/**
 * Ongoing notification shown while kiosk mode is active.
 * Tapping it opens KioskActivity in exit-prompt mode, which asks for the PIN.
 */
object KioskNotifications {
    private const val CHANNEL_ID = "kiosk_session"
    private const val NOTIFICATION_ID = 1001

    fun show(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Kiosk session",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown while KioskKnight is locking the tablet"
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)

        val intent = Intent(context, KioskActivity::class.java).apply {
            action = KioskActivity.ACTION_EXIT_PROMPT
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle("KioskKnight is running")
            .setContentText("Tap to exit kiosk mode (PIN required)")
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .build()
        try {
            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted (Android 13+). URL mode still has the corner long-press.
        }
    }

    fun cancel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID)
    }
}
