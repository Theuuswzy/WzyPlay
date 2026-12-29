package com.wzyplay.store.data

/**
 * Local-first recommendations. No telemetry or external profile is used:
 * signals come only from the catalog and the user's on-device favorites/installed apps.
 */
object SmartRecommendationEngine {

    fun recommend(
        apps: List<AppEntry>,
        favorites: Set<String>,
        installedPackages: Set<String>,
        limit: Int = 14,
    ): List<AppEntry> {
        if (limit <= 0 || apps.isEmpty()) return emptyList()

        fun appKey(app: AppEntry): String = app.id.ifBlank { app.name }.trim()
        fun categoryKey(app: AppEntry): String = app.category.trim().lowercase().ifBlank { "geral" }

        val favoriteCategories = apps
            .filter { appKey(it) in favorites }
            .groupingBy(::categoryKey)
            .eachCount()

        val installed = installedPackages.map { it.lowercase() }.toSet()
        val candidates = apps
            .filter { it.downloadUrl.isNotBlank() }
            .filterNot { appKey(it) in favorites }
            .filterNot { it.packageName.isNotBlank() && it.packageName.lowercase() in installed }
            .distinctBy { it.packageName.lowercase().ifBlank { appKey(it).lowercase() } }

        fun score(app: AppEntry): Int {
            val affinity = favoriteCategories[categoryKey(app)] ?: 0
            val popularity = (app.stars.coerceAtLeast(0) / 500).coerceAtMost(12)
            val downloads = (app.downloadCount.coerceAtLeast(0L) / 100_000L).toInt().coerceAtMost(12)
            return (affinity.coerceAtMost(3) * 48) +
                (if (app.featured) 24 else 0) +
                popularity +
                downloads +
                (if (app.description.isNotBlank()) 2 else 0) +
                (if (app.source.isNotBlank()) 2 else 0)
        }

        val remaining = candidates.toMutableList()
        val selected = mutableListOf<AppEntry>()
        val categorySelections = mutableMapOf<String, Int>()

        while (remaining.isNotEmpty() && selected.size < limit) {
            val next = remaining.maxWithOrNull(
                compareBy<AppEntry> { app ->
                    score(app) - ((categorySelections[categoryKey(app)] ?: 0) * 18)
                }.thenByDescending { it.name.lowercase() }
            ) ?: break
            selected += next
            remaining.remove(next)
            val key = categoryKey(next)
            categorySelections[key] = (categorySelections[key] ?: 0) + 1
        }

        return selected
    }
}
