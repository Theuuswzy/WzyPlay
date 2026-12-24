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

    fun isBundle(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".apks") || lower.endsWith(".apkm") || lower.endsWith(".xapk")
    }

    suspend fun installPackageOrBundle(context: Context, file: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (isBundle(file.name)) {
                    installBundleSession(context, file)
                } else {
                    runCatching { installSingleApkSession(context, file) }
                        .onFailure {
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
        installer.openSession(sessionId).use { session ->
            session.openWrite(apkFile.name, 0, apkFile.length()).use { out ->
                apkFile.inputStream().use { input ->
                    input.copyTo(out)
                }
                session.fsync(out)
            }
            session.commit(createStatusIntent(context, sessionId).intentSender)
        }
    }

    private fun installBundleSession(context: Context, bundleFile: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        val sessionId = installer.createSession(params)
        var written = 0

        installer.openSession(sessionId).use { session ->
            ZipFile(bundleFile).use { zip ->
                val apkEntries = zip.entries().asSequence()
                    .filter { !it.isDirectory && it.name.endsWith(".apk", ignoreCase = true) }
                    .toList()
                if (apkEntries.isEmpty()) {
                    throw IllegalStateException("Nenhum APK encontrado dentro do pacote ${bundleFile.name}.")
                }
                for (entry in apkEntries) {
                    val safeName = entry.name.substringAfterLast('/').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    session.openWrite(safeName, 0, entry.size.takeIf { it > 0 } ?: -1L).use { out ->
                        zip.getInputStream(entry).use { input ->
                            input.copyTo(out)
                        }
                        session.fsync(out)
                    }
                    written++
                }
            }
            if (written == 0) {
                session.abandon()
                throw IllegalStateException("Pacote vazio.")
            }
            session.commit(createStatusIntent(context, sessionId).intentSender)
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
