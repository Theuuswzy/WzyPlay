package com.wzyplay.store.platform

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File

enum class SilentInstallMode(val label: String) {
    STANDARD("Instalador padrão"),
    ROOT("Root (silencioso)"),
    SHIZUKU("Shizuku detectado"),
}

/**
 * Instalação silenciosa opcional via Root ou Shizuku/Sui.
 * Sem privilégio autorizado, o app deve sempre recorrer ao instalador Android.
 */
object SilentInstallBridge {
    private const val SHIZUKU_REQUEST_CODE = 7314

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    }.getOrDefault(false)

    fun isShizukuRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasShizukuPermission(): Boolean = runCatching {
        isShizukuRunning() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestShizukuPermission(): Boolean = runCatching {
        if (!isShizukuRunning()) return@runCatching false
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) return@runCatching true
        Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
        false
    }.getOrDefault(false)

    fun canAttemptSilentInstall(context: Context): Boolean =
        hasRootBinary() || (isShizukuInstalled(context) && hasShizukuPermission())

    fun hasRootBinary(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/data/local/su")
        return paths.any { File(it).exists() }
    }

    fun detectMode(context: Context): SilentInstallMode = when {
        hasRootBinary() -> SilentInstallMode.ROOT
        isShizukuInstalled(context) -> SilentInstallMode.SHIZUKU
        else -> SilentInstallMode.STANDARD
    }

    suspend fun trySilentInstallApk(context: Context, apkFile: File): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!apkFile.exists()) error("Arquivo APK não encontrado.")
                if (hasRootBinary()) {
                    runRootInstall(apkFile)
                } else if (isShizukuInstalled(context) && hasShizukuPermission()) {
                    runShizukuInstall(apkFile)
                } else {
                    error("Autorize o WzyPlay no Shizuku ou configure Root para instalar em segundo plano.")
                }
            }
        }

    private fun runRootInstall(apkFile: File): String {
        val command = "pm install -r -d ${shellQuote(apkFile.absolutePath)}"
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
        return readInstallResult(process)
    }

    @Suppress("DEPRECATION")
    private fun runShizukuInstall(apkFile: File): String {
        if (!isShizukuRunning()) error("O serviço Shizuku não está iniciado.")
        if (!hasShizukuPermission()) error("O WzyPlay ainda não recebeu autorização do Shizuku.")
        val command = "pm install -r -d ${shellQuote(apkFile.absolutePath)}"
        val process = Shizuku.newProcess(arrayOf("sh", "-c", command), null, null)
        return readInstallResult(process)
    }

    private fun readInstallResult(process: Process): String {
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val errorOutput = process.errorStream.bufferedReader().use { it.readText() }.trim()
        val exitCode = process.waitFor()
        if (exitCode == 0 && output.contains("Success", ignoreCase = true)) {
            return "Instalado silenciosamente!"
        }
        error(errorOutput.ifBlank { output.ifBlank { "O instalador privilegiado não confirmou a instalação." } })
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
