package com.kiosknight.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.kiosknight.app.admin.DevicePolicyController
import com.kiosknight.app.data.KioskPreferences
import com.kiosknight.app.ui.KioskKnightApp
import com.kiosknight.app.ui.KioskKnightTheme

class MainActivity : ComponentActivity() {
    private lateinit var prefs: KioskPreferences
    private lateinit var policy: DevicePolicyController
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = KioskPreferences(this)
        policy = DevicePolicyController(this)
        if (policy.isDeviceOwner() && policy.isKioskActive() && prefs.load().isValid()) {
            // If the launcher/recents/quick-switch opens this screen while kiosk is active,
            // immediately return to the kiosk instead of exposing the setup UI.
            startActivity(
                Intent(this, com.kiosknight.app.ui.KioskActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            )
            finish()
            return
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        policy.captureOriginalHomeIfNeeded()
        intent?.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }?.let {
            Toast.makeText(this, it, Toast.LENGTH_LONG).show()
        }
        setContent {
            KioskKnightTheme {
                KioskKnightApp(prefs = prefs, policy = policy, resumeTick = resumeTick)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (policy.isDeviceOwner() && policy.isKioskActive() && prefs.load().isValid() && !isFinishing) {
            startActivity(
                Intent(this, com.kiosknight.app.ui.KioskActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            )
            finish()
            return
        }
        resumeTick++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }?.let {
            Toast.makeText(this, it, Toast.LENGTH_LONG).show()
        }
        resumeTick++
    }

    companion object {
        const val EXTRA_MESSAGE = "com.kiosknight.app.extra.MESSAGE"
    }
}
