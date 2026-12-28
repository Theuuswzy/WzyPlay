package com.wzyplay.store.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class SilentInstallMode(val label: String) {
    STANDARD("Instalador padrão"),
    ROOT("Root autorizado"),
    SHIZUKU("Shizuku instalado (instalação ainda não integrada)"),
}

/**
 * Instalação privilegiada é tentada somente quando o comando su comprova UID 0.
 * Shizuku é identificado apenas como instalado; sua API de instalação ainda não
 * está integrada, portanto o fluxo padrão do Android permanece como fallback.
 */
object SilentInstallBridge {

    fun isShizukuInstalled(context: android.content.Context): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    }.getOrDefault(false)

    fun hasRootBinary(): Boolean = runCatching {
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val error = process.errorStream.bufferedReader().use { it.readText() }
        process.waitFor() == 0 && output.contains("uid=0") && error.isBlank()
    }.getOrDefault(false)

    fun detectMode(context: android.content.Context): SilentInstallMode = when {
        hasRootBinary() -> SilentInstallMode.ROOT
        isShizukuInstalled(context) -> SilentInstallMode.SHIZUKU
        else -> SilentInstallMode.STANDARD
    }

    suspend fun trySilentInstallApk(apkFile: File): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!apkFile.exists()) error("Arquivo APK não encontrado.")
                if (!hasRootBinary()) error("Root não está autorizado para o WzyPlay.")
                val command = "pm install -r -d ${shellQuote(apkFile.absolutePath)}"
                val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
                val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
                val errorOutput = process.errorStream.bufferedReader().use { it.readText() }.trim()
                val exitCode = process.waitFor()
                if (exitCode == 0 && output.contains("Success", ignoreCase = true)) {
                    "Instalado silenciosamente!"
                } else {
                    error(errorOutput.ifBlank { output.ifBlank { "O instalador privilegiado não confirmou a instalação." } })
                }
            }
        }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
