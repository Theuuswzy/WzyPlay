package com.wzyplay.store.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class CatalogRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val appsCacheFile: File get() = File(context.filesDir, "wzyplay_apps_cache.json")
    private val configCacheFile: File get() = File(context.filesDir, "wzyplay_config_cache.json")

    private fun loadBundledSeed(): List<AppEntry> = runCatching {
        context.assets.open("wzyplay_catalog.json").bufferedReader().use {
            json.decodeFromString<List<AppEntry>>(it.readText())
        }
    }.getOrDefault(emptyList())

    suspend fun loadCatalog(forceRefresh: Boolean = false): Result<List<AppEntry>> =
        withContext(Dispatchers.IO) {
            var remote: List<AppEntry> = emptyList()
            var lastError: Throwable? = null

            if (!forceRefresh && appsCacheFile.exists()) {
                remote = runCatching { json.decodeFromString<List<AppEntry>>(appsCacheFile.readText()) }
                    .getOrDefault(emptyList())
            }

            val previousCached = remote
            if (remote.isEmpty() || forceRefresh) {
                for (url in WzyConfig.APPS_URLS) {
                    try {
                        val body = fetchText(url)
                        val parsed = json.decodeFromString<List<AppEntry>>(body)
                        val mergedWithCarry = carryKnownMetadata(parsed, previousCached)
                        writeAtomic(appsCacheFile, body)
                        remote = mergedWithCarry
                        lastError = null
                        break
                    } catch (t: Throwable) {
                        lastError = t
                    }
                }
            }

            if (remote.isNotEmpty()) {
                return@withContext Result.success(remote)
            }

            val seed = loadBundledSeed()
            if (seed.isNotEmpty()) {
                return@withContext Result.success(seed)
            }

            Result.failure(lastError ?: IllegalStateException("Não foi possível carregar o catálogo."))
        }

    suspend fun loadExpandedIndex(forceRefresh: Boolean = false): Result<List<AppEntry>> =
        withContext(Dispatchers.IO) {
            FdroidSource.fetchIzzyIndex(context, client, forceRefresh)
        }

    fun mergeWithExpanded(base: List<AppEntry>, expanded: List<AppEntry>): List<AppEntry> =
        mergeCatalogs(base, expanded, emptyList())

    private fun mergeCatalogs(
        first: List<AppEntry>,
        second: List<AppEntry>,
        third: List<AppEntry>,
    ): List<AppEntry> {
        val merged = LinkedHashMap<String, AppEntry>(first.size + second.size + third.size)
        val seenPackages = HashSet<String>()
        for (source in listOf(first, second, third)) {
            for (item in source) {
                val pkg = item.packageName.lowercase().trim()
                val key = if (pkg.isNotBlank()) "pkg:$pkg" else "id:${item.id.ifBlank { item.name }.lowercase()}"
                if (pkg.isNotBlank() && seenPackages.contains(pkg)) continue
                if (!merged.containsKey(key)) {
                    merged[key] = item
                    if (pkg.isNotBlank()) seenPackages.add(pkg)
                }
            }
        }
        return merged.values.toList()
    }

    suspend fun discoverGithubApps(query: String, category: String = "Todos"): Result<List<AppEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val topicFilter = when (category) {
                    "Jogos" -> "android+game"
                    "Mídia" -> "android+media+player"
                    "Privacidade" -> "android+privacy"
                    "Dev" -> "android+developer"
                    "Leitura" -> "android+reader"
                    "Utilitários" -> "android+utility"
                    else -> "android+apk"
                }
                val q = if (query.isBlank()) {
                    "topic:$topicFilter+stars:>200"
                } else {
                    "${URLEncoder.encode(query.trim(), "UTF-8")}+android+apk"
                }
                val url = "https://api.github.com/search/repositories?q=$q&sort=stars&order=desc&per_page=30"
                val body = fetchText(url)
                val response = json.decodeFromString<GithubSearchResponse>(body)
                response.items.map { item ->
                    AppEntry(
                        id = "gh_${item.id}",
                        name = item.name.replace("-", " ").replace("_", " ").replaceFirstChar { it.uppercase() },
                        description = item.description.orEmpty().ifBlank { "Projeto Android encontrado no GitHub." },
                        icon = item.owner?.avatar_url.orEmpty(),
                        githubRepo = item.full_name,
                        repoUrl = item.html_url,
                        author = item.owner?.login.orEmpty(),
                        category = if (category == "Todos") "GitHub" else category,
                        stars = item.stargazers_count,
                    )
                }
            }
        }

    suspend fun loadConfig(): StoreConfig = withContext(Dispatchers.IO) {
        for (url in WzyConfig.CONFIG_URLS) {
            runCatching {
                val body = fetchText(url)
                val cfg = json.decodeFromString<StoreConfig>(body)
                writeAtomic(configCacheFile, body)
                return@withContext cfg
            }
        }
        if (configCacheFile.exists()) {
            runCatching { return@withContext json.decodeFromString<StoreConfig>(configCacheFile.readText()) }
        }
        StoreConfig()
    }

    suspend fun resolveRelease(app: AppEntry): Result<ResolvedRelease> = withContext(Dispatchers.IO) {
        // 1. Direct APK (IzzyOnDroid / F-Droid) — zero API rate limit
        if (app.downloadUrl.startsWith("http") && app.downloadUrl.endsWith(".apk", ignoreCase = true)) {
            val fileName = app.downloadUrl.substringAfterLast('/').ifBlank { "${app.id.ifBlank { "app" }}.apk" }
            val variant = ResolvedApk(
                versionName = app.displayVersion,
                fileName = fileName,
                downloadUrl = app.downloadUrl,
                sizeBytes = app.sizeBytes,
                notes = if (app.sha256.isNotBlank()) "SHA-256 esperado: ${app.sha256}" else "",
                abiLabel = detectAbiLabel(fileName),
            )
            return@withContext Result.success(
                ResolvedRelease(
                    versionName = variant.versionName,
                    notes = variant.notes,
                    variants = listOf(variant),
                )
            )
        }

        // 2. GitHub Releases (com filtro rigoroso de instalador, releaseKeyword e flavorRank)
        val ghSlug = app.githubRepo.trim().ifBlank { extractGithubSlug(app.repoUrl) }
        if (ghSlug.isNotBlank()) {
            runCatching {
                val body = fetchText("https://api.github.com/repos/$ghSlug/releases/latest")
                val rel = json.decodeFromString<GithubRelease>(body)
                val validAssets = rel.assets.filter { isInstallablePackageAsset(it.name, it.browser_download_url) }
                val apkAssets = filterAssetsByReleaseKeyword(validAssets, app.releaseKeyword, rel.tag_name, rel.name)
                if (apkAssets.isNotEmpty()) {
                    val ver = rel.tag_name.ifBlank { rel.name }
                    val variants = apkAssets
                        .map {
                            ResolvedApk(
                                versionName = ver,
                                fileName = it.name,
                                downloadUrl = it.browser_download_url,
                                sizeBytes = it.size,
                                notes = rel.body,
                                abiLabel = detectAbiLabel(it.name),
                            )
                        }
                        .sortedWith(compareBy<ResolvedApk> { abiPriority(it.abiLabel) }.thenBy { apkFlavorPriority(it.fileName) })
                    val ch = detectReleaseChannel(variants.first().fileName, rel.tag_name, rel.name, rel.prerelease, flagAuthoritative = true)
                    return@withContext Result.success(
                        ResolvedRelease(ver, rel.body, variants, isPrerelease = ch != "ESTÁVEL", publishedAt = rel.published_at, channel = ch)
                    )
                }
            }
        }

        // 3. GitLab Releases
        val glSlug = extractHostSlug(app.repoUrl, "gitlab.com")
        if (glSlug.isNotBlank()) {
            runCatching {
                val encoded = URLEncoder.encode(glSlug, "UTF-8")
                val body = fetchText("https://gitlab.com/api/v4/projects/$encoded/releases/permalink/latest")
                val obj = kotlinx.serialization.json.Json.parseToJsonElement(body) as kotlinx.serialization.json.JsonObject
                val tag = (obj["tag_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                val desc = (obj["description"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                val links = ((obj["assets"] as? kotlinx.serialization.json.JsonObject)
                    ?.get("links") as? kotlinx.serialization.json.JsonArray).orEmpty()
                val variants = links.mapNotNull { el ->
                    val lo = el as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                    val url = (lo["direct_asset_url"] ?: lo["url"])?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }.orEmpty()
                    val name = (lo["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
                    if (!url.contains(".apk", true) && !name.contains(".apk", true)) return@mapNotNull null
                    val fileName = name.ifBlank { url.substringAfterLast('/') }
                    ResolvedApk(tag, fileName, url, 0L, desc, detectAbiLabel(fileName))
                }.sortedBy { abiPriority(it.abiLabel) }
                if (variants.isNotEmpty()) {
                    return@withContext Result.success(ResolvedRelease(tag, desc, variants))
                }
            }
        }

        // 4. Codeberg Releases
        val cbSlug = extractHostSlug(app.repoUrl, "codeberg.org")
        if (cbSlug.isNotBlank()) {
            runCatching {
                val body = fetchText("https://codeberg.org/api/v1/repos/$cbSlug/releases/latest")
                val rel = json.decodeFromString<GithubRelease>(body)
                val apkAssets = rel.assets.filter {
                    val lower = it.name.lowercase()
                    lower.endsWith(".apk") || lower.endsWith(".apks") || lower.endsWith(".apkm") || lower.endsWith(".xapk")
                }
                if (apkAssets.isNotEmpty()) {
                    val ver = rel.tag_name.ifBlank { rel.name }
                    val variants = apkAssets.map {
                        ResolvedApk(ver, it.name, it.browser_download_url, it.size, rel.body, detectAbiLabel(it.name))
                    }.sortedBy { abiPriority(it.abiLabel) }
                    return@withContext Result.success(ResolvedRelease(ver, rel.body, variants))
                }
            }
        }

        // 5. Fallback direct URL
        if (app.downloadUrl.startsWith("http")) {
            val fileName = "${app.id.ifBlank { "app" }}.apk"
            val variant = ResolvedApk(app.displayVersion, fileName, app.downloadUrl, app.sizeBytes, "", detectAbiLabel(fileName))
            return@withContext Result.success(ResolvedRelease(variant.versionName, "", listOf(variant)))
        }

        Result.failure(IllegalStateException("Nenhum APK disponível para este aplicativo."))
    }

    suspend fun resolveAllReleases(app: AppEntry): Result<List<ResolvedRelease>> = withContext(Dispatchers.IO) {
        val ghSlug = app.githubRepo.trim().ifBlank { extractGithubSlug(app.repoUrl) }
        if (ghSlug.isNotBlank()) {
            val includePre = LocalPrefs(context).isIncludePrereleases()
            runCatching {
                val body = fetchText("https://api.github.com/repos/$ghSlug/releases?per_page=12")
                val rels = json.decodeFromString<List<GithubRelease>>(body)
                val pkgLower = app.packageName.trim().lowercase()
                val scopedRels = if (pkgLower.isNotBlank() && rels.any { pkgLower in "${it.tag_name} ${it.name}".lowercase() }) {
                    rels.filter { pkgLower in "${it.tag_name} ${it.name}".lowercase() }
                } else rels
                val mapped = scopedRels.mapNotNull { rel ->
                    val validAssets = rel.assets.filter { isInstallablePackageAsset(it.name, it.browser_download_url) }
                    val apkAssets = filterAssetsByReleaseKeyword(validAssets, app.releaseKeyword, rel.tag_name, rel.name)
                    if (apkAssets.isEmpty()) return@mapNotNull null
                    val ver = rel.tag_name.ifBlank { rel.name }
                    val variants = apkAssets.map {
                        ResolvedApk(ver, it.name, it.browser_download_url, it.size, rel.body, detectAbiLabel(it.name))
                    }.sortedWith(compareBy<ResolvedApk> { abiPriority(it.abiLabel) }.thenBy { apkFlavorPriority(it.fileName) })
                    val ch = detectReleaseChannel(variants.first().fileName, rel.tag_name, rel.name, rel.prerelease, flagAuthoritative = true)
                    ResolvedRelease(ver, rel.body, variants, isPrerelease = ch != "ESTÁVEL", publishedAt = rel.published_at, channel = ch)
                }
                if (mapped.isNotEmpty()) {
                    val ordered = if (includePre) mapped else mapped.sortedBy { if (it.isPrerelease) 1 else 0 }
                    return@withContext Result.success(ordered)
                }
            }
        }
        resolveRelease(app).map { listOf(it) }
    }

    suspend fun resolveLatestApk(app: AppEntry): Result<ResolvedApk> =
        resolveRelease(app).map { it.preferred }

    private fun abiPriority(label: String): Int {
        if (label.equals("Universal", ignoreCase = true)) return 50
        val wanted = when (label.uppercase()) {
            "ARM64" -> setOf("arm64-v8a", "aarch64")
            "ARMV7" -> setOf("armeabi-v7a", "armeabi")
            "X86_64" -> setOf("x86_64")
            "X86" -> setOf("x86")
            else -> emptySet()
        }
        val deviceOrder = Build.SUPPORTED_ABIS.indexOfFirst { it.lowercase() in wanted }
        return if (deviceOrder >= 0) deviceOrder else 100
    }

    /**
     * Preserva versão, tamanho, link de download e contagem conhecidos caso uma atualização
     * do catálogo chegue temporariamente incompleta para algum aplicativo.
     */
    private fun carryKnownMetadata(fresh: List<AppEntry>, previous: List<AppEntry>): List<AppEntry> {
        if (previous.isEmpty()) return fresh
        val prevByKey = previous.associateBy { it.id.ifBlank { it.packageName.ifBlank { it.name } } }
        return fresh.map { item ->
            val key = item.id.ifBlank { item.packageName.ifBlank { item.name } }
            val old = prevByKey[key] ?: return@map item
            item.copy(
                version = if (item.version.isBlank() || item.version.equals("Latest", true)) old.version else item.version,
                latestVersion = item.latestVersion.ifBlank { old.latestVersion },
                downloadUrl = item.downloadUrl.ifBlank { old.downloadUrl },
                sizeBytes = if (item.sizeBytes > 0L) item.sizeBytes else old.sizeBytes,
                downloadCount = if (item.downloadCount > 0L) item.downloadCount else old.downloadCount,
            )
        }
    }

    private fun extractHostSlug(url: String, host: String): String {
        val escaped = Regex.escape(host)
        val match = Regex("""$escaped/([^/\s]+/[^/\s#?]+)""").find(url) ?: return ""
        return match.groupValues[1].removeSuffix(".git")
    }

    suspend fun checkSelfUpdate(
        config: StoreConfig,
        currentVersionCode: Int,
        currentVersionName: String,
    ): ResolvedApk? = withContext(Dispatchers.IO) {
        if (config.storeDownloadUrl.startsWith("http") &&
            (config.latestStoreVersionCode > currentVersionCode ||
                isNewerVersion(currentVersionName, config.latestStoreVersion))
        ) {
            return@withContext ResolvedApk(
                versionName = config.latestStoreVersion.ifBlank { "Nova versão" },
                fileName = "WzyPlay-${config.latestStoreVersion.ifBlank { "update" }}.apk",
                downloadUrl = config.storeDownloadUrl,
                sizeBytes = 0L,
                notes = config.announcement,
            )
        }
        null
    }

    fun clearCache() {
        runCatching { appsCacheFile.delete() }
        runCatching { configCacheFile.delete() }
        runCatching { File(context.filesDir, "wzyplay_izzy_cache.json").delete() }
    }

    fun getInstalledAppsMap(packages: Collection<String>): Map<String, InstalledAppInfo> {
        val pm = context.packageManager
        val result = mutableMapOf<String, InstalledAppInfo>()
        for (pkg in packages) {
            if (pkg.isBlank()) continue
            runCatching {
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
                result[pkg] = InstalledAppInfo(
                    packageName = pkg,
                    versionName = info.versionName.orEmpty(),
                    versionCode = code,
                )
            }
        }
        return result
    }

    private fun extractGithubSlug(url: String): String {
        val match = Regex("""github\.com/([^/\s]+/[^/\s#?]+)""").find(url) ?: return ""
        return match.groupValues[1].removeSuffix(".git")
    }

    private fun fetchText(url: String): String {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", "WzyPlay/2.0")
            .header("Accept", "application/json")
        val prefs = LocalPrefs(context)
        when {
            url.contains("api.github.com") -> {
                val token = prefs.getGithubToken()
                if (token.isNotBlank()) reqBuilder.header("Authorization", "Bearer $token")
            }
            url.contains("gitlab.com/api") -> {
                val token = prefs.getGitlabToken()
                if (token.isNotBlank()) reqBuilder.header("PRIVATE-TOKEN", token)
            }
            url.contains("codeberg.org/api") -> {
                val token = prefs.getCodebergToken()
                if (token.isNotBlank()) reqBuilder.header("Authorization", "token $token")
            }
        }
        client.newCall(reqBuilder.build()).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("HTTP ${res.code} ao acessar $url")
            return res.body.string()
        }
    }

    private fun writeAtomic(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        tmp.renameTo(target)
    }
}
