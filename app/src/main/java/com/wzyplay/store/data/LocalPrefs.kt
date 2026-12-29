package com.wzyplay.store.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class DownloadRecord(
    val appId: String,
    val appName: String,
    val versionName: String,
    val fileName: String,
    val sha256: String,
    val timestampMs: Long,
)

/** Moves the new record to the top, removing an older entry for the same app + file, capped at [limit]. */
fun mergeDownloadHistory(existing: List<DownloadRecord>, record: DownloadRecord, limit: Int = 30): List<DownloadRecord> =
    (listOf(record) + existing.filterNot { it.appId == record.appId && it.fileName == record.fileName }).take(limit)

/** True when an identical download (same app, file and checksum) was recorded within [windowMs]. */
fun isDuplicateDownloadRecord(existing: List<DownloadRecord>, record: DownloadRecord, windowMs: Long = 10_000L): Boolean =
    existing.any {
        it.appId == record.appId && it.fileName == record.fileName && it.sha256 == record.sha256 &&
            kotlin.math.abs(it.timestampMs - record.timestampMs) <= windowMs
    }

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    TWILIGHT("Crepúsculo"),
    DARK("Escuro"),
    OLED("OLED"),
}

enum class AccentPreset(val label: String) {
    EMERALD("Esmeralda"),
    OCEAN("Oceano"),
    AMBER("Âmbar"),
    VIOLET("Violeta"),
    RUBY("Rubi"),
    CYAN("Ciano"),
    ROSE("Rosa"),
    LIME("Lima"),
    INDIGO("Índigo"),
    CUSTOM("Personalizada"),
}

enum class FontStylePreset(val label: String) {
    DEFAULT("Padrão"),
    ROUNDED("Arredondada"),
    MONOSPACE("Técnica"),
    SERIF("Editorial"),
}

@Serializable
data class CustomAppPack(
    val id: String,
    val name: String,
    val appIds: List<String>,
)

enum class InstallerMethod(val label: String, val subtitle: String) {
    STANDARD("Padrão do Android", "Sessão nativa segura (APK / APKS / XAPK)"),
    SHIZUKU("Shizuku", "Instalação em lote sem tocar em cada tela"),
    WIRELESS_ADB("ADB sem fio", "Usa Depuração Wi-Fi do aparelho"),
}

class LocalPrefs(context: Context) {

    private val prefs = context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val secrets = SecureSecretStore(context)

    init {
        // Migrate all legacy plaintext credentials before the preferences can be backed up.
        listOf(KEY_VT_KEY, KEY_GH_TOKEN, KEY_AI_KEY, KEY_GL_TOKEN, KEY_CB_TOKEN).forEach { key ->
            secrets.get(key, key)
        }
    }

    fun getFavorites(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()

    fun toggleFavorite(appId: String): Set<String> {
        val updated = getFavorites().toMutableSet()
        if (!updated.add(appId)) updated.remove(appId)
        prefs.edit().putStringSet(KEY_FAVORITES, updated).apply()
        return updated
    }

    fun getThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME, ThemeMode.DARK.name)
        return runCatching { ThemeMode.valueOf(raw ?: ThemeMode.DARK.name) }.getOrDefault(ThemeMode.DARK)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun getAccentPreset(): AccentPreset {
        val raw = prefs.getString(KEY_ACCENT, AccentPreset.EMERALD.name)
        return runCatching { AccentPreset.valueOf(raw ?: AccentPreset.EMERALD.name) }.getOrDefault(AccentPreset.EMERALD)
    }

    fun setAccentPreset(preset: AccentPreset) {
        prefs.edit().putString(KEY_ACCENT, preset.name).apply()
    }

    fun getVirusTotalKey(): String = secrets.get(KEY_VT_KEY, KEY_VT_KEY)

    fun setVirusTotalKey(key: String) {
        check(secrets.put(KEY_VT_KEY, key.trim())) { "Não foi possível proteger a chave do VirusTotal." }
    }

    fun getGithubToken(): String = secrets.get(KEY_GH_TOKEN, KEY_GH_TOKEN)

    fun setGithubToken(token: String) {
        check(secrets.put(KEY_GH_TOKEN, token.trim())) { "Não foi possível proteger o token do GitHub." }
    }

    fun isCompactMode(): Boolean = prefs.getBoolean(KEY_COMPACT, false)
    fun setCompactMode(v: Boolean) { prefs.edit().putBoolean(KEY_COMPACT, v).apply() }

    fun isWifiOnly(): Boolean = prefs.getBoolean(KEY_WIFI_ONLY, false)
    fun setWifiOnly(v: Boolean) { prefs.edit().putBoolean(KEY_WIFI_ONLY, v).apply() }

    fun isModernLayout(): Boolean = prefs.getBoolean(KEY_MODERN, true)
    fun setModernLayout(v: Boolean) { prefs.edit().putBoolean(KEY_MODERN, v).apply() }

    fun getAdsWatched(): Int = prefs.getInt(KEY_ADS_WATCHED, 0)
    fun incrementAdsWatched(): Int {
        val next = getAdsWatched() + 1
        prefs.edit().putInt(KEY_ADS_WATCHED, next).apply()
        return next
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun getAiProviderName(): String = prefs.getString(KEY_AI_PROVIDER, "GEMINI").orEmpty()
    fun setAiProviderName(v: String) { prefs.edit().putString(KEY_AI_PROVIDER, v).apply() }

    fun getAiKey(): String = secrets.get(KEY_AI_KEY, KEY_AI_KEY)
    fun setAiKey(v: String) { check(secrets.put(KEY_AI_KEY, v.trim())) { "Não foi possível proteger a chave da IA." } }

    fun getAiModel(): String = prefs.getString(KEY_AI_MODEL, "").orEmpty()
    fun setAiModel(v: String) { prefs.edit().putString(KEY_AI_MODEL, v.trim()).apply() }

    fun isAiStarEnabled(): Boolean = prefs.getBoolean(KEY_AI_STAR, true)
    fun setAiStarEnabled(v: Boolean) { prefs.edit().putBoolean(KEY_AI_STAR, v).apply() }

    fun isPillBar(): Boolean = prefs.getBoolean(KEY_PILL_BAR, true)
    fun setPillBar(v: Boolean) { prefs.edit().putBoolean(KEY_PILL_BAR, v).apply() }

    fun getBarScale(): Float = prefs.getFloat(KEY_BAR_SCALE, 1.0f).coerceIn(0.85f, 1.15f)
    fun setBarScale(v: Float) { prefs.edit().putFloat(KEY_BAR_SCALE, v.coerceIn(0.85f, 1.15f)).apply() }

    fun getFontScale(): Float = prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.85f, 1.2f)
    fun setFontScale(v: Float) { prefs.edit().putFloat(KEY_FONT_SCALE, v.coerceIn(0.85f, 1.2f)).apply() }

    fun getCustomAccentArgb(): Int = prefs.getInt(KEY_CUSTOM_ACCENT, 0xFF10B981.toInt())
    fun setCustomAccentArgb(argb: Int) { prefs.edit().putInt(KEY_CUSTOM_ACCENT, argb).apply() }

    fun isPerformanceMode(): Boolean = prefs.getBoolean(KEY_PERF_MODE, false)
    fun setPerformanceMode(v: Boolean) { prefs.edit().putBoolean(KEY_PERF_MODE, v).apply() }

    fun isOnboardingDone(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
    fun setOnboardingDone(v: Boolean) { prefs.edit().putBoolean(KEY_ONBOARDING_DONE, v).apply() }

    fun getInstallerMethod(): InstallerMethod {
        val raw = prefs.getString(KEY_INSTALLER_METHOD, InstallerMethod.STANDARD.name)
        return runCatching { InstallerMethod.valueOf(raw ?: InstallerMethod.STANDARD.name) }
            .getOrDefault(InstallerMethod.STANDARD)
    }
    fun setInstallerMethod(m: InstallerMethod) { prefs.edit().putString(KEY_INSTALLER_METHOD, m.name).apply() }

    fun getMiniGameBest(): Int = prefs.getInt(KEY_GAME_BEST, 0)
    fun setMiniGameBest(score: Int) {
        if (score > getMiniGameBest()) prefs.edit().putInt(KEY_GAME_BEST, score).apply()
    }

    fun getMaxConcurrentDownloads(): Int = prefs.getInt(KEY_MAX_CONCURRENT_DL, 2).coerceIn(1, 3)
    fun setMaxConcurrentDownloads(v: Int) { prefs.edit().putInt(KEY_MAX_CONCURRENT_DL, v.coerceIn(1, 3)).apply() }

    fun getDismissedAnnouncement(): String = prefs.getString(KEY_DISMISSED_NOTICE, "").orEmpty()
    fun setDismissedAnnouncement(text: String) { prefs.edit().putString(KEY_DISMISSED_NOTICE, text).apply() }

    fun isMaterialYou(): Boolean = prefs.getBoolean(KEY_MATERIAL_YOU, false)
    fun setMaterialYou(v: Boolean) { prefs.edit().putBoolean(KEY_MATERIAL_YOU, v).apply() }

    fun isFullscreenMode(): Boolean = prefs.getBoolean(KEY_FULLSCREEN, false)
    fun setFullscreenMode(v: Boolean) { prefs.edit().putBoolean(KEY_FULLSCREEN, v).apply() }

    fun isGlassBar(): Boolean = prefs.getBoolean(KEY_GLASS_BAR, true)
    fun setGlassBar(v: Boolean) { prefs.edit().putBoolean(KEY_GLASS_BAR, v).apply() }

    fun getFontStyle(): FontStylePreset {
        val raw = prefs.getString(KEY_FONT_STYLE, FontStylePreset.DEFAULT.name)
        return runCatching { FontStylePreset.valueOf(raw ?: FontStylePreset.DEFAULT.name) }.getOrDefault(FontStylePreset.DEFAULT)
    }
    fun setFontStyle(style: FontStylePreset) { prefs.edit().putString(KEY_FONT_STYLE, style.name).apply() }

    fun getRefreshMascotName(): String = prefs.getString(KEY_REFRESH_MASCOT, "CAT").orEmpty()
    fun setRefreshMascotName(name: String) { prefs.edit().putString(KEY_REFRESH_MASCOT, name).apply() }

    fun getGitlabToken(): String = secrets.get(KEY_GL_TOKEN, KEY_GL_TOKEN)
    fun setGitlabToken(token: String) { check(secrets.put(KEY_GL_TOKEN, token.trim())) { "Não foi possível proteger o token do GitLab." } }

    fun getCodebergToken(): String = secrets.get(KEY_CB_TOKEN, KEY_CB_TOKEN)
    fun setCodebergToken(token: String) { check(secrets.put(KEY_CB_TOKEN, token.trim())) { "Não foi possível proteger o token do Codeberg." } }

    fun isIncludePrereleases(): Boolean = prefs.getBoolean(KEY_PRERELEASES, false)
    fun setIncludePrereleases(v: Boolean) { prefs.edit().putBoolean(KEY_PRERELEASES, v).apply() }

    fun getHiddenApps(): Set<String> = prefs.getStringSet(KEY_HIDDEN_APPS, emptySet())?.toSet() ?: emptySet()
    fun toggleHiddenApp(appId: String): Set<String> {
        val updated = getHiddenApps().toMutableSet()
        if (!updated.add(appId)) updated.remove(appId)
        prefs.edit().putStringSet(KEY_HIDDEN_APPS, updated).apply()
        return updated
    }
    fun clearHiddenApps() { prefs.edit().remove(KEY_HIDDEN_APPS).apply() }

    fun getIgnoredUpdates(): Set<String> = prefs.getStringSet(KEY_IGNORED_UPDATES, emptySet())?.toSet() ?: emptySet()
    fun toggleIgnoredUpdate(appId: String): Set<String> {
        val updated = getIgnoredUpdates().toMutableSet()
        if (!updated.add(appId)) updated.remove(appId)
        prefs.edit().putStringSet(KEY_IGNORED_UPDATES, updated).apply()
        return updated
    }

    fun getQuickShortcuts(): List<String> {
        val raw = prefs.getString(KEY_QUICK_SHORTCUTS, null)
        if (raw.isNullOrBlank()) return DEFAULT_SHORTCUTS
        val parsed = raw.split(",").filter { it.isNotBlank() }
        return if (parsed.isEmpty()) DEFAULT_SHORTCUTS else parsed
    }
    fun setQuickShortcuts(ids: List<String>) {
        prefs.edit().putString(KEY_QUICK_SHORTCUTS, ids.distinct().take(6).joinToString(",")).apply()
    }

    fun getCustomPacks(): List<CustomAppPack> {
        val raw = prefs.getString(KEY_CUSTOM_PACKS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<CustomAppPack>>(raw) }.getOrDefault(emptyList())
    }
    fun addCustomPack(pack: CustomAppPack): List<CustomAppPack> {
        val updated = listOf(pack) + getCustomPacks().filterNot { it.id == pack.id }
        prefs.edit().putString(KEY_CUSTOM_PACKS, json.encodeToString(updated)).apply()
        return updated
    }
    fun removeCustomPack(id: String): List<CustomAppPack> {
        val updated = getCustomPacks().filterNot { it.id == id }
        prefs.edit().putString(KEY_CUSTOM_PACKS, json.encodeToString(updated)).apply()
        return updated
    }

    fun isTabEnabled(key: String, default: Boolean = false): Boolean = prefs.getBoolean("tab_$key", default)
    fun setTabEnabled(key: String, v: Boolean) { prefs.edit().putBoolean("tab_$key", v).apply() }

    fun isBgUpdateCheckEnabled(): Boolean = prefs.getBoolean(KEY_BG_UPDATES, true)
    fun setBgUpdateCheckEnabled(v: Boolean) { prefs.edit().putBoolean(KEY_BG_UPDATES, v).apply() }

    fun isSilentInstallEnabled(): Boolean = prefs.getBoolean(KEY_SILENT_INSTALL, false)
    fun setSilentInstallEnabled(v: Boolean) { prefs.edit().putBoolean(KEY_SILENT_INSTALL, v).apply() }

    fun isDualBarEnabled(): Boolean = prefs.getBoolean(KEY_DUAL_BAR, true)
    fun setDualBarEnabled(v: Boolean) { prefs.edit().putBoolean(KEY_DUAL_BAR, v).apply() }

    fun getHistory(): List<DownloadRecord> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<DownloadRecord>>(raw) }
            .getOrDefault(emptyList())
    }

    fun addHistory(record: DownloadRecord): List<DownloadRecord> {
        val current = getHistory()
        // Guard against the same completed download being recorded twice (UI + background service).
        if (isDuplicateDownloadRecord(current, record)) return current
        val updated = mergeDownloadHistory(current, record)
        val counts = getAppDownloadCounts().toMutableMap()
        counts[record.appId] = (counts[record.appId] ?: 0) + 1
        prefs.edit()
            .putString(KEY_HISTORY, json.encodeToString(updated))
            .putInt(KEY_TOTAL_DOWNLOADS, getTotalDownloads() + 1)
            .putString(KEY_APP_DOWNLOAD_COUNTS, json.encodeToString(counts))
            .apply()
        return updated
    }

    /** Lifetime completed downloads. The visible history is capped, so it cannot be used as a counter. */
    fun getTotalDownloads(): Int = maxOf(prefs.getInt(KEY_TOTAL_DOWNLOADS, 0), getHistory().size)

    fun getAppDownloadCounts(): Map<String, Int> {
        val raw = prefs.getString(KEY_APP_DOWNLOAD_COUNTS, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, Int>>(raw) }.getOrDefault(emptyMap())
    }

    private companion object {
        const val KEY_FAVORITES = "favorites"
        const val KEY_HISTORY = "download_history"
        const val KEY_TOTAL_DOWNLOADS = "total_downloads"
        const val KEY_APP_DOWNLOAD_COUNTS = "app_download_counts"
        const val KEY_THEME = "theme_mode"
        const val KEY_ACCENT = "accent_preset"
        const val KEY_VT_KEY = "virustotal_key"
        const val KEY_GH_TOKEN = "github_token"
        const val KEY_COMPACT = "compact_mode"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_MODERN = "modern_layout"
        const val KEY_ADS_WATCHED = "ads_watched"
        const val KEY_AI_PROVIDER = "ai_provider"
        const val KEY_AI_KEY = "ai_key"
        const val KEY_AI_MODEL = "ai_model"
        const val KEY_AI_STAR = "ai_star_enabled"
        const val KEY_PILL_BAR = "pill_bar_style"
        const val KEY_BAR_SCALE = "bar_scale"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_CUSTOM_ACCENT = "custom_accent_argb"
        const val KEY_PERF_MODE = "perf_mode"
        const val KEY_REDUCED_MOTION = "reduced_motion"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_INSTALLER_METHOD = "installer_method"
        const val KEY_GAME_BEST = "minigame_best"
        const val KEY_MAX_CONCURRENT_DL = "max_concurrent_dl"
        const val KEY_DISMISSED_NOTICE = "dismissed_notice"
        const val KEY_MATERIAL_YOU = "material_you"
        const val KEY_FULLSCREEN = "fullscreen_mode"
        const val KEY_GLASS_BAR = "glass_bar"
        const val KEY_FONT_STYLE = "font_style"
        const val KEY_REFRESH_MASCOT = "refresh_mascot"
        const val KEY_GL_TOKEN = "gitlab_token"
        const val KEY_CB_TOKEN = "codeberg_token"
        const val KEY_PRERELEASES = "include_prereleases"
        const val KEY_HIDDEN_APPS = "hidden_apps"
        const val KEY_IGNORED_UPDATES = "ignored_updates"
        const val KEY_QUICK_SHORTCUTS = "quick_shortcuts"
        const val KEY_CUSTOM_PACKS = "custom_packs"
        const val KEY_BG_UPDATES = "bg_update_check"
        const val KEY_SILENT_INSTALL = "silent_install_mode"
        const val KEY_DUAL_BAR = "dual_bar_enabled"
        val DEFAULT_SHORTCUTS = listOf("theme", "autoupdate", "wifi", "materialyou", "compact", "sounds")
    }
}
