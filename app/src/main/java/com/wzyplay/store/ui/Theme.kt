package com.wzyplay.store.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.wzyplay.store.data.AccentPreset
import com.wzyplay.store.data.ThemeMode

data class WzyPalette(
    val bg: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val border: Color,
    val primary: Color,
    val onPrimary: Color,
    val text: Color,
    val muted: Color,
    val heroStart: Color,
)

private fun accentColor(preset: AccentPreset, light: Boolean): Triple<Color, Color, Color> = when (preset) {
    AccentPreset.EMERALD -> if (light) Triple(Color(0xFF00875A), Color.White, Color(0xFFDDF5E9))
    else Triple(Color(0xFF4BE3A4), Color(0xFF061812), Color(0xFF113528))
    AccentPreset.OCEAN -> if (light) Triple(Color(0xFF0065C2), Color.White, Color(0xFFDCEBFF))
    else Triple(Color(0xFF5FB0FF), Color(0xFF061626), Color(0xFF102A44))
    AccentPreset.AMBER -> if (light) Triple(Color(0xFFB36200), Color.White, Color(0xFFFFEBD6))
    else Triple(Color(0xFFFFC15E), Color(0xFF241502), Color(0xFF3B280D))
    AccentPreset.VIOLET -> if (light) Triple(Color(0xFF6B3FD9), Color.White, Color(0xFFECE4FF))
    else Triple(Color(0xFFB794FF), Color(0xFF180A33), Color(0xFF28194D))
}

val LocalWzyPalette = staticCompositionLocalOf {
    WzyPalette(
        bg = Color(0xFF0D1117),
        surface = Color(0xFF161B22),
        surfaceHigh = Color(0xFF1C232B),
        border = Color(0xFF2A3440),
        primary = Color(0xFF4BE3A4),
        onPrimary = Color(0xFF061812),
        text = Color(0xFFE6EDF3),
        muted = Color(0xFF9FB0BA),
        heroStart = Color(0xFF113528),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WzyPlayTheme(
    mode: ThemeMode = ThemeMode.DARK,
    accent: AccentPreset = AccentPreset.EMERALD,
    fontScale: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveMode = if (mode == ThemeMode.SYSTEM) {
        if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
    } else mode
    val isLight = effectiveMode == ThemeMode.LIGHT
    val (primary, onPrimary, hero) = accentColor(accent, isLight)

    val p = when (effectiveMode) {
        ThemeMode.LIGHT -> WzyPalette(
            bg = Color(0xFFF5F7F9),
            surface = Color(0xFFFFFFFF),
            surfaceHigh = Color(0xFFEAEEF2),
            border = Color(0xFFD0D7DE),
            primary = primary,
            onPrimary = onPrimary,
            text = Color(0xFF111820),
            muted = Color(0xFF57606A),
            heroStart = hero,
        )
        ThemeMode.TWILIGHT -> WzyPalette(
            bg = Color(0xFF161925),
            surface = Color(0xFF1F2436),
            surfaceHigh = Color(0xFF282F46),
            border = Color(0xFF36405E),
            primary = primary,
            onPrimary = onPrimary,
            text = Color(0xFFEDF1F7),
            muted = Color(0xFFA7B3C9),
            heroStart = hero,
        )
        ThemeMode.OLED -> WzyPalette(
            bg = Color(0xFF000000),
            surface = Color(0xFF0B0E12),
            surfaceHigh = Color(0xFF14191F),
            border = Color(0xFF1F2730),
            primary = primary,
            onPrimary = onPrimary,
            text = Color(0xFFE6EDF3),
            muted = Color(0xFF9FB0BA),
            heroStart = hero,
        )
        else -> WzyPalette(
            bg = Color(0xFF0D1117),
            surface = Color(0xFF161B22),
            surfaceHigh = Color(0xFF1C232B),
            border = Color(0xFF2A3440),
            primary = primary,
            onPrimary = onPrimary,
            text = Color(0xFFE6EDF3),
            muted = Color(0xFF9FB0BA),
            heroStart = hero,
        )
    }

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = p.primary, onPrimary = p.onPrimary,
            background = p.bg, onBackground = p.text,
            surface = p.surface, onSurface = p.text,
            surfaceVariant = p.surfaceHigh, onSurfaceVariant = p.muted, outline = p.border,
        )
    } else {
        darkColorScheme(
            primary = p.primary, onPrimary = p.onPrimary,
            primaryContainer = p.heroStart, onPrimaryContainer = p.primary,
            background = p.bg, onBackground = p.text,
            surface = p.surface, onSurface = p.text,
            surfaceVariant = p.surfaceHigh, onSurfaceVariant = p.muted, outline = p.border,
        )
    }

    val baseDensity = LocalDensity.current
    val customDensity = Density(baseDensity.density, baseDensity.fontScale * fontScale)

    CompositionLocalProvider(
        LocalWzyPalette provides p,
        LocalDensity provides customDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            content = content,
        )
    }
}
