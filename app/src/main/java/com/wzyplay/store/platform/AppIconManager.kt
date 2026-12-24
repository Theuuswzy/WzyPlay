package com.wzyplay.store.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppIconStyle(val aliasSuffix: String, val label: String, val bgHex: Long, val fgHex: Long) {
    DEFAULT(".LauncherDefault", "WzyPlay", 0xFF0D1117, 0xFF4BE3A4),
    MIDNIGHT(".LauncherMidnight", "Midnight", 0xFF090D16, 0xFF5FB0FF),
    SUNSET(".LauncherSunset", "Sunset", 0xFF24120B, 0xFFFF8A5B),
    OCEAN(".LauncherOcean", "Ocean", 0xFF082032, 0xFF38BDF8),
    NEON(".LauncherNeon", "Neon", 0xFF140B24, 0xFFC084FC),
    GOLD(".LauncherGold", "Ouro", 0xFF1E1708, 0xFFFACC15),
}

object AppIconManager {
    private const val PREF_KEY = "app_icon_style"

    fun current(context: Context): AppIconStyle {
        val raw = context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
            .getString(PREF_KEY, AppIconStyle.DEFAULT.name)
        return runCatching { AppIconStyle.valueOf(raw ?: AppIconStyle.DEFAULT.name) }
            .getOrDefault(AppIconStyle.DEFAULT)
    }

    fun apply(context: Context, chosen: AppIconStyle) {
        val pm = context.packageManager
        val pkg = context.packageName
        for (style in AppIconStyle.entries) {
            val comp = ComponentName(pkg, "$pkg${style.aliasSuffix}")
            val state = if (style == chosen) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            runCatching {
                pm.setComponentEnabledSetting(comp, state, PackageManager.DONT_KILL_APP)
            }
        }
        context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
            .edit().putString(PREF_KEY, chosen.name).apply()
    }
}
