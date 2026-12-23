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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        prefs = KioskPreferences(this)
        policy = DevicePolicyController(this)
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
