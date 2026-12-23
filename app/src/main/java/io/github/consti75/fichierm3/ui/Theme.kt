package io.github.consti75.fichierm3.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.consti75.fichierm3.Settings
import io.github.consti75.fichierm3.ThemeMode

// Eigene Farbpalette (Indigo/Blau), wenn keine dynamischen Farben verfügbar sind.
private val Light = lightColorScheme(
    primary = Color(0xFF3F5AA9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE1FF),
    onPrimaryContainer = Color(0xFF00174B),
    secondary = Color(0xFF595E72),
    secondaryContainer = Color(0xFFDDE1F9),
    onSecondaryContainer = Color(0xFF161B2C),
    tertiary = Color(0xFF00696E),
    tertiaryContainer = Color(0xFF9CF1F6),
    onTertiaryContainer = Color(0xFF002022),
    background = Color(0xFFFAF8FF),
    surface = Color(0xFFFAF8FF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F3FA),
    surfaceContainer = Color(0xFFEEEDF4),
    surfaceContainerHigh = Color(0xFFE8E7EF),
    surfaceContainerHighest = Color(0xFFE3E1E9),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF0F2A79),
    primaryContainer = Color(0xFF284290),
    onPrimaryContainer = Color(0xFFDBE1FF),
    secondary = Color(0xFFC1C5DD),
    secondaryContainer = Color(0xFF414659),
    onSecondaryContainer = Color(0xFFDDE1F9),
    tertiary = Color(0xFF80D4D9),
    tertiaryContainer = Color(0xFF004F53),
    onTertiaryContainer = Color(0xFF9CF1F6),
    background = Color(0xFF121318),
    surface = Color(0xFF121318),
    surfaceContainerLowest = Color(0xFF0D0E13),
    surfaceContainerLow = Color(0xFF1A1B21),
    surfaceContainer = Color(0xFF1E1F25),
    surfaceContainerHigh = Color(0xFF292A2F),
    surfaceContainerHighest = Color(0xFF34343A),
)

/** Wählbare Akzentfarben: -1 = Standard, sonst Farbton 0…359. */
val ACCENTS = listOf(-1, 0, 25, 45, 95, 145, 180, 205, 265, 295, 330)

fun accentColor(hue: Int, dark: Boolean): Color = when {
    hue < 0 -> if (dark) Dark.primary else Light.primary
    dark -> Color.hsl(hue.toFloat(), 0.75f, 0.80f)
    else -> Color.hsl(hue.toFloat(), 0.55f, 0.36f)
}

/** Ganze Palette aus einem Farbton. Helligkeiten wie bei Material, damit Texte lesbar bleiben. */
private fun accentScheme(hue: Int, dark: Boolean): ColorScheme {
    fun c(s: Float, l: Float, shift: Float = 0f) = Color.hsl((hue + shift) % 360f, s, l)
    return if (dark) Dark.copy(
        primary = accentColor(hue, true), onPrimary = c(0.6f, 0.16f),
        primaryContainer = c(0.45f, 0.28f), onPrimaryContainer = c(0.8f, 0.92f),
        secondary = c(0.2f, 0.80f), secondaryContainer = c(0.18f, 0.29f), onSecondaryContainer = c(0.4f, 0.92f),
        tertiary = c(0.45f, 0.75f, 40f), tertiaryContainer = c(0.4f, 0.25f, 40f), onTertiaryContainer = c(0.7f, 0.91f, 40f),
        background = c(0.12f, 0.08f), surface = c(0.12f, 0.08f),
        surfaceVariant = c(0.10f, 0.29f), onSurfaceVariant = c(0.12f, 0.80f),
        surfaceContainerLowest = c(0.12f, 0.055f), surfaceContainerLow = c(0.10f, 0.11f), surfaceContainer = c(0.10f, 0.13f),
        surfaceContainerHigh = c(0.09f, 0.17f), surfaceContainerHighest = c(0.08f, 0.21f),
    ) else Light.copy(
        primary = accentColor(hue, false), onPrimary = Color.White,
        primaryContainer = c(0.80f, 0.90f), onPrimaryContainer = c(0.75f, 0.13f),
        secondary = c(0.15f, 0.38f), secondaryContainer = c(0.45f, 0.90f), onSecondaryContainer = c(0.4f, 0.13f),
        tertiary = c(0.5f, 0.30f, 40f), tertiaryContainer = c(0.65f, 0.87f, 40f), onTertiaryContainer = c(0.7f, 0.11f, 40f),
        background = c(0.6f, 0.985f), surface = c(0.6f, 0.985f),
        surfaceVariant = c(0.25f, 0.90f), onSurfaceVariant = c(0.10f, 0.29f),
        surfaceContainerLow = c(0.35f, 0.965f), surfaceContainer = c(0.30f, 0.945f),
        surfaceContainerHigh = c(0.25f, 0.925f), surfaceContainerHighest = c(0.22f, 0.90f),
    )
}

/** Echtes Schwarz: spart Strom auf OLED-Bildschirmen. */
private fun ColorScheme.black() = copy(
    background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0B0B0D), surfaceContainer = Color(0xFF101013),
    surfaceContainerHigh = Color(0xFF17171B), surfaceContainerHighest = Color(0xFF1F1F24),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun FichierTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (settings.accent >= 0) accentScheme(settings.accent, dark) else if (dark) Dark else Light
    }.let { if (dark && settings.pureBlack) it.black() else it }
    MaterialTheme(colorScheme = colors, shapes = AppShapes, content = content)
}
