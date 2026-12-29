package com.wzyplay.store.platform

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

data class DownloadedApk(
    val file: File,
    val sha256: String,
    val sizeBytes: Long,
)

object ApkInstaller {

    fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    suspend fun downloadApk(
        context: Context,
        client: OkHttpClient,
        url: String,
        fileName: String,
        wifiOnly: Boolean = false,
        onProgress: (Float) -> Unit,
    ): Result<DownloadedApk> = withContext(Dispatchers.IO) {
        runCatching {
            if (wifiOnly && !isOnWifi(context)) {
                throw IllegalStateException("Download bloqueado: o modo 'Somente Wi-Fi' está ligado nas configurações.")
            }
            val dir = File(context.cacheDir, "downloads").apply { mkdirs() }
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(dir, safeName)
            val part = File(dir, "$safeName.part")

            val existingBytes = if (part.exists()) part.length() else 0L
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", "WzyPlay/2.0")
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful && res.code != 206) {
                    if (res.code == 416) part.delete()
                    throw IllegalStateException("Falha no download (HTTP ${res.code}).")
                }

                val body = res.body ?: throw IllegalStateException("O servidor retornou uma resposta sem conteúdo.")
                val contentRange = res.header("Content-Range")
                val rangeStart = contentRange
                    ?.let { Regex("^bytes (\\d+)-\\d+/(?:\\d+|\\*)$", RegexOption.IGNORE_CASE).find(it) }
                    ?.groupValues?.getOrNull(1)?.toLongOrNull()
                val resumed = res.code == 206 && existingBytes > 0L
                if (res.code == 206) {
                    val expectedStart = if (existingBytes > 0L) existingBytes else 0L
                    check(rangeStart == expectedStart) {
                        "O servidor retornou um intervalo de bytes inesperado; o download parcial foi preservado."
                    }
                }

                val contentLen = body.contentLength()
                val rangeTotal = contentRange
                    ?.substringAfterLast('/', "")
                    ?.toLongOrNull()
                val total = rangeTotal ?: if (resumed && contentLen > 0L) existingBytes + contentLen else contentLen
                var downloaded = if (resumed) existingBytes else 0L

                val mode = if (resumed) "rw" else "rw"
                RandomAccessFile(part, mode).use { raf ->
                    if (resumed) {
                        raf.seek(existingBytes)
                    } else {
                        raf.setLength(0L)
                    }
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            raf.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }

                if (total > 0L && downloaded != total) {
                    throw IllegalStateException(
                        "Download incompleto: recebidos $downloaded de $total bytes. O arquivo parcial foi preservado.",
                    )
                }
                if (target.exists() && !target.delete()) {
                    throw IllegalStateException("Não foi possível substituir o arquivo anterior.")
                }
                check(part.renameTo(target)) { "Não foi possível finalizar o arquivo baixado." }

                val digest = MessageDigest.getInstance("SHA-256")
                target.inputStream().use { input ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        digest.update(buffer, 0, read)
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                DownloadedApk(file = target, sha256 = hash, sizeBytes = target.length())
            }
        }
    }

    fun launchInstall(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Tamanho variável"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) "%.1f MB".format(mb) else "${bytes / 1024} KB"
    }
}
