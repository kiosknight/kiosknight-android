package com.kiosknight.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kiosknight.app.MainActivity
import com.kiosknight.app.admin.DevicePolicyController
import com.kiosknight.app.data.KioskConfig
import com.kiosknight.app.data.KioskMode
import com.kiosknight.app.data.KioskPreferences
import com.kiosknight.app.kiosk.KioskNotifications
import java.util.Locale

/**
 * The kiosk surface.
 *
 * URL mode: shows a WebView (single URL or rotating playlist) inside lock task mode.
 * APP mode: launches the chosen app into lock task mode and shows an ongoing notification
 * for the PIN-protected exit.
 *
 * Exit prompts are opened by tapping the ongoing notification, or (URL mode) by long-pressing
 * the top-left 72dp corner of the kiosk screen.
 */
class KioskActivity : ComponentActivity() {

    companion object {
        const val ACTION_EXIT_PROMPT = "com.kiosknight.app.action.EXIT_PROMPT"
        private const val TAG = "KioskActivity"
    }

    private lateinit var policy: DevicePolicyController
    private lateinit var config: KioskConfig
    private val exitDialogVisible = mutableStateOf(false)
    private val handler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var rotationUrls: List<String> = emptyList()
    private var rotationIndex = 0
    private var rotationIntervalMs = KioskConfig.DEFAULT_ROTATION_SECONDS * 1000L
    private val rotationRunnable = object : Runnable {
        override fun run() {
            rotateNext()
            scheduleRotation()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        policy = DevicePolicyController(this)
        config = KioskPreferences(this).load()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyImmersive()

        if (intent?.action == ACTION_EXIT_PROMPT) {
            showExitOnly()
            return
        }
        if (!policy.isDeviceOwner() || !config.isValid()) {
            goHome()
            return
        }
        KioskNotifications.show(this)
        when (config.mode) {
            KioskMode.URL -> startUrlKiosk()
            KioskMode.APP -> launchAppKiosk()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_EXIT_PROMPT && webView != null) {
            exitDialogVisible.value = true
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        webView?.let { view ->
            view.stopLoading()
            view.loadUrl("about:blank")
            view.destroy()
        }
        webView = null
        super.onDestroy()
    }

    private fun applyImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    /** Opened from the notification (possibly after the process was recreated). */
    private fun showExitOnly() {
        setContent {
            KioskKnightTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(KioskBackground)
                ) {
                    ExitPinDialog(
                        pinHash = config.pinHash,
                        pinSalt = config.pinSalt,
                        onDismiss = {
                            if (config.mode == KioskMode.URL && config.isValid() && policy.isDeviceOwner()) {
                                startUrlKiosk()
                            } else {
                                finish()
                            }
                        },
                        onVerified = { exitKioskAndGoHome() }
                    )
                }
            }
        }
    }

    private fun startUrlKiosk() {
        try {
            policy.configureUrlKiosk()
        } catch (e: Exception) {
            Log.e(TAG, "configureUrlKiosk failed", e)
            Toast.makeText(this, "Could not configure lock task mode.", Toast.LENGTH_LONG).show()
            policy.exitKiosk(this)
            KioskNotifications.cancel(this)
            goHome()
            return
        }

        rotationUrls = config.normalizedUrls
        rotationIntervalMs = config.rotationIntervalSeconds.coerceAtLeast(
            KioskConfig.MIN_ROTATION_SECONDS
        ) * 1000L
        rotationIndex = 0

        val view = createWebView()
        webView = view
        if (rotationUrls.isNotEmpty()) {
            view.loadUrl(rotationUrls[0])
            scheduleRotation()
        }

        setContent {
            KioskKnightTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(KioskBackground)
                ) {
                    AndroidView(
                        factory = { view },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Hidden exit gesture for URL mode: long-press the top-left corner.
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .size(72.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(onLongPress = {
                                    exitDialogVisible.value = true
                                })
                            }
                    )
                    if (exitDialogVisible.value) {
                        ExitPinDialog(
                            pinHash = config.pinHash,
                            pinSalt = config.pinSalt,
                            onDismiss = { exitDialogVisible.value = false },
                            onVerified = { exitKioskAndGoHome() }
                        )
                    }
                }
            }
        }

        // startLockTask() is only allowed once the activity is attached/resumed; post it to the view queue.
        window.decorView.post {
            if (isFinishing || isDestroyed) return@post
            try {
                startLockTask()
            } catch (e: Exception) {
                Log.e(TAG, "startLockTask failed", e)
                Toast.makeText(this, "Could not enter lock task mode.", Toast.LENGTH_LONG).show()
                policy.exitKiosk(this)
                KioskNotifications.cancel(this)
                goHome()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        return WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(AndroidColor.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase(Locale.US)
                    // Only http/https stay inside the kiosk WebView; block intents, files, custom schemes.
                    return !(scheme == "http" || scheme == "https")
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        view?.loadDataWithBaseURL(
                            null,
                            errorPage(request.url?.toString().orEmpty()),
                            "text/html",
                            "utf-8",
                            null
                        )
                    }
                }
            }
            setDownloadListener { _, _, _, _, _ -> }
        }
    }

    private fun errorPage(url: String): String {
        val safeUrl = url
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
            <!doctype html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <style>
                html,body{margin:0;height:100%;background:#0b0f1a;color:#e8ecf5;
                  font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif}
                main{height:100%;display:flex;flex-direction:column;justify-content:center;
                  align-items:center;text-align:center;padding:32px;box-sizing:border-box}
                h1{font-size:24px;margin:0 0 12px}
                p{color:#9aa4b8;line-height:1.55;max-width:620px;margin:0 0 8px}
                code{color:#22d3ee;word-break:break-all}
              </style>
            </head>
            <body>
              <main>
                <h1>Page unavailable</h1>
                <p>KioskKnight could not load this page. The device stays locked in kiosk mode.</p>
                <p><code>$safeUrl</code></p>
              </main>
            </body>
            </html>
        """.trimIndent()
    }

    private fun showCurrentUrl() {
        val url = rotationUrls.getOrNull(rotationIndex) ?: return
        webView?.loadUrl(url)
    }

    private fun scheduleRotation() {
        handler.removeCallbacks(rotationRunnable)
        if (rotationUrls.size > 1) {
            handler.postDelayed(rotationRunnable, rotationIntervalMs)
        }
    }

    private fun rotateNext() {
        if (rotationUrls.size <= 1) return
        rotationIndex = (rotationIndex + 1) % rotationUrls.size
        showCurrentUrl()
    }

    private fun launchAppKiosk() {
        val target = config.targetPackage
        if (target.isBlank() || target == packageName) {
            Toast.makeText(this, "Choose another app to lock.", Toast.LENGTH_LONG).show()
            goHome()
            return
        }
        val launch = packageManager.getLaunchIntentForPackage(target)
        if (launch == null) {
            Toast.makeText(this, "That app is no longer installed.", Toast.LENGTH_LONG).show()
            goHome()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Toast.makeText(
                this,
                "Single-app kiosk needs Android 9 (API 28) or newer.",
                Toast.LENGTH_LONG
            ).show()
            goHome()
            return
        }
        try {
            policy.configureAppKiosk(target)
            launch.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            )
            KioskNotifications.show(this)
            startActivity(launch, policy.lockTaskLaunchOptions())
            finish()
        } catch (e: Exception) {
            Log.e(TAG, "launchAppKiosk failed", e)
            policy.exitKiosk(this)
            KioskNotifications.cancel(this)
            Toast.makeText(this, "Could not launch the selected app.", Toast.LENGTH_LONG).show()
            goHome()
        }
    }

    private fun exitKioskAndGoHome() {
        handler.removeCallbacksAndMessages(null)
        policy.exitKiosk(this)
        KioskNotifications.cancel(this)
        goHome()
    }

    private fun goHome() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finishAndRemoveTask()
    }
}
