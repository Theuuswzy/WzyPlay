package com.wzyplay.store.platform

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.wzyplay.store.data.AccentPreset
import com.wzyplay.store.data.LocalPrefs
import com.wzyplay.store.data.ThemeMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class WzyProfileBackup(
    val version: Int = 1,
    val themeMode: String = ThemeMode.DARK.name,
    val accentPreset: String = AccentPreset.EMERALD.name,
    val customAccentArgb: Int = 0xFF10B981.toInt(),
    val favorites: List<String> = emptyList(),
    val wifiOnly: Boolean = false,
    val compactMode: Boolean = false,
    val modernLayout: Boolean = true,
    val performanceMode: Boolean = false,
    val maxConcurrentDownloads: Int = 2,
    val miniGameBest: Int = 0,
)

object ProfileBackupManager {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun exportAndShare(context: Context): Result<String> = runCatching {
        val prefs = LocalPrefs(context)
        val payload = WzyProfileBackup(
            themeMode = prefs.getThemeMode().name,
            accentPreset = prefs.getAccentPreset().name,
            customAccentArgb = prefs.getCustomAccentArgb(),
            favorites = prefs.getFavorites().toList(),
            wifiOnly = prefs.isWifiOnly(),
            compactMode = prefs.isCompactMode(),
            modernLayout = prefs.isModernLayout(),
            performanceMode = prefs.isPerformanceMode(),
            maxConcurrentDownloads = prefs.getMaxConcurrentDownloads(),
            miniGameBest = prefs.getMiniGameBest(),
        )
        val dir = File(context.cacheDir, "downloads").apply { mkdirs() }
        val file = File(dir, "wzyplay-backup.wzy")
        file.writeText(json.encodeToString(payload))

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Backup do perfil WzyPlay")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Salvar backup do WzyPlay (.wzy)"))
        "Backup gerado (${payload.favorites.size} favoritos)."
    }

    fun restoreFromText(context: Context, rawText: String): Result<String> = runCatching {
        val backup = json.decodeFromString<WzyProfileBackup>(rawText)
        val prefs = LocalPrefs(context)
        runCatching { ThemeMode.valueOf(backup.themeMode) }.onSuccess { prefs.setThemeMode(it) }
        runCatching { AccentPreset.valueOf(backup.accentPreset) }.onSuccess { prefs.setAccentPreset(it) }
        prefs.setCustomAccentArgb(backup.customAccentArgb)
        prefs.setWifiOnly(backup.wifiOnly)
        prefs.setCompactMode(backup.compactMode)
        prefs.setModernLayout(backup.modernLayout)
        prefs.setPerformanceMode(backup.performanceMode)
        prefs.setMaxConcurrentDownloads(backup.maxConcurrentDownloads)
        prefs.setMiniGameBest(backup.miniGameBest)
        backup.favorites.forEach { fav ->
            if (!prefs.getFavorites().contains(fav)) prefs.toggleFavorite(fav)
        }
        "Perfil restaurado (${backup.favorites.size} favoritos e ajustes)."
    }
}
