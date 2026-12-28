package com.wzyplay.store.platform

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class PendingDownload(
    val appId: String,
    val appName: String,
    val versionName: String,
    val url: String,
    val fileName: String,
    val wifiOnly: Boolean,
    val status: String = "Na fila",
    val progress: Float = 0f,
)

/** Small durable queue journal; payloads contain download metadata, never API credentials. */
internal class DownloadQueueStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("wzyplay_download_queue", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    fun all(): List<PendingDownload> =
        prefs.getString(KEY_QUEUE, null)?.let { raw ->
            runCatching { json.decodeFromString<List<PendingDownload>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()

    @Synchronized
    fun put(item: PendingDownload) {
        val updated = all().filterNot { it.appId == item.appId } + item
        check(prefs.edit().putString(KEY_QUEUE, json.encodeToString(updated)).commit()) {
            "Não foi possível salvar a fila de downloads."
        }
    }

    @Synchronized
    fun remove(appId: String) {
        val updated = all().filterNot { it.appId == appId }
        prefs.edit().putString(KEY_QUEUE, json.encodeToString(updated)).commit()
    }

    private companion object { const val KEY_QUEUE = "pending_downloads" }
}
