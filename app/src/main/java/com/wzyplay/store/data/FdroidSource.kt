package com.wzyplay.store.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.InputStreamReader

object FdroidSource {

    // Ordered by real-world download speed (Codeberg is 6x-13x faster than apt.izzysoft.de)
    private val MIRRORS = listOf(
        "https://packages.codeberg.org/~izzy/fdroid/repo",
        "https://apt.izzysoft.de/fdroid/repo",
        "https://izzy.zw.is/fdroid/repo",
    )
    private const val CACHE_FILE = "wzyplay_izzy_cache.json"
    private const val CACHE_TTL_MS = 24L * 60L * 60L * 1000L

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun mapCategory(raw: String): String = when (raw.lowercase()) {
        "games" -> "Jogos"
        "multimedia" -> "Mídia"
        "internet", "connectivity" -> "Internet"
        "security", "privacy" -> "Privacidade"
        "reading", "writing" -> "Leitura"
        "development" -> "Dev"
        else -> "Utilitários"
    }

    private fun stripHtml(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun loadCached(context: Context): List<AppEntry> {
        val file = File(context.filesDir, CACHE_FILE)
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<AppEntry>>(file.readText()) }
            .getOrDefault(emptyList())
    }

    suspend fun fetchIzzyIndex(
        context: Context,
        client: OkHttpClient,
        forceRefresh: Boolean = false,
    ): Result<List<AppEntry>> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, CACHE_FILE)
        val isFresh = file.exists() && (System.currentTimeMillis() - file.lastModified()) < CACHE_TTL_MS
        if (!forceRefresh && isFresh) {
            val cached = loadCached(context)
            if (cached.isNotEmpty()) return@withContext Result.success(cached)
        }

        val prefs = context.getSharedPreferences("wzyplay_prefs", Context.MODE_PRIVATE)
        val savedEtag = if (!forceRefresh) prefs.getString("izzy_etag", null) else null
        var lastError: Throwable? = null

        val indexClient = client.newBuilder()
            .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(180, java.util.concurrent.TimeUnit.SECONDS)
            .build()

        for (mirrorBase in MIRRORS) {
            try {
                val reqBuilder = Request.Builder()
                    .url("$mirrorBase/index-v1.json")
                    .header("User-Agent", "WzyPlay/2.0")
                if (!savedEtag.isNullOrBlank()) {
                    reqBuilder.header("If-None-Match", savedEtag)
                }

                val appsMap = LinkedHashMap<String, AppEntry>(1800)
                val pkgLatest = HashMap<String, Triple<String, Long, Pair<String, Pair<Long, String>>>>(1800)

                indexClient.newCall(reqBuilder.build()).execute().use { res ->
                    if (res.code == 304) {
                        val cached = loadCached(context)
                        if (cached.isNotEmpty()) return@withContext Result.success(cached)
                    }
                    if (!res.isSuccessful) {
                        throw IllegalStateException("HTTP ${res.code} em $mirrorBase")
                    }
                    res.header("ETag")?.takeIf { it.isNotBlank() }?.let { etag ->
                        prefs.edit().putString("izzy_etag", etag).apply()
                    }
                    JsonReader(InputStreamReader(res.body.byteStream(), Charsets.UTF_8)).use { reader ->
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "apps" -> parseAppsArray(reader, mirrorBase, appsMap)
                                "packages" -> parsePackagesObject(reader, pkgLatest)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                }

                val merged = appsMap.values.mapNotNull { base ->
                    val latest = pkgLatest[base.packageName] ?: return@mapNotNull null
                    val (apkName, verCode, rest) = latest
                    val (verName, sizeAndHash) = rest
                    val (sizeBytes, sha256) = sizeAndHash
                    if (apkName.isBlank()) return@mapNotNull null
                    base.copy(
                        version = verName.ifBlank { "Última" },
                        latestVersion = verName,
                        versionCode = verCode,
                        downloadUrl = "$mirrorBase/$apkName",
                        sizeBytes = sizeBytes,
                        sha256 = sha256,
                    )
                }

                if (merged.isNotEmpty()) {
                    val tmp = File(context.filesDir, "$CACHE_FILE.tmp")
                    tmp.writeText(json.encodeToString(merged))
                    tmp.renameTo(file)
                    return@withContext Result.success(merged)
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }

        val cached = loadCached(context)
        if (cached.isNotEmpty()) {
            Result.success(cached)
        } else {
            Result.failure(lastError ?: IllegalStateException("Não foi possível baixar o índice IzzyOnDroid."))
        }
    }

    private fun parseAppsArray(
        reader: JsonReader,
        repoBase: String,
        out: MutableMap<String, AppEntry>,
    ) {
        reader.beginArray()
        while (reader.hasNext()) {
            var pkg = ""
            var name = ""
            var summary = ""
            var desc = ""
            var topIcon = ""
            var locIcon = ""
            var locIconLang = ""
            var screenshots = emptyList<String>()
            var category = "Utilitários"
            var author = ""
            var repoUrl = ""

            reader.beginObject()
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "packageName" -> pkg = reader.nextStringSafe()
                    "name" -> name = reader.nextStringSafe()
                    "summary" -> summary = reader.nextStringSafe()
                    "icon" -> topIcon = reader.nextStringSafe()
                    "authorName" -> author = reader.nextStringSafe()
                    "sourceCode" -> repoUrl = reader.nextStringSafe()
                    "categories" -> {
                        if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                            reader.beginArray()
                            var first = true
                            while (reader.hasNext()) {
                                val cat = reader.nextStringSafe()
                                if (first && cat.isNotBlank()) {
                                    category = mapCategory(cat)
                                    first = false
                                }
                            }
                            reader.endArray()
                        } else {
                            reader.skipValue()
                        }
                    }
                    "localized" -> {
                        if (reader.peek() == JsonToken.BEGIN_OBJECT) {
                            reader.beginObject()
                            while (reader.hasNext()) {
                                val lang = reader.nextName()
                                val isPt = lang.startsWith("pt")
                                val isEn = lang.startsWith("en")
                                if ((isPt || isEn) && reader.peek() == JsonToken.BEGIN_OBJECT) {
                                    reader.beginObject()
                                    while (reader.hasNext()) {
                                        when (reader.nextName()) {
                                            "name" -> {
                                                val v = reader.nextStringSafe()
                                                if (v.isNotBlank() && (isPt || name.isBlank())) name = v
                                            }
                                            "summary" -> {
                                                val v = reader.nextStringSafe()
                                                if (v.isNotBlank() && (isPt || summary.isBlank())) summary = v
                                            }
                                            "description" -> {
                                                val v = reader.nextStringSafe()
                                                if (v.isNotBlank() && (isPt || desc.isBlank())) desc = v
                                            }
                                            "icon" -> {
                                                val v = reader.nextStringSafe()
                                                if (v.isNotBlank() && (isPt || locIcon.isBlank())) {
                                                    locIcon = v
                                                    locIconLang = lang
                                                }
                                            }
                                            "phoneScreenshots" -> {
                                                if (reader.peek() == JsonToken.BEGIN_ARRAY) {
                                                    val shots = mutableListOf<String>()
                                                    reader.beginArray()
                                                    while (reader.hasNext()) {
                                                        val s = reader.nextStringSafe()
                                                        if (s.isNotBlank()) shots.add("$repoBase/$pkg/$lang/phoneScreenshots/$s")
                                                    }
                                                    reader.endArray()
                                                    if (shots.isNotEmpty() && (isPt || screenshots.isEmpty())) {
                                                        screenshots = shots
                                                    }
                                                } else {
                                                    reader.skipValue()
                                                }
                                            }
                                            else -> reader.skipValue()
                                        }
                                    }
                                    reader.endObject()
                                } else {
                                    reader.skipValue()
                                }
                            }
                            reader.endObject()
                        } else {
                            reader.skipValue()
                        }
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()

            if (pkg.isNotBlank()) {
                val resolvedIcon = when {
                    locIcon.isNotBlank() && locIconLang.isNotBlank() -> "$repoBase/$pkg/$locIconLang/$locIcon"
                    topIcon.isNotBlank() -> "$repoBase/icons/$topIcon"
                    else -> ""
                }
                val finalDesc = summary.ifBlank { stripHtml(desc).take(220) }
                out[pkg] = AppEntry(
                    id = "izzy_$pkg",
                    name = name.ifBlank { pkg.substringAfterLast('.') },
                    description = finalDesc,
                    icon = resolvedIcon,
                    packageName = pkg,
                    category = category,
                    author = author,
                    repoUrl = repoUrl,
                    source = "IzzyOnDroid",
                    screenshots = screenshots,
                )
            }
        }
        reader.endArray()
    }

    private fun parsePackagesObject(
        reader: JsonReader,
        out: MutableMap<String, Triple<String, Long, Pair<String, Pair<Long, String>>>>,
    ) {
        reader.beginObject()
        while (reader.hasNext()) {
            val pkg = reader.nextName()
            if (reader.peek() != JsonToken.BEGIN_ARRAY) {
                reader.skipValue()
                continue
            }
            var bestCode = -1L
            var bestApk = ""
            var bestVer = ""
            var bestSize = 0L
            var bestHash = ""

            reader.beginArray()
            while (reader.hasNext()) {
                var apkName = ""
                var verName = ""
                var verCode = 0L
                var size = 0L
                var hash = ""

                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "apkName" -> apkName = reader.nextStringSafe()
                        "versionName" -> verName = reader.nextStringSafe()
                        "versionCode" -> verCode = reader.nextLongSafe()
                        "size" -> size = reader.nextLongSafe()
                        "hash" -> hash = reader.nextStringSafe()
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()

                if (verCode > bestCode && apkName.endsWith(".apk", ignoreCase = true)) {
                    bestCode = verCode
                    bestApk = apkName
                    bestVer = verName
                    bestSize = size
                    bestHash = hash
                }
            }
            reader.endArray()

            if (bestApk.isNotBlank()) {
                out[pkg] = Triple(bestApk, bestCode, bestVer to (bestSize to bestHash))
            }
        }
        reader.endObject()
    }

    private fun JsonReader.nextStringSafe(): String = when (peek()) {
        JsonToken.STRING -> nextString()
        JsonToken.NUMBER -> nextString()
        JsonToken.NULL -> { nextNull(); "" }
        else -> { skipValue(); "" }
    }

    private fun JsonReader.nextLongSafe(): Long = when (peek()) {
        JsonToken.NUMBER -> runCatching { nextLong() }.getOrDefault(0L)
        JsonToken.STRING -> nextString().toLongOrNull() ?: 0L
        JsonToken.NULL -> { nextNull(); 0L }
        else -> { skipValue(); 0L }
    }
}
