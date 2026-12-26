package com.wzyplay.store.data

import kotlinx.serialization.Serializable

object WzyConfig {
    const val APP_NAME = "WzyPlay"
    const val DEVELOPER = "Theuswzy"
    const val WEBSITE_URL = "https://wzyplay.pages.dev/"
    const val PRIVACY_URL = "https://wzyplay.pages.dev/privacy"
    const val DATA_REPO_URL = "https://wzyplay.pages.dev/"
    const val SUBMIT_APP_URL = "https://wzyplay.pages.dev/"
    const val RELEASES_PAGE_URL = "https://wzyplay.pages.dev/"

    val APPS_URLS = listOf(
        "https://wzyplay.pages.dev/data/apps.json",
    )

    val CONFIG_URLS = listOf(
        "https://wzyplay.pages.dev/data/config.json",
    )
}

@Serializable
data class AppEntry(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val icon: String = "",
    val version: String = "Latest",
    val latestVersion: String = "",
    val downloadUrl: String = "",
    val repoUrl: String = "",
    val githubRepo: String = "",
    val packageName: String = "",
    val category: String = "Geral",
    val platform: String = "Android",
    val size: String = "",
    val sizeBytes: Long = 0L,
    val author: String = "",
    val stars: Int = 0,
    val versionCode: Long = 0L,
    val sha256: String = "",
    val source: String = "WzyPlay",
    val featured: Boolean = false,
    val screenshots: List<String> = emptyList(),
) {
    val displayVersion: String
        get() = latestVersion.ifBlank { version }.ifBlank { "Última" }
}

@Serializable
data class StoreConfig(
    val minStoreVersion: String = "",
    val latestStoreVersion: String = "",
    val latestStoreVersionCode: Int = 0,
    val storeDownloadUrl: String = "",
    val announcement: String = "",
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
)

@Serializable
data class GithubRelease(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val prerelease: Boolean = false,
    val published_at: String = "",
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
data class GithubAsset(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0L,
)

@Serializable
data class GithubSearchResponse(
    val items: List<GithubRepoItem> = emptyList(),
)

@Serializable
data class GithubRepoItem(
    val id: Long = 0L,
    val name: String = "",
    val full_name: String = "",
    val html_url: String = "",
    val description: String? = null,
    val stargazers_count: Int = 0,
    val owner: GithubOwner? = null,
    val topics: List<String> = emptyList(),
)

@Serializable
data class GithubOwner(
    val login: String = "",
    val avatar_url: String = "",
)

data class ResolvedApk(
    val versionName: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val notes: String,
    val abiLabel: String = "Universal",
)

data class ResolvedRelease(
    val versionName: String,
    val notes: String,
    val variants: List<ResolvedApk>,
    val isPrerelease: Boolean = false,
    val publishedAt: String = "",
) {
    val preferred: ResolvedApk get() = variants.first()
}

fun isApkPrerelease(fileName: String, releaseIsPre: Boolean): Boolean {
    if (releaseIsPre) return true
    val lower = fileName.lowercase()
    return "beta" in lower || "alpha" in lower || "nightly" in lower || "canary" in lower || "debug" in lower || "-rc" in lower
}

fun detectAbiLabel(fileName: String): String {
    val lower = fileName.lowercase()
    return when {
        "arm64" in lower || "aarch64" in lower || "v8a" in lower -> "ARM64"
        "armeabi" in lower || "armv7" in lower || "v7a" in lower -> "ARMv7"
        "x86_64" in lower -> "x86_64"
        "x86" in lower -> "x86"
        else -> "Universal"
    }
}

/**
 * Identifica o nome/sabor específico de cada APK quando um repositório publica
 * vários apps ou variantes na mesma release (ex: FOSS, TV, YouTube, Music, Huawei, etc.).
 */
fun identifyApkFlavor(fileName: String, appName: String = ""): String {
    val base = fileName
        .substringBeforeLast('.')
        .replace(Regex("""(?i)[-_.]?(v?\d+(\.\d+)+[a-z0-9-]*)"""), "")
        .replace(Regex("""(?i)[-_.]?(arm64-v8a|armeabi-v7a|arm64|aarch64|armv7|v8a|v7a|x86_64|x86|universal|release|signed|unsigned|aligned|apk|app)"""), " ")
        .replace(Regex("""[-_.]+"""), " ")
        .trim()
    val tokens = base.split(Regex("""\s+""")).filter { it.length >= 2 }
    if (tokens.isEmpty()) return detectAbiLabel(fileName)

    val appWords = appName.lowercase().split(Regex("""\s+""")).filter { it.length >= 3 }.toSet()
    val distinct = tokens.filterNot { it.lowercase() in appWords }
    val chosen = (if (distinct.isNotEmpty()) distinct else tokens).take(3).joinToString(" ") { w ->
        when (w.lowercase()) {
            "foss" -> "FOSS"
            "tv" -> "Android TV"
            "gms", "play", "google" -> "Google Play"
            "huawei", "hw" -> "Huawei"
            "noanalytics" -> "Sem Analytics"
            "fdroid" -> "F-Droid"
            "beta", "alpha", "nightly", "canary" -> w.uppercase()
            else -> w.replaceFirstChar { it.uppercase() }
        }
    }
    return chosen.ifBlank { detectAbiLabel(fileName) }
}

data class InstalledAppInfo(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
)

fun isNewerVersion(installed: String, available: String): Boolean {
    val cleanInstalled = installed.trim().removePrefix("v").removePrefix("V")
    val cleanAvailable = available.trim().removePrefix("v").removePrefix("V")
    if (cleanInstalled.isBlank() || cleanAvailable.isBlank()) return false
    if (cleanAvailable.equals("latest", true) || cleanAvailable.equals("última", true)) return false
    if (cleanInstalled.equals(cleanAvailable, ignoreCase = true)) return false

    val aParts = Regex("""\d+""").findAll(cleanInstalled).map { it.value.toIntOrNull() ?: 0 }.toList()
    val bParts = Regex("""\d+""").findAll(cleanAvailable).map { it.value.toIntOrNull() ?: 0 }.toList()
    if (aParts.isEmpty() || bParts.isEmpty()) return false

    val max = maxOf(aParts.size, bParts.size)
    for (i in 0 until max) {
        val a = aParts.getOrElse(i) { 0 }
        val b = bParts.getOrElse(i) { 0 }
        if (b != a) return b > a
    }
    return false
}

private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

fun normalizeSearch(text: String): String {
    val norm = java.text.Normalizer.normalize(text.trim().lowercase(), java.text.Normalizer.Form.NFD)
    return DIACRITICS_REGEX.replace(norm, "")
}

fun rankSearchResults(apps: List<AppEntry>, rawQuery: String, category: String = "Todos"): List<AppEntry> {
    val q = normalizeSearch(rawQuery)
    val catNorm = normalizeSearch(category)
    val base = apps.filter { app ->
        category == "Todos" || normalizeSearch(app.category) == catNorm
    }
    if (q.isEmpty()) return base
    return base.mapNotNull { app ->
        val name = normalizeSearch(app.name)
        val author = normalizeSearch(app.author)
        val cat = normalizeSearch(app.category)
        val desc = normalizeSearch(app.description)
        val pkg = normalizeSearch(app.packageName)
        val score = when {
            name == q -> 100
            name.startsWith(q) -> 85
            name.contains(q) -> 70
            cat.contains(q) || author.contains(q) -> 45
            pkg.contains(q) -> 35
            desc.contains(q) -> 20
            else -> 0
        }
        if (score > 0) app to (score * 10_000 + app.stars.coerceAtMost(9_999)) else null
    }.sortedByDescending { it.second }.map { it.first }
}
