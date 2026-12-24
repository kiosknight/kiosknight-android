package com.kiosknight.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiosknight.app.R
import com.kiosknight.app.data.KioskConfig
import com.kiosknight.app.security.PinHasher
import com.kiosknight.app.util.DEVICE_OWNER_GUIDE_URL
import com.kiosknight.app.util.openExternalUrl

/**
 * First-launch flow:
 * 1. what KioskKnight does (and Device Owner status),
 * 2. set the exit PIN before kiosk mode can ever be started,
 * 3. show exactly how to leave kiosk mode.
 */
@Composable
fun OnboardingScreen(
    initial: KioskConfig,
    isDeviceOwner: Boolean,
    onComplete: (KioskConfig) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinSalt by remember { mutableStateOf("") }
    var pinHash by remember { mutableStateOf("") }
    var acceptedDeviceOwnerNotice by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    BackHandler(enabled = step > 0) {
        error = null
        step--
    }

    fun nextFromPin() {
        if (!PinHasher.isAcceptablePin(pin)) {
            error = "PIN must be 4–8 digits."
            return
        }
        if (pin != confirmPin) {
            error = "PIN and confirmation do not match."
            return
        }
        val salt = PinHasher.newSalt()
        pinSalt = salt
        pinHash = PinHasher.hash(pin, salt)
        error = null
        step = 2
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(48.dp)
            )
            Column {
                Text(
                    "KioskKnight",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = KioskInk
                )
                Text(
                    "Set up in 3 quick steps",
                    color = KioskDim,
                    fontSize = 13.sp
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(3) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(
                            color = if (index <= step) KioskPurple else KioskSurfaceVariant,
                            shape = RoundedCornerShape(2.dp)
                        )
                )
            }
        }

        when (step) {
            0 -> WelcomeStep(
                isDeviceOwner = isDeviceOwner,
                accepted = acceptedDeviceOwnerNotice,
                onAcceptChange = { acceptedDeviceOwnerNotice = it },
                onOpenGuide = { openExternalUrl(context, DEVICE_OWNER_GUIDE_URL) }
            )
            1 -> PinStep(
                pin = pin,
                confirmPin = confirmPin,
                onPinChange = { value ->
                    if (value.length <= 8 && value.all { it.isDigit() }) {
                        pin = value
                        error = null
                    }
                },
                onConfirmChange = { value ->
                    if (value.length <= 8 && value.all { it.isDigit() }) {
                        confirmPin = value
                        error = null
                    }
                }
            )
            else -> ExitHelpStep()
        }

        error?.let {
            Text(it, color = KioskDanger, fontSize = 14.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = {
                        error = null
                        step--
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text("Back")
                }
            }
            Button(
                onClick = {
                    when (step) {
                        0 -> {
                            error = null
                            step = 1
                        }
                        1 -> nextFromPin()
                        else -> onComplete(initial.copy(pinHash = pinHash, pinSalt = pinSalt))
                    }
                },
                enabled = step != 0 || acceptedDeviceOwnerNotice,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
            ) {
                Text(
                    when (step) {
                        0 -> "Continue"
                        1 -> "Set PIN"
                        else -> "Finish setup"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun WelcomeStep(
    isDeviceOwner: Boolean,
    accepted: Boolean,
    onAcceptChange: (Boolean) -> Unit,
    onOpenGuide: () -> Unit
) {
    Text(
        "Welcome to KioskKnight",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = KioskInk
    )
    Text(
        "Turn this Android device into a single-purpose kiosk — locked to one app or one web page, with a PIN to get out.",
        color = KioskDim,
        fontSize = 15.sp,
        lineHeight = 22.sp
    )
    OnboardingCard {
        val bulletStyle = MaterialTheme.typography.bodyLarge.copy(
            color = KioskInk,
            fontSize = 15.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Medium
        )
        Text("• Lock to a single app or a single URL", style = bulletStyle)
        Text("• Rotate multiple URLs on a schedule", style = bulletStyle)
        Text("• Protect exit with a PIN", style = bulletStyle)
        Text("• Works with Android Device Owner, no root", style = bulletStyle)
        Text("• Removing Device Owner later normally requires a factory reset, which erases all data", style = bulletStyle)
    }
    if (isDeviceOwner) {
        Text(
            "Device Owner is already active on this device.",
            color = KioskOk,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    } else {
        OnboardingCard {
            Text(
                "Device Owner is not set up yet",
                color = KioskDanger,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Text(
                "After onboarding you'll see the one-time ADB command on the home screen. Use a new or factory-reset device with no accounts.",
                color = KioskDim,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
        TextButton(onClick = onOpenGuide) {
            Text("See the Device Owner setup guide →")
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onAcceptChange(!accepted) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = accepted,
            onCheckedChange = onAcceptChange
        )
        Text(
            "I understand that setting Device Owner gives KioskKnight control of this tablet until it is factory reset.",
            color = KioskInk,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

@Composable
private fun PinStep(
    pin: String,
    confirmPin: String,
    onPinChange: (String) -> Unit,
    onConfirmChange: (String) -> Unit
) {
    Text(
        "Create your exit PIN",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = KioskInk
    )
    Text(
        "You need this PIN to leave kiosk mode. Choose 4–8 digits and remember it — KioskKnight stores only a hash and cannot recover it.",
        color = KioskDim,
        fontSize = 15.sp,
        lineHeight = 22.sp
    )
    OnboardingCard {
        OutlinedTextField(
            value = pin,
            onValueChange = onPinChange,
            label = { Text("Exit PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = confirmPin,
            onValueChange = onConfirmChange,
            label = { Text("Confirm PIN") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth()
        )
    }
    Text(
        "Don't write it on the device. If you forget the PIN, you'll need to factory-reset the device.",
        color = KioskDim,
        fontSize = 13.sp,
        lineHeight = 19.sp
    )
}

@Composable
private fun ExitHelpStep() {
    Text(
        "How to leave kiosk mode",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = KioskInk
    )
    Text(
        "Your PIN is set. KioskKnight cannot be left without it.",
        color = KioskOk,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold
    )
    OnboardingCard {
        Text(
            "In single-app kiosk",
            color = KioskInk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        Text(
            "Press Home to open the KioskKnight screen (it auto-returns after 15 s), then tap Exit kiosk mode or long-press anywhere and enter your PIN.",
            color = KioskDim,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "In URL kiosk",
            color = KioskInk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        Text(
            "Long-press the top-left corner of the kiosk screen, then enter your PIN.",
            color = KioskDim,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "In any kiosk",
            color = KioskInk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
        Text(
            "You can also pull down the notification shade, tap “KioskKnight is running”, and enter your PIN.",
            color = KioskDim,
            fontSize = 15.sp,
            lineHeight = 22.sp
        )
    }
    Text(
        "You can change the PIN later in Edit setup.",
        color = KioskDim,
        fontSize = 13.sp
    )
}

@Composable
private fun OnboardingCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}
