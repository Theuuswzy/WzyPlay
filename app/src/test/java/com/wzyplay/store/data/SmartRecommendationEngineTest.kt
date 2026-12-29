package com.wzyplay.store.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartRecommendationEngineTest {

    private fun app(
        id: String,
        category: String,
        packageName: String = "com.example.$id",
        featured: Boolean = false,
        stars: Int = 0,
        url: String = "https://example.org/$id.apk",
    ) = AppEntry(
        id = id,
        name = id,
        category = category,
        packageName = packageName,
        featured = featured,
        stars = stars,
        downloadUrl = url,
        description = "Aplicativo de teste",
        source = "Projeto oficial",
    )

    @Test fun prioritizesCategoriesAlreadyFavorited() {
        val apps = listOf(
            app("fav-browser", "Internet"),
            app("new-browser", "Internet"),
            app("new-game", "Jogos", featured = true, stars = 8_000),
        )

        val result = SmartRecommendationEngine.recommend(
            apps = apps,
            favorites = setOf("fav-browser"),
            installedPackages = emptySet(),
            limit = 2,
        )

        assertEquals(listOf("new-browser", "new-game"), result.map { it.id })
    }

    @Test fun excludesInstalledFavoritedAndUnavailableApps() {
        val apps = listOf(
            app("installed", "Internet"),
            app("favorite", "Internet"),
            app("no-download", "Internet", url = ""),
            app("available", "Utilitários"),
        )

        val result = SmartRecommendationEngine.recommend(
            apps = apps,
            favorites = setOf("favorite"),
            installedPackages = setOf("com.example.installed"),
        )

        assertEquals(listOf("available"), result.map { it.id })
    }

    @Test fun removesDuplicatePackagesAndBalancesCategories() {
        val apps = listOf(
            app("browser-a", "Internet", packageName = "com.example.browser", featured = true),
            app("browser-b", "Internet", packageName = "com.example.browser", featured = true),
            app("browser-c", "Internet", featured = true),
            app("tool-a", "Utilitários", featured = true),
            app("reader-a", "Leitura", featured = true),
        )

        val result = SmartRecommendationEngine.recommend(
            apps = apps,
            favorites = emptySet(),
            installedPackages = emptySet(),
            limit = 3,
        )

        assertEquals(3, result.size)
        assertEquals(3, result.map { it.packageName }.distinct().size)
        assertTrue(result.map { it.category }.distinct().size >= 2)
    }

    @Test fun returnsEmptyForZeroLimit() {
        assertTrue(
            SmartRecommendationEngine.recommend(
                apps = listOf(app("one", "Internet")),
                favorites = emptySet(),
                installedPackages = emptySet(),
                limit = 0,
            ).isEmpty()
        )
    }
}
