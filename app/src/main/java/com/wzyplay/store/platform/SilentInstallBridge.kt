package com.wzyplay.store.platform

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class SilentInstallMode(val label: String) {
    STANDARD("Instalador padrão"),
    ROOT("Root (silencioso)"),
    SHIZUKU("Shizuku instalado (não integrado)"),
}

/**
 * Ponte para instalação silenciosa via Root (su) ou detecção de Shizuku,
 * com fallback seguro e automático para o PackageInstaller padrão do Android.
 */
object SilentInstallBridge {

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
        true
    }.getOrDefault(false)

    fun hasRootBinary(): Boolean {
        val paths = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/data/local/su")
        return paths.any { File(it).exists() }
    }

    fun detectMode(context: Context): SilentInstallMode = when {
        hasRootBinary() -> SilentInstallMode.ROOT
        isShizukuInstalled(context) -> SilentInstallMode.SHIZUKU
        else -> SilentInstallMode.STANDARD
    }

    /**
     * Tenta instalar silenciosamente via Root (`pm install -r`) quando o usuário habilitou
     * o modo silencioso. Se não tiver permissão ou falhar, retorna falha para o app abrir
     * o instalador padrão automaticamente.
     */
    suspend fun trySilentInstallApk(apkFile: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!apkFile.exists()) error("Arquivo APK não encontrado.")
            val cmd = arrayOf("su", "-c", "pm install -r -d \"${apkFile.absolutePath}\"")
            val proc = Runtime.getRuntime().exec(cmd)
            val output = proc.inputStream.bufferedReader().readText().trim()
            val err = proc.errorStream.bufferedReader().readText().trim()
            val exit = proc.waitFor()
            if (exit == 0 && output.contains("Success", ignoreCase = true)) {
                "Instalado silenciosamente!"
            } else {
                error(err.ifBlank { output.ifBlank { "Sem permissão silenciosa." } })
            }
        }
    }
}
