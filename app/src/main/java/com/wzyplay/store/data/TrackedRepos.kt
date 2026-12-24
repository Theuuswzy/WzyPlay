package com.wzyplay.store.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object RepoLinkDetector {

    fun buildTrackedEntry(rawUrl: String): Result<AppEntry> = runCatching {
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw IllegalArgumentException("Cole uma URL válida começando com https://")
        }

        val gh = Regex("""github\.com/([^/\s]+)/([^/\s#?]+)""").find(url)
        if (gh != null) {
            val owner = gh.groupValues[1]
            val repo = gh.groupValues[2].removeSuffix(".git")
            return@runCatching AppEntry(
                id = "track_gh_${owner}_$repo".lowercase(),
                name = repo.replace("-", " ").replace("_", " ").replaceFirstChar { it.uppercase() },
                description = "Repositório GitHub rastreado manualmente.",
                githubRepo = "$owner/$repo",
                repoUrl = "https://github.com/$owner/$repo",
                author = owner,
                category = "Rastreados",
                source = "GitHub (rastreado)",
            )
        }

        val gl = Regex("""gitlab\.com/([^/\s]+(?:/[^/\s#?]+)+)""").find(url)
        if (gl != null) {
            val slug = gl.groupValues[1].removeSuffix(".git").removeSuffix("/")
            val repo = slug.substringAfterLast('/')
            val owner = slug.substringBefore('/')
            return@runCatching AppEntry(
                id = "track_gl_${slug.replace('/', '_')}".lowercase(),
                name = repo.replace("-", " ").replace("_", " ").replaceFirstChar { it.uppercase() },
                description = "Repositório GitLab rastreado manualmente.",
                repoUrl = "https://gitlab.com/$slug",
                author = owner,
                category = "Rastreados",
                source = "GitLab (rastreado)",
            )
        }

        val cb = Regex("""codeberg\.org/([^/\s]+)/([^/\s#?]+)""").find(url)
        if (cb != null) {
            val owner = cb.groupValues[1]
            val repo = cb.groupValues[2].removeSuffix(".git")
            return@runCatching AppEntry(
                id = "track_cb_${owner}_$repo".lowercase(),
                name = repo.replace("-", " ").replace("_", " ").replaceFirstChar { it.uppercase() },
                description = "Repositório Codeberg rastreado manualmente.",
                repoUrl = "https://codeberg.org/$owner/$repo",
                author = owner,
                category = "Rastreados",
                source = "Codeberg (rastreado)",
            )
        }

        if (url.endsWith(".apk", ignoreCase = true)) {
            val file = url.substringAfterLast('/').removeSuffix(".apk")
            return@runCatching AppEntry(
                id = "track_apk_${url.hashCode()}",
                name = file.ifBlank { "APK direto" },
                description = "Link direto de APK adicionado manualmente.",
                downloadUrl = url,
                repoUrl = url,
                author = "Link direto",
                category = "Rastreados",
                source = "APK direto",
            )
        }

        throw IllegalArgumentException("Use um link do GitHub, GitLab, Codeberg ou link direto .apk.")
    }
}

class TrackedReposStore(context: Context) {
    private val prefs = context.getSharedPreferences("wzyplay_tracked", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun getAll(): List<AppEntry> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AppEntry>>(raw) }.getOrDefault(emptyList())
    }

    fun add(entry: AppEntry): List<AppEntry> {
        val updated = (listOf(entry) + getAll().filterNot { it.id == entry.id })
        prefs.edit().putString(KEY_ITEMS, json.encodeToString(updated)).apply()
        return updated
    }

    fun remove(id: String): List<AppEntry> {
        val updated = getAll().filterNot { it.id == id }
        prefs.edit().putString(KEY_ITEMS, json.encodeToString(updated)).apply()
        return updated
    }

    private companion object {
        const val KEY_ITEMS = "tracked_entries"
    }
}
