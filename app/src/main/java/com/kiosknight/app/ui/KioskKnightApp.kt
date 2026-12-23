package com.kiosknight.app.ui

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.kiosknight.app.R
import com.kiosknight.app.admin.DevicePolicyController
import com.kiosknight.app.data.KioskConfig
import com.kiosknight.app.data.KioskMode
import com.kiosknight.app.data.KioskPreferences
import com.kiosknight.app.license.LicenseManager
import com.kiosknight.app.license.LicenseResult
import com.kiosknight.app.security.PinHasher
import com.kiosknight.app.util.AppListProvider
import com.kiosknight.app.util.LaunchableApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private enum class AppScreen { HOME, CONFIG, ONBOARDING }

private const val DEVICE_OWNER_COMMAND =
    "adb shell dpm set-device-owner com.kiosknight.app/.admin.KioskDeviceAdminReceiver"

@Composable
fun KioskKnightApp(
    prefs: KioskPreferences,
    policy: DevicePolicyController,
    resumeTick: Int
) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val config = remember(revision, resumeTick) { prefs.load() }
    // First launch: no exit PIN yet and onboarding has not been completed.
    var screen by remember {
        mutableStateOf(
            if (!prefs.isOnboardingComplete() && !config.hasPin) {
                AppScreen.ONBOARDING
            } else {
                AppScreen.HOME
            }
        )
    }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingStart by remember { mutableStateOf(false) }

    val isDeviceOwner = remember(revision, resumeTick) { policy.isDeviceOwner() }
    val androidId = remember { deviceId(context) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!pendingStart) return@rememberLauncherForActivityResult
        pendingStart = false
        val current = prefs.load()
        if (granted || current.mode == KioskMode.URL) {
            launchKiosk(context)
        } else {
            message = "Allow notifications so you can open the PIN exit screen in single-app mode."
        }
    }

    fun startKiosk() {
        val current = prefs.load()
        if (!isDeviceOwner) {
            message = "Set up Device Owner on this device first."
            return
        }
        val errors = current.validationErrors()
        if (errors.isNotEmpty()) {
            message = errors.first()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P && current.mode == KioskMode.APP) {
            message = "Single-app kiosk needs Android 9 (API 28) or newer on this device. Use URL mode instead."
            return
        }
        message = null
        prefs.save(current)
        val needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsNotificationPermission) {
            pendingStart = true
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchKiosk(context)
        }
    }

    when (screen) {
        AppScreen.HOME -> HomeScreen(
            config = config,
            isDeviceOwner = isDeviceOwner,
            androidId = androidId,
            message = message,
            onEdit = {
                message = null
                screen = AppScreen.CONFIG
            },
            onStart = { startKiosk() },
            onRecheck = { revision++ },
            onLicenseActivate = { key ->
                val current = prefs.load()
                prefs.save(current.copy(licenseKey = key))
                message = null
                revision++
            },
            onLicenseRemove = {
                val current = prefs.load()
                prefs.save(current.copy(licenseKey = ""))
                revision++
            }
        )

        AppScreen.CONFIG -> ConfigScreen(
            initial = config,
            isDeviceOwner = isDeviceOwner,
            onBack = { screen = AppScreen.HOME },
            onSave = { saved ->
                prefs.save(saved)
                revision++
                message = null
                screen = AppScreen.HOME
            }
        )

        AppScreen.ONBOARDING -> OnboardingScreen(
            initial = config,
            isDeviceOwner = isDeviceOwner,
            onComplete = { saved ->
                prefs.save(saved)
                prefs.setOnboardingComplete(true)
                revision++
                message = null
                screen = AppScreen.HOME
            }
        )
    }
}

@Composable
private fun HomeScreen(
    config: KioskConfig,
    isDeviceOwner: Boolean,
    androidId: String,
    message: String?,
    onEdit: () -> Unit,
    onStart: () -> Unit,
    onRecheck: () -> Unit,
    onLicenseActivate: (String) -> Unit,
    onLicenseRemove: () -> Unit
) {
    val context = LocalContext.current
    val errors = remember(config) { config.validationErrors() }
    val normalizedUrls = remember(config) { config.normalizedUrls }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(60.dp)
            )
            Column {
                Text(
                    "KioskKnight",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = KioskInk
                )
                Text(
                    "Kiosk mode for Android devices",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KioskDim
                )
            }
        }

        InfoCard(title = "Device Owner") {
            if (isDeviceOwner) {
                Text(
                    "Device Owner active",
                    color = KioskOk,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "This device can run locked kiosk mode without root.",
                    color = KioskDim,
                    fontSize = 14.sp
                )
            } else {
                Text(
                    "Not set up yet",
                    color = KioskDanger,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "KioskKnight needs Device Owner access once per device. Start with a new or factory-reset device (no accounts), enable USB debugging, and run this on a computer:",
                    color = KioskDim,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                Surface(
                    color = KioskBackground,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        DEVICE_OWNER_COMMAND,
                        modifier = Modifier.padding(12.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = KioskCyan
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Device Owner command", DEVICE_OWNER_COMMAND))
                        Toast.makeText(context, "Command copied", Toast.LENGTH_SHORT).show()
                    }) { Text("Copy command") }
                    Button(onClick = onRecheck) { Text("Recheck") }
                }
            }
        }

        InfoCard(title = "Kiosk setup") {
            SummaryRow(
                label = "Mode",
                value = when (config.mode) {
                    KioskMode.APP -> "Single app"
                    KioskMode.URL -> if (normalizedUrls.size > 1) "URL rotation" else "Single URL"
                }
            )
            SummaryRow(
                label = "Target",
                value = when (config.mode) {
                    KioskMode.APP -> config.targetLabel.ifBlank { config.targetPackage }.ifBlank { "Not selected" }
                    KioskMode.URL -> when {
                        normalizedUrls.isEmpty() -> "Not configured"
                        normalizedUrls.size == 1 -> normalizedUrls.first()
                        else -> "${normalizedUrls.first()}  (+${normalizedUrls.size - 1} more)"
                    }
                }
            )
            if (config.mode == KioskMode.URL && normalizedUrls.size > 1) {
                SummaryRow(label = "Rotation", value = "Every ${config.rotationIntervalSeconds} seconds")
            }
            SummaryRow(label = "Exit PIN", value = if (config.hasPin) "Set" else "Not set")

            if (errors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    errors.forEach { error ->
                        Text("• $error", color = KioskDanger, fontSize = 13.sp)
                    }
                }
            }
            message?.let {
                Text(it, color = KioskDanger, fontSize = 13.sp)
            }
            if (!isDeviceOwner) {
                Text(
                    "Set up Device Owner above before starting kiosk mode.",
                    color = KioskDim,
                    fontSize = 13.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (config.isValid()) "Edit setup" else "Configure")
                }
                Button(
                    onClick = onStart,
                    enabled = isDeviceOwner && errors.isEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Start kiosk")
                }
            }
        }

        LicenseCard(
            licenseKey = config.licenseKey,
            androidId = androidId,
            onActivate = onLicenseActivate,
            onRemove = onLicenseRemove
        )

        Text(
            "To leave kiosk mode: in single-app kiosk press Home, then tap Exit kiosk mode " +
                "(or long-press anywhere) and enter your PIN; the gate auto-returns in 15 seconds. " +
                "In URL kiosk long-press the top-left corner and enter your PIN. " +
                "The ongoing notification also opens the PIN screen.",
            color = KioskDim,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LicenseCard(
    licenseKey: String,
    androidId: String,
    onActivate: (String) -> Unit,
    onRemove: () -> Unit
) {
    var keyText by remember(licenseKey) { mutableStateOf(licenseKey) }
    val result = remember(licenseKey, androidId) {
        if (licenseKey.isBlank()) null else LicenseManager.verify(licenseKey, androidId)
    }

    InfoCard(title = "License") {
        when {
            licenseKey.isBlank() -> {
                Text(
                    "Free plan — one device.",
                    color = KioskOk,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "A license key unlocks KioskKnight on additional devices.",
                    color = KioskDim,
                    fontSize = 14.sp
                )
            }

            result is LicenseResult.Valid -> {
                Text(
                    "License active",
                    color = KioskOk,
                    fontWeight = FontWeight.SemiBold
                )
                val expiry = result.info.expiresAt?.takeIf { it > 0L }?.let {
                    " · expires ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it * 1000L))}"
                } ?: ""
                Text(
                    "Key ${result.info.licenseId} · up to ${result.info.maxDevices} device${if (result.info.maxDevices == 1) "" else "s"}$expiry",
                    color = KioskDim,
                    fontSize = 14.sp
                )
            }

            result is LicenseResult.Invalid -> {
                Text(
                    "License not valid",
                    color = KioskDanger,
                    fontWeight = FontWeight.SemiBold
                )
                Text(result.reason, color = KioskDim, fontSize = 14.sp)
            }
        }

        OutlinedTextField(
            value = keyText,
            onValueChange = { keyText = it },
            label = { Text("License key") },
            placeholder = { Text("KN1.…") },
            singleLine = true,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onActivate(keyText.trim()) },
                enabled = keyText.isNotBlank() && keyText.trim() != licenseKey
            ) { Text("Activate") }
            if (licenseKey.isNotBlank()) {
                OutlinedButton(onClick = {
                    keyText = ""
                    onRemove()
                }) { Text("Remove") }
            }
        }
        Text(
            "Device ID: $androidId",
            color = KioskDim,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ConfigScreen(
    initial: KioskConfig,
    isDeviceOwner: Boolean,
    onBack: () -> Unit,
    onSave: (KioskConfig) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(initial.mode) }
    var targetPackage by remember { mutableStateOf(initial.targetPackage) }
    var targetLabel by remember { mutableStateOf(initial.targetLabel) }
    var urlsText by remember { mutableStateOf(initial.urls.joinToString("\n")) }
    var intervalText by remember { mutableStateOf(initial.rotationIntervalSeconds.toString()) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var apps by remember { mutableStateOf<List<LaunchableApp>?>(null) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { AppListProvider.load(context) }
    }
    BackHandler(onBack = onBack)

    fun save() {
        val newErrors = mutableListOf<String>()
        val normalizedUrls = urlsText.lines()
            .map { KioskConfig.normalizeUrl(it) }
            .filter { it.isNotEmpty() }
        val interval = intervalText.toIntOrNull() ?: -1

        var pinHash = initial.pinHash
        var pinSalt = initial.pinSalt
        if (pin.isNotEmpty() || confirmPin.isNotEmpty()) {
            if (!PinHasher.isAcceptablePin(pin)) newErrors.add("PIN must be 4–8 digits.")
            if (pin != confirmPin) newErrors.add("PIN and confirmation do not match.")
            if (newErrors.isEmpty()) {
                pinSalt = PinHasher.newSalt()
                pinHash = PinHasher.hash(pin, pinSalt)
            }
        } else if (!initial.hasPin) {
            newErrors.add("Set a 4–8 digit exit PIN.")
        }

        val candidate = initial.copy(
            mode = mode,
            targetPackage = targetPackage,
            targetLabel = targetLabel,
            urls = normalizedUrls,
            rotationIntervalSeconds = interval,
            pinHash = pinHash,
            pinSalt = pinSalt
        )
        newErrors.addAll(candidate.validationErrors())
        val distinct = newErrors.distinct()
        if (distinct.isNotEmpty()) {
            errors = distinct
            return
        }
        onSave(candidate)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(onClick = onBack) { Text("← Back") }
            Text(
                "Kiosk setup",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = KioskInk
            )
        }

        InfoCard(title = "Mode") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = mode == KioskMode.APP,
                    onClick = { mode = KioskMode.APP },
                    label = { Text("Single app") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = mode == KioskMode.URL,
                    onClick = { mode = KioskMode.URL },
                    label = { Text("URL / rotation") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (mode == KioskMode.APP) {
            InfoCard(title = "App to lock") {
                val list = apps
                if (list == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Loading installed apps…", color = KioskDim, fontSize = 14.sp)
                    }
                } else if (list.isEmpty()) {
                    Text("No launchable apps found on this device.", color = KioskDim, fontSize = 14.sp)
                } else {
                    Surface(
                        color = KioskBackground,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                        ) {
                            items(list, key = { it.packageName }) { app ->
                                val selected = targetPackage == app.packageName
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            targetPackage = app.packageName
                                            targetLabel = app.label
                                            errors = emptyList()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = {
                                            targetPackage = app.packageName
                                            targetLabel = app.label
                                            errors = emptyList()
                                        }
                                    )
                                    Column(modifier = Modifier.padding(start = 4.dp)) {
                                        Text(app.label, color = KioskInk, fontSize = 15.sp)
                                        Text(app.packageName, color = KioskDim, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        if (targetPackage.isBlank()) "Choose the app that should stay on screen."
                        else "Selected: ${targetLabel.ifBlank { targetPackage }}",
                        color = KioskDim,
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (mode == KioskMode.URL) {
            InfoCard(title = "URL kiosk") {
                OutlinedTextField(
                    value = urlsText,
                    onValueChange = { urlsText = it },
                    label = { Text("URLs (one per line)") },
                    placeholder = { Text("https://example.com") },
                    minLines = 3,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "One URL locks the device to that page. Add more than one URL to rotate through them.",
                    color = KioskDim,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                OutlinedTextField(
                    value = intervalText,
                    onValueChange = { value ->
                        if (value.length <= 4 && value.all { it.isDigit() }) intervalText = value
                    },
                    label = { Text("Rotation interval (seconds)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Used only when more than one URL is configured. " +
                        "Allowed: ${KioskConfig.MIN_ROTATION_SECONDS}–${KioskConfig.MAX_ROTATION_SECONDS} seconds.",
                    color = KioskDim,
                    fontSize = 13.sp
                )
            }
        }

        InfoCard(title = "Exit PIN") {
            Text(
                if (initial.hasPin) {
                    "A PIN is already set. Leave both fields blank to keep it, or enter a new 4–8 digit PIN."
                } else {
                    "Create a 4–8 digit PIN. You need it to leave kiosk mode."
                },
                color = KioskDim,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
            OutlinedTextField(
                value = pin,
                onValueChange = { value ->
                    if (value.length <= 8 && value.all { it.isDigit() }) {
                        pin = value
                        errors = emptyList()
                    }
                },
                label = { Text(if (initial.hasPin) "New PIN (optional)" else "PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { value ->
                    if (value.length <= 8 && value.all { it.isDigit() }) {
                        confirmPin = value
                        errors = emptyList()
                    }
                },
                label = { Text("Confirm PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (errors.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF3A1A1E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    errors.forEach { error ->
                        Text("• $error", color = KioskDanger, fontSize = 13.sp)
                    }
                }
            }
        }

        if (!isDeviceOwner) {
            Text(
                "You can save the setup now, but Device Owner must be set before kiosk mode can start.",
                color = KioskDim,
                fontSize = 13.sp
            )
        }

        Button(
            onClick = { save() },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Save setup", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun InfoCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = KioskInk
            )
            content()
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(label, color = KioskDim, fontSize = 14.sp, modifier = Modifier.weight(0.35f))
        Text(
            value,
            color = KioskInk,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.65f)
        )
    }
}

private fun launchKiosk(context: Context) {
    context.startActivity(Intent(context, KioskActivity::class.java))
    (context as? Activity)?.finish()
}

private fun deviceId(context: Context): String {
    return try {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
    } catch (_: Exception) {
        ""
    }
}
