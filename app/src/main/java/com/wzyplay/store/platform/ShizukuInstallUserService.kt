package com.wzyplay.store.platform

import android.os.ParcelFileDescriptor
import androidx.annotation.Keep

/**
 * Shizuku user service. The Binder process runs with the privileges granted by
 * Shizuku (normally shell UID, or root when backed by Sui).
 */
@Keep
class ShizukuInstallUserService : IShizukuInstallService.Stub() {

    override fun destroy() {
        kotlin.system.exitProcess(0)
    }

    override fun installApk(apk: ParcelFileDescriptor, sizeBytes: Long): String {
        if (sizeBytes <= 0L) return "FAILURE: arquivo APK vazio ou inválido"

        return try {
            val process = ProcessBuilder("sh", "-c", "pm install -r -S $sizeBytes").start()
            ParcelFileDescriptor.AutoCloseInputStream(apk).use { input ->
                process.outputStream.use { output -> input.copyTo(output) }
            }

            val stdout = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val stderr = process.errorStream.bufferedReader().use { it.readText() }.trim()
            val exitCode = process.waitFor()
            val message = listOf(stdout, stderr).filter { it.isNotBlank() }.joinToString("\n")
            if (exitCode == 0 && stdout.contains("Success", ignoreCase = true)) {
                "SUCCESS: $message"
            } else {
                "FAILURE: " + message.ifBlank { "pm install terminou com código $exitCode" }
            }
        } catch (error: Throwable) {
            "FAILURE: ${error.message ?: error.javaClass.simpleName}"
        }
    }
}
