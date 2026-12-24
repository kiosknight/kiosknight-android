package com.kiosknight.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri

const val DEVICE_OWNER_GUIDE_URL = "https://kiosknight.com/device-owner"

fun openExternalUrl(context: Context, url: String) {
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}
