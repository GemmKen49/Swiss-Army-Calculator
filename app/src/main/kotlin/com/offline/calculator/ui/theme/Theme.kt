package com.offline.calculator.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.offline.calculator.data.Accent
import com.offline.calculator.data.Settings
import com.offline.calculator.data.ThemeMode

@Composable
fun CalculatorTheme(settings: Settings, dark: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var colors = if (settings.accent == Accent.WALLPAPER) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        preset(Style.accentColor(settings.accent), dark)
    }
    if (settings.themeMode == ThemeMode.BLACK) {
        colors = colors.copy(background = Color.Black, surface = Color.Black)
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** Builds a full scheme from one accent colour. */
private fun preset(accent: Color, dark: Boolean): ColorScheme {
    val base = if (dark) Color(0xFF121316) else Color(0xFFFCFCFF)
    val ink = if (dark) Color(0xFFE6E6EA) else Color(0xFF1A1B1F)
    fun tint(amount: Float) = lerp(base, accent, amount)
    val primary = if (dark) lerp(accent, Color.White, 0.55f) else accent
    val onPrimary = if (dark) lerp(accent, Color.Black, 0.6f) else Color.White
    val container = tint(if (dark) 0.45f else 0.22f)
    val scheme = if (dark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = container, onPrimaryContainer = ink,
        secondary = primary, onSecondary = onPrimary,
        secondaryContainer = tint(if (dark) 0.3f else 0.15f), onSecondaryContainer = ink,
        tertiary = primary, onTertiary = onPrimary,
        tertiaryContainer = tint(if (dark) 0.6f else 0.32f), onTertiaryContainer = ink,
        background = base, onBackground = ink, surface = base, onSurface = ink,
        surfaceVariant = tint(0.1f), onSurfaceVariant = lerp(ink, base, 0.25f),
        surfaceContainerLowest = base, surfaceContainerLow = tint(0.04f),
        surfaceContainer = tint(0.08f), surfaceContainerHigh = tint(0.12f),
        surfaceContainerHighest = tint(0.16f),
    )
}
