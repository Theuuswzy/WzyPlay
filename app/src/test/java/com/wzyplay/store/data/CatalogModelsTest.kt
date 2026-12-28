package com.wzyplay.store.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogModelsTest {
    @Test fun comparesNumericVersionsByComponent() {
        assertTrue(isNewerVersion("1.9.9", "1.10.0"))
        assertTrue(isNewerVersion("2.4", "2.4.1"))
        assertFalse(isNewerVersion("1.10.0", "1.9.9"))
        assertFalse(isNewerVersion("2.4.1", "2.4"))
    }

    @Test fun ignoresMissingAndNonVersionLabels() {
        assertFalse(isNewerVersion("", "2.0"))
        assertFalse(isNewerVersion("1.0", "latest"))
        assertFalse(isNewerVersion("1.0", "última"))
    }

    @Test fun normalizesAccentsForSearch() {
        assertTrue(normalizeSearch("Aplicação") == "aplicacao")
        assertTrue(normalizeSearch("  PRIVACIDADE ") == "privacidade")
    }

    @Test fun matchesApkAbiAgainstDeviceArchitectures() {
        assertTrue(isAbiCompatibleWithAbis("ARM64", listOf("arm64-v8a", "armeabi-v7a")))
        assertTrue(isAbiCompatibleWithAbis("ARMv7", listOf("armeabi-v7a")))
        assertTrue(isAbiCompatibleWithAbis("X86_64", listOf("x86_64")))
        assertTrue(isAbiCompatibleWithAbis("Universal", listOf("arm64-v8a")))
        assertFalse(isAbiCompatibleWithAbis("ARM64", listOf("armeabi-v7a")))
        assertFalse(isAbiCompatibleWithAbis("X86_64", listOf("arm64-v8a")))
        assertFalse(isAbiCompatibleWithAbis("unknown", listOf("arm64-v8a")))
    }

    @Test fun prioritizesCompatibleAbiThenUniversalThenFlavor() {
        val variants = listOf(
            ResolvedApk("1.0", "app-x86_64-release.apk", "https://example.com/x86_64.apk", 10L, "", "x86_64"),
            ResolvedApk("1.0", "app-universal-release.apk", "https://example.com/uni.apk", 10L, "", "Universal"),
            ResolvedApk("1.0", "app-arm64-v8a-debug.apk", "https://example.com/dbg.apk", 10L, "", "ARM64"),
            ResolvedApk("1.0", "app-arm64-v8a-release.apk", "https://example.com/arm64.apk", 10L, "", "ARM64"),
        )
        val sortedForArm64 = sortVariantsForAbis(variants, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("app-arm64-v8a-release.apk", sortedForArm64[0].fileName)
        assertEquals("app-arm64-v8a-debug.apk", sortedForArm64[1].fileName)
        assertEquals("app-universal-release.apk", sortedForArm64[2].fileName)
        assertEquals("app-x86_64-release.apk", sortedForArm64[3].fileName)

        val sortedForArmV7 = sortVariantsForAbis(variants, listOf("armeabi-v7a"))
        assertEquals("app-universal-release.apk", sortedForArmV7.first().fileName)
    }

    @Test fun validatesInstallableAndroidAssetsOnly() {
        assertTrue(isInstallablePackageAsset("app-release.apk"))
        assertTrue(isInstallablePackageAsset("bundle.apks"))
        assertTrue(isInstallablePackageAsset("game.xapk"))
        assertFalse(isInstallablePackageAsset("app-release.apk.sha256"))
        assertFalse(isInstallablePackageAsset("app-release.apk.sig"))
        assertFalse(isInstallablePackageAsset("source.zip"))
        assertFalse(isInstallablePackageAsset("setup.exe"))
    }

    @Test fun deduplicatesAndCapsDownloadHistory() {
        val first = DownloadRecord("app1", "App 1", "1.0", "app1.apk", "abc", 1_000L)
        val duplicate = DownloadRecord("app1", "App 1", "1.0", "app1.apk", "abc", 5_000L)
        val later = DownloadRecord("app1", "App 1", "1.1", "app1.apk", "def", 60_000L)
        val other = DownloadRecord("app2", "App 2", "2.0", "app2.apk", "xyz", 70_000L)

        assertTrue(isDuplicateDownloadRecord(listOf(first), duplicate))
        assertFalse(isDuplicateDownloadRecord(listOf(first), later))

        val merged = mergeDownloadHistory(listOf(first), later)
        assertEquals(1, merged.size)
        assertEquals("1.1", merged.first().versionName)

        val mergedTwo = mergeDownloadHistory(merged, other, limit = 1)
        assertEquals(1, mergedTwo.size)
        assertEquals("app2", mergedTwo.first().appId)
    }

}
