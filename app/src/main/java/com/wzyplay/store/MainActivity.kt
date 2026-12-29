package com.wzyplay.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.wzyplay.store.data.AccentPreset
import com.wzyplay.store.data.FontStylePreset
import com.wzyplay.store.data.LocalPrefs
import com.wzyplay.store.platform.UpdateScheduler
import com.wzyplay.store.ui.WzyPlayApp
import com.wzyplay.store.ui.WzyPlayTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (UpdateScheduler.isEnabled(this)) {
            runCatching { UpdateScheduler.schedule(this) }
        }
        enableEdgeToEdge()
        setContent {
            val prefs = remember { LocalPrefs(this) }
            var themeMode by remember { mutableStateOf(prefs.getThemeMode()) }
            var accent by remember { mutableStateOf(prefs.getAccentPreset()) }
            var customAccentArgb by remember { mutableStateOf(prefs.getCustomAccentArgb()) }
            var materialYou by remember { mutableStateOf(prefs.isMaterialYou()) }
            var fullscreenMode by remember { mutableStateOf(prefs.isFullscreenMode()) }
            var performanceMode by remember { mutableStateOf(prefs.isPerformanceMode()) }
            var fontStyle by remember { mutableStateOf(prefs.getFontStyle()) }
            var fontScale by remember { mutableStateOf(prefs.getFontScale()) }

            LaunchedEffect(fullscreenMode) {
                runCatching {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    if (fullscreenMode) {
                        controller.hide(WindowInsetsCompat.Type.statusBars())
                    } else {
                        controller.show(WindowInsetsCompat.Type.statusBars())
                    }
                }
            }

            WzyPlayTheme(
                mode = themeMode,
                accent = accent,
                customAccentArgb = customAccentArgb,
                materialYou = materialYou,
                fontStyle = fontStyle,
                fontScale = fontScale,
                reducedMotion = performanceMode,
            ) {
                WzyPlayApp(
                    themeMode = themeMode,
                    accentPreset = accent,
                    customAccentArgb = customAccentArgb,
                    materialYou = materialYou,
                    fullscreenMode = fullscreenMode,
                    performanceMode = performanceMode,
                    onChangePerformanceMode = { enabled ->
                        performanceMode = enabled
                        prefs.setPerformanceMode(enabled)
                    },
                    fontStyle = fontStyle,
                    fontScale = fontScale,
                    onChangeTheme = { mode ->
                        themeMode = mode
                        prefs.setThemeMode(mode)
                    },
                    onChangeAccent = { preset ->
                        accent = preset
                        prefs.setAccentPreset(preset)
                    },
                    onChangeCustomAccent = { argb ->
                        customAccentArgb = argb
                        accent = AccentPreset.CUSTOM
                        prefs.setCustomAccentArgb(argb)
                        prefs.setAccentPreset(AccentPreset.CUSTOM)
                    },
                    onToggleMaterialYou = {
                        materialYou = !materialYou
                        prefs.setMaterialYou(materialYou)
                    },
                    onToggleFullscreen = {
                        fullscreenMode = !fullscreenMode
                        prefs.setFullscreenMode(fullscreenMode)
                    },
                    onChangeFontStyle = { style ->
                        fontStyle = style
                        prefs.setFontStyle(style)
                    },
                    onChangeFontScale = { scale ->
                        fontScale = scale
                        prefs.setFontScale(scale)
                    },
                )
            }
        }
    }
}
