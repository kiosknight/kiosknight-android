package com.kiosknight.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val KioskPurple = Color(0xFF6F4FF5)
val KioskCyan = Color(0xFF22D3EE)
val KioskBackground = Color(0xFF0B0F1A)
val KioskSurface = Color(0xFF151B2B)
val KioskSurfaceVariant = Color(0xFF1C2436)
val KioskInk = Color(0xFFE8ECF5)
val KioskDim = Color(0xFF9AA4B8)
val KioskDanger = Color(0xFFFF6B6B)
val KioskOk = Color(0xFF3CC8A0)

private val KioskColorScheme = darkColorScheme(
    primary = KioskPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF33238A),
    onPrimaryContainer = Color(0xFFE7E0FF),
    secondary = KioskCyan,
    onSecondary = KioskBackground,
    secondaryContainer = Color(0xFF12343D),
    onSecondaryContainer = KioskCyan,
    background = KioskBackground,
    onBackground = KioskInk,
    surface = KioskSurface,
    onSurface = KioskInk,
    surfaceVariant = KioskSurfaceVariant,
    onSurfaceVariant = KioskDim,
    outline = Color(0xFF33405A),
    error = KioskDanger,
    onError = Color(0xFF210404)
)

@Composable
fun KioskKnightTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = KioskColorScheme, content = content)
}
