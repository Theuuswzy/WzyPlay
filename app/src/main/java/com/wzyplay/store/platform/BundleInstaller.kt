package com.wzyplay.store.platform

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            if (confirmIntent != null) {
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirmIntent) }
            }
        }
    }
}

object BundleInstaller {
    private const val MAX_APK_ENTRIES = 100
    private const val MAX_UNCOMPRESSED_BYTES = 1_500_000_000L

    fun isBundle(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".apks") || lower.endsWith(".apkm") || lower.endsWith(".xapk")
    }

    suspend fun installPackageOrBundle(context: Context, file: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(file.isFile && file.length() > 0L) {
                    "O arquivo do pacote não existe ou está vazio."
                }
                if (isBundle(file.name)) {
                    installBundleSession(context, file)
                } else {
                    require(file.extension.equals("apk", ignoreCase = true)) {
                        "Formato não suportado para instalação: .\${file.extension}"
                    }
                    try {
                        installSingleApkSession(context, file)
                    } catch (error: Exception) {
                        withContext(Dispatchers.Main) {
                            ApkInstaller.launchInstall(context, file)
                        }
                    }
                }
                Unit
            }
        }

    private fun installSingleApkSession(context: Context, apkFile: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setSize(apkFile.length())
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite(apkFile.name, 0, apkFile.length()).use { out ->
                    apkFile.inputStream().use { input -> input.copyTo(out) }
                    session.fsync(out)
                }
                session.commit(createStatusIntent(context, sessionId).intentSender)
            }
        } catch (error: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            throw error
        }
    }

    private fun installBundleSession(context: Context, bundleFile: File) {
        val apkEntries = ZipFile(bundleFile).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                .toList()
            require(entries.isNotEmpty()) {
                "Nenhum APK encontrado dentro do pacote \${bundleFile.name}."
            }
            require(entries.size <= MAX_APK_ENTRIES) {
                "O pacote contém APKs demais (\${entries.size})."
            }

            val names = entries.map { entry ->
                entry.name.substringAfterLast('/')
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            }
            require(names.distinct().size == names.size) {
                "O pacote contém nomes de APK duplicados."
            }

            val declaredTotal = entries.sumOf { it.size.coerceAtLeast(0L) }
            require(declaredTotal <= MAX_UNCOMPRESSED_BYTES) {
                "O conteúdo descompactado excede o limite permitido."
            }
            entries
        }

        val installer = context.packageManager.packageInstaller
        val sessionId = installer.createSession(
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL),
        )
        try {
            installer.openSession(sessionId).use { session ->
                ZipFile(bundleFile).use { zip ->
                    var actualTotal = 0L
                    for (entry in apkEntries) {
                        val safeName = entry.name.substringAfterLast('/')
                            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        session.openWrite(safeName, 0, entry.size.takeIf { it > 0L } ?: -1L).use { out ->
                            zip.getInputStream(entry).use { input ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    actualTotal += read
                                    require(actualTotal <= MAX_UNCOMPRESSED_BYTES) {
                                        "O pacote excedeu o limite de extração permitido."
                                    }
                                    out.write(buffer, 0, read)
                                }
                            }
                            session.fsync(out)
                        }
                    }
                }
                session.commit(createStatusIntent(context, sessionId).intentSender)
            }
        } catch (error: Exception) {
            runCatching { installer.abandonSession(sessionId) }
            throw error
        }
    }

    private fun createStatusIntent(context: Context, sessionId: Int): PendingIntent {
        val intent = Intent(context, InstallStatusReceiver::class.java)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, sessionId, intent, flags)
    }
}
