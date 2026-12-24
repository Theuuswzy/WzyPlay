package com.wzyplay.store.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class RemoteApkProbeResult(
    val sizeBytes: Long,
    val supportsRange: Boolean,
    val hasAndroidManifest: Boolean,
)

/**
 * Lightweight HTTP Range probe that checks an APK's ZIP End-Of-Central-Directory (last 64 KB)
 * without downloading the full binary.
 */
object RangeApkProbe {

    suspend fun probe(client: OkHttpClient, url: String): Result<RemoteApkProbeResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val headReq = Request.Builder()
                    .url(url)
                    .head()
                    .header("User-Agent", "WzyPlay/1.1")
                    .build()
                val totalSize = client.newCall(headReq).execute().use { resp ->
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                }

                val tailReq = Request.Builder()
                    .url(url)
                    .header("User-Agent", "WzyPlay/1.1")
                    .header("Range", "bytes=-65536")
                    .build()
                client.newCall(tailReq).execute().use { resp ->
                    val supportsRange = resp.code == 206
                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                    val hasEocd = findEocdSignature(bytes)
                    val hasManifestHint = bytes.toString(Charsets.ISO_8859_1).contains("AndroidManifest.xml")
                    RemoteApkProbeResult(
                        sizeBytes = totalSize,
                        supportsRange = supportsRange,
                        hasAndroidManifest = hasEocd && hasManifestHint,
                    )
                }
            }
        }

    private fun findEocdSignature(data: ByteArray): Boolean {
        if (data.size < 22) return false
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        for (i in data.size - 22 downTo 0) {
            if (buf.getInt(i) == 0x06054b50) return true
        }
        return false
    }
}
