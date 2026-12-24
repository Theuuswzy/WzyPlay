package com.wzyplay.store.platform

import android.content.Context
import java.io.File

data class SweepResult(
    val filesRemoved: Int,
    val bytesFreed: Long,
)

object CacheSweep {

    private fun downloadsDir(context: Context): File = File(context.cacheDir, "downloads")

    fun getDownloadsBytes(context: Context): Long {
        val dir = downloadsDir(context)
        if (!dir.exists()) return 0L
        return dir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }

    fun getDownloadsCount(context: Context): Int {
        val dir = downloadsDir(context)
        if (!dir.exists()) return 0
        return dir.listFiles()?.count { it.isFile } ?: 0
    }

    fun cleanDownloadedApks(context: Context): SweepResult {
        val dir = downloadsDir(context)
        if (!dir.exists()) return SweepResult(0, 0L)
        var removed = 0
        var freed = 0L
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                val size = file.length()
                if (file.delete()) {
                    removed++
                    freed += size
                }
            }
        }
        return SweepResult(removed, freed)
    }

    fun clearDownloads(context: Context): Long = cleanDownloadedApks(context).bytesFreed
}
