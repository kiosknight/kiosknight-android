package com.kiosknight.app.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kiosknight.app.BuildConfig
import com.kiosknight.app.MainActivity
import com.kiosknight.app.R
import com.kiosknight.app.admin.DevicePolicyController
import com.kiosknight.app.data.KioskConfig
import com.kiosknight.app.data.KioskMode
import com.kiosknight.app.data.KioskPreferences
import com.kiosknight.app.kiosk.KioskNotifications
import kotlinx.coroutines.delay

/**
 * Lock-task gate for URL kiosk and single-app kiosk modes.
 *
 * While kiosk is active this is registered as the Device Owner's persistent preferred
 * HOME activity, so pressing the system Home button opens this screen instead of the launcher.
 * From here the user can return to the locked app / kiosk or request the PIN-protected exit.
 * Long-pressing anywhere on this screen also opens the PIN dialog.
 */
class KioskHomeActivity : ComponentActivity() {
    companion object {
        /** If nobody enters the exit PIN, return to the locked app after this many seconds. */
        private const val AUTO_RETURN_SECONDS = 15
    }

    private lateinit var policy: DevicePolicyController
    private lateinit var config: KioskConfig
    private var showPin by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        policy = DevicePolicyController(this)
        config = KioskPreferences(this).load()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersive()

        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val lockTaskActive = am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_LOCKED
        if (!policy.isDeviceOwner() || !config.isValid() || !policy.isKioskActive()) {
            // Stale preferred-home entry or kiosk already ended.
            policy.exitKiosk(this)
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            )
            finish()
            return
        }
        if (!lockTaskActive) {
            // Some ROMs (e.g. LineageOS gesture Home) open the preferred HOME activity outside
            // lock task. Re-enter lock task on the gate so the device never sits unlocked.
            try {
                startLockTask()
            } catch (_: Exception) {
            }
        }

        val isUrlKiosk = config.mode == KioskMode.URL
        val targetDescription = if (isUrlKiosk) {
            config.normalizedUrls.firstOrNull()?.let { url ->
                try {
                    java.net.URI(url).host?.takeIf { it.isNotBlank() }
                } catch (_: Exception) {
                    null
                }
            } ?: "the kiosk web page"
        } else {
            config.targetLabel.ifBlank { config.targetPackage }
        }
        val backLabel = if (isUrlKiosk) "Back to kiosk" else "Back to app"
        val returnLabel = if (isUrlKiosk) "Returning to kiosk" else "Returning to the locked app"

        KioskNotifications.show(this)
        setContent {
            KioskKnightTheme {
                var secondsLeft by remember { mutableIntStateOf(AUTO_RETURN_SECONDS) }
                // Countdown pauses while the PIN dialog is open; cancelling the dialog restarts it.
                LaunchedEffect(showPin) {
                    if (showPin) return@LaunchedEffect
                    secondsLeft = AUTO_RETURN_SECONDS
                    while (secondsLeft > 0) {
                        delay(1000)
                        secondsLeft -= 1
                    }
                    resumeLockedSurface()
                }
                BackHandler { resumeLockedSurface() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(KioskBackground)
                        .pointerInput(Unit) {
                            detectTapGestures(onLongPress = { showPin = true })
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 28.dp, vertical = 32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.size(96.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "KioskKnight",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = KioskInk
                        )
                        Text(
                            "Kiosk mode is active",
                            color = KioskCyan,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        if (BuildConfig.TEST_LABEL.isNotBlank()) {
                            Text(
                                "TEST BUILD · ${BuildConfig.TEST_LABEL}",
                                color = KioskCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Text(
                            "This device is locked to $targetDescription.",
                            color = KioskDim,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        Spacer(Modifier.height(28.dp))
                        Button(
                            onClick = { showPin = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text("Exit kiosk mode", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { resumeLockedSurface() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text(backLabel)
                        }
                        Text(
                            "Long-press anywhere on this screen to enter the exit PIN.",
                            color = KioskDim,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 18.dp)
                        )
                        if (!showPin) {
                            Text(
                                "$returnLabel in ${secondsLeft}s",
                                color = KioskDim,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }

                    if (showPin) {
                        ExitPinDialog(
                            pinHash = config.pinHash,
                            pinSalt = config.pinSalt,
                            onDismiss = { showPin = false },
                            onVerified = { exitKioskAndGoHome() }
                        )
                    }
                }
            }
        }
    }

    private fun applyImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun resumeLockedSurface() {
        if (config.mode == KioskMode.URL) {
            resumeUrlKiosk()
        } else {
            resumeLockedApp()
        }
    }

    private fun resumeUrlKiosk() {
        val intent = Intent(this, KioskActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                startActivity(intent, policy.lockTaskLaunchOptions())
            } else {
                startActivity(intent)
            }
            KioskNotifications.show(this)
            finish()
        } catch (_: Exception) {
            exitKioskAndGoHome()
        }
    }

    private fun resumeLockedApp() {
        val launch = packageManager.getLaunchIntentForPackage(config.targetPackage)
        if (launch == null) {
            Toast.makeText(this, "The locked app is no longer installed.", Toast.LENGTH_LONG).show()
            exitKioskAndGoHome()
            return
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                startActivity(launch, policy.lockTaskLaunchOptions())
            } else {
                startActivity(launch)
            }
            KioskNotifications.show(this)
            finish()
        } catch (_: Exception) {
            exitKioskAndGoHome()
        }
    }

    private fun exitKioskAndGoHome() {
        restoreSystemBars()
        policy.exitKiosk(this)
        KioskNotifications.cancel(this)
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                )
            }
        )
        finishAndRemoveTask()
    }

    private fun restoreSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
        controller.show(WindowInsetsCompat.Type.systemBars())
    }
}
