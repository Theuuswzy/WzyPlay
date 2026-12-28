package com.wzyplay.store.platform

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.concurrent.thread

enum class SilentInstallMode(val label: String) {
    STANDARD("Instalador padrão"),
    ROOT("Root autorizado"),
    SHIZUKU("Shizuku autorizado"),
    SHIZUKU_PENDING("Shizuku aguardando autorização"),
}

/**
 * Instalação privilegiada usa Root quando UID 0 está realmente autorizado;
 * caso contrário, usa um UserService do Shizuku com permissão concedida.
 */
object SilentInstallBridge {
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val SHIZUKU_PERMISSION_REQUEST_CODE = 7301

    fun isShizukuInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun isShizukuBinderAvailable(): Boolean = runCatching {
        Shizuku.pingBinder()
    }.getOrDefault(false)

    fun hasShizukuPermission(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun canUseShizuku(context: Context): Boolean =
        isShizukuInstalled(context) && isShizukuBinderAvailable() && hasShizukuPermission()

    fun requestShizukuPermission(): Result<Unit> = runCatching {
        check(isShizukuBinderAvailable()) {
            "Abra o Shizuku e inicie o serviço antes de autorizar o WzyPlay."
        }
        if (!hasShizukuPermission()) Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
    }

    private const val ROOT_CACHE_MS = 60_000L
    @Volatile private var rootCheckedAt = 0L
    @Volatile private var rootCached = false

    /**
     * Spawns `su`, which blocks. Never call from the main thread; prefer [detectModeAsync] or
     * [canInstallSilently]. The result is cached briefly to avoid repeated su prompts.
     */
    fun hasRootBinary(): Boolean {
        val now = System.currentTimeMillis()
        if (now - rootCheckedAt < ROOT_CACHE_MS) return rootCached
        val granted = runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.errorStream.bufferedReader().use { it.readText() }
            process.waitFor() == 0 && Regex("uid=0(?:\\D|$)").containsMatchIn(output)
        }.getOrDefault(false)
        rootCached = granted
        rootCheckedAt = now
        return granted
    }

    suspend fun detectModeAsync(context: Context): SilentInstallMode =
        withContext(Dispatchers.IO) { detectMode(context) }

    /** True when Root is authorized or Shizuku is connected and authorized. Safe to call from any thread context. */
    suspend fun canInstallSilently(context: Context): Boolean =
        withContext(Dispatchers.IO) { hasRootBinary() || canUseShizuku(context) }

    fun detectMode(context: Context): SilentInstallMode = when {
        hasRootBinary() -> SilentInstallMode.ROOT
        canUseShizuku(context) -> SilentInstallMode.SHIZUKU
        isShizukuInstalled(context) -> SilentInstallMode.SHIZUKU_PENDING
        else -> SilentInstallMode.STANDARD
    }

    suspend fun trySilentInstallApk(context: Context, apkFile: File): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(apkFile.isFile && apkFile.canRead()) { "Arquivo APK não encontrado ou sem permissão de leitura." }
                require(apkFile.length() > 0L) { "O arquivo APK está vazio." }

                if (hasRootBinary()) {
                    installWithRoot(apkFile)
                } else {
                    installWithShizuku(context, apkFile)
                }
            }
        }

    private fun installWithRoot(apkFile: File): String {
        val command = "pm install -r -d ${shellQuote(apkFile.absolutePath)}"
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val errorOutput = process.errorStream.bufferedReader().use { it.readText() }.trim()
        val exitCode = process.waitFor()
        if (exitCode == 0 && output.contains("Success", ignoreCase = true)) {
            return "Instalado silenciosamente via Root."
        }
        error(errorOutput.ifBlank { output.ifBlank { "O instalador Root não confirmou a instalação." } })
    }

    private suspend fun installWithShizuku(context: Context, apkFile: File): String =
        suspendCancellableCoroutine { continuation ->
            if (!isShizukuInstalled(context)) {
                continuation.resumeWith(Result.failure(IllegalStateException("Shizuku não está instalado.")))
                return@suspendCancellableCoroutine
            }
            if (!isShizukuBinderAvailable()) {
                continuation.resumeWith(Result.failure(IllegalStateException("Abra o Shizuku e inicie o serviço.")))
                return@suspendCancellableCoroutine
            }
            if (!hasShizukuPermission()) {
                continuation.resumeWith(Result.failure(IllegalStateException("Autorize o WzyPlay no Shizuku nas configurações.")))
                return@suspendCancellableCoroutine
            }

            val args = Shizuku.UserServiceArgs(
                ComponentName(context, ShizukuInstallUserService::class.java)
            )
                .daemon(false)
                .processNameSuffix("apk_install")
                .debuggable(false)
                .version(com.wzyplay.store.BuildConfig.VERSION_CODE)

            lateinit var connection: android.content.ServiceConnection
            fun unbind() {
                runCatching { Shizuku.unbindUserService(args, connection, true) }
            }

            connection = object : android.content.ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    if (!continuation.isActive) {
                        unbind()
                        return
                    }
                    thread(name = "WzyPlay-ShizukuInstall") {
                        val result = runCatching {
                            val service = IShizukuInstallService.Stub.asInterface(binder)
                                ?: error("Serviço de instalação Shizuku indisponível.")
                            val response = ParcelFileDescriptor.open(apkFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                                service.installApk(descriptor, apkFile.length())
                            }
                            if (!response.startsWith("SUCCESS:")) {
                                error(response.removePrefix("FAILURE:").trim().ifBlank { "Falha na instalação via Shizuku." })
                            }
                            "Instalado silenciosamente via Shizuku."
                        }
                        unbind()
                        if (continuation.isActive) continuation.resumeWith(result)
                    }
                }

                override fun onServiceDisconnected(name: ComponentName) {
                    unbind()
                    if (continuation.isActive) {
                        continuation.resumeWith(Result.failure(IllegalStateException("A conexão com o serviço Shizuku foi encerrada.")))
                    }
                }
            }

            continuation.invokeOnCancellation { unbind() }
            runCatching { Shizuku.bindUserService(args, connection) }
                .onFailure {
                    unbind()
                    if (continuation.isActive) continuation.resumeWith(Result.failure(it))
                }
        }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"
}
