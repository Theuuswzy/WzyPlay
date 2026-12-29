package com.wzyplay.store.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import com.wzyplay.store.data.AccentPreset
import com.wzyplay.store.data.FontStylePreset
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

private fun accentColor(preset: AccentPreset, light: Boolean, customArgb: Int): Triple<Color, Color, Color> = when (preset) {
    AccentPreset.EMERALD -> if (light) Triple(Color(0xFF00875A), Color.White, Color(0xFFDDF5E9))
    else Triple(Color(0xFF4BE3A4), Color(0xFF061812), Color(0xFF113528))
    AccentPreset.OCEAN -> if (light) Triple(Color(0xFF0065C2), Color.White, Color(0xFFDCEBFF))
    else Triple(Color(0xFF5FB0FF), Color(0xFF061626), Color(0xFF102A44))
    AccentPreset.AMBER -> if (light) Triple(Color(0xFFB36200), Color.White, Color(0xFFFFEBD6))
    else Triple(Color(0xFFFFC15E), Color(0xFF241502), Color(0xFF3B280D))
    AccentPreset.VIOLET -> if (light) Triple(Color(0xFF6B3FD9), Color.White, Color(0xFFECE4FF))
    else Triple(Color(0xFFB794FF), Color(0xFF180A33), Color(0xFF28194D))
    AccentPreset.RUBY -> if (light) Triple(Color(0xFFC81E4A), Color.White, Color(0xFFFFE4EC))
    else Triple(Color(0xFFFF6B8B), Color(0xFF2B0610), Color(0xFF3E1420))
    AccentPreset.CYAN -> if (light) Triple(Color(0xFF007C91), Color.White, Color(0xFFD8F6FA))
    else Triple(Color(0xFF38E2F7), Color(0xFF031D22), Color(0xFF0D2F38))
    AccentPreset.ROSE -> if (light) Triple(Color(0xFFB83280), Color.White, Color(0xFFFDE6F3))
    else Triple(Color(0xFFF687B3), Color(0xFF2B081B), Color(0xFF3C142B))
    AccentPreset.LIME -> if (light) Triple(Color(0xFF4D7C0F), Color.White, Color(0xFFECFCCB))
    else Triple(Color(0xFFA3E635), Color(0xFF142103), Color(0xFF23350B))
    AccentPreset.INDIGO -> if (light) Triple(Color(0xFF4338CA), Color.White, Color(0xFFE0E7FF))
    else Triple(Color(0xFF818CF8), Color(0xFF0E0B33), Color(0xFF1D1E4B))
    AccentPreset.CUSTOM -> {
        val base = Color(customArgb)
        val lum = (0.299f * base.red + 0.587f * base.green + 0.114f * base.blue)
        val onColor = if (lum > 0.55f) Color(0xFF090D12) else Color.White
        val heroTint = if (light) base.copy(alpha = 0.16f) else Color(
            red = (base.red * 0.22f).coerceIn(0f, 1f),
            green = (base.green * 0.22f).coerceIn(0f, 1f),
            blue = (base.blue * 0.22f).coerceIn(0f, 1f),
            alpha = 1f,
        )
        Triple(base, onColor, heroTint)
    }
}

val LocalWzyReducedMotion = staticCompositionLocalOf { false }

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
    customAccentArgb: Int = 0xFF10B981.toInt(),
    materialYou: Boolean = false,
    fontStyle: FontStylePreset = FontStylePreset.DEFAULT,
    fontScale: Float = 1.0f,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val effectiveMode = if (mode == ThemeMode.SYSTEM) {
        if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
    } else mode
    val isLight = effectiveMode == ThemeMode.LIGHT
    val dynamicScheme = if (materialYou && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isLight) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
    } else null
    val (basePrimary, baseOnPrimary, baseHero) = accentColor(accent, isLight, customAccentArgb)
    val primary = dynamicScheme?.primary ?: basePrimary
    val onPrimary = dynamicScheme?.onPrimary ?: baseOnPrimary
    val hero = dynamicScheme?.primaryContainer ?: baseHero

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

    val colorScheme = dynamicScheme ?: if (isLight) {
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

    val family = when (fontStyle) {
        FontStylePreset.DEFAULT -> FontFamily.Default
        FontStylePreset.ROUNDED -> FontFamily.SansSerif
        FontStylePreset.MONOSPACE -> FontFamily.Monospace
        FontStylePreset.SERIF -> FontFamily.Serif
    }
    val baseTypo = Typography()
    val customTypo = Typography(
        displayLarge = baseTypo.displayLarge.copy(fontFamily = family),
        headlineLarge = baseTypo.headlineLarge.copy(fontFamily = family),
        headlineMedium = baseTypo.headlineMedium.copy(fontFamily = family),
        titleLarge = baseTypo.titleLarge.copy(fontFamily = family),
        titleMedium = baseTypo.titleMedium.copy(fontFamily = family),
        bodyLarge = baseTypo.bodyLarge.copy(fontFamily = family),
        bodyMedium = baseTypo.bodyMedium.copy(fontFamily = family),
        bodySmall = baseTypo.bodySmall.copy(fontFamily = family),
        labelLarge = baseTypo.labelLarge.copy(fontFamily = family),
        labelMedium = baseTypo.labelMedium.copy(fontFamily = family),
        labelSmall = baseTypo.labelSmall.copy(fontFamily = family),
    )

    val baseDensity = LocalDensity.current
    val customDensity = Density(baseDensity.density, baseDensity.fontScale * fontScale)

    CompositionLocalProvider(
        LocalWzyPalette provides p,
        LocalWzyReducedMotion provides reducedMotion,
        LocalDensity provides customDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = customTypo,
            motionScheme = if (reducedMotion) MotionScheme.standard() else MotionScheme.expressive(),
            content = content,
        )
    }
}
