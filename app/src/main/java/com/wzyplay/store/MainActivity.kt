package com.wzyplay.store

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
            var fontScale by remember { mutableStateOf(prefs.getFontScale()) }
            WzyPlayTheme(mode = themeMode, accent = accent, fontScale = fontScale) {
                WzyPlayApp(
                    themeMode = themeMode,
                    accentPreset = accent,
                    fontScale = fontScale,
                    onChangeTheme = { mode ->
                        themeMode = mode
                        prefs.setThemeMode(mode)
                    },
                    onChangeAccent = { preset ->
                        accent = preset
                        prefs.setAccentPreset(preset)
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
