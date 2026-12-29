package com.wzyplay.store.platform

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

data class ApkInspectionReport(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val abis: List<String>,
    val permissions: List<String>,
    val sensitivePermissions: List<String>,
    val certSha256: String,
    val signatureMatchesInstalled: Boolean?,
) {
    /**
     * Local static-analysis signal only. Sensitive permissions are not proof of malware,
     * and an APK without findings is not guaranteed safe.
     */
    val securityLabel: String
        get() = when {
            signatureMatchesInstalled == false -> "Assinatura divergente"
            sensitivePermissions.isNotEmpty() -> "Requer revisão"
            else -> "Sem alertas locais"
        }

    val securityExplanation: String
        get() = when {
            signatureMatchesInstalled == false ->
                "A assinatura difere da versão instalada. O Android pode impedir a atualização."
            sensitivePermissions.isNotEmpty() ->
                "${sensitivePermissions.size} permissões sensíveis encontradas. Confira se fazem sentido para o aplicativo."
            else ->
                "Nenhuma permissão da lista de atenção foi encontrada. Isso não substitui uma análise antivírus."
        }
}

object ApkInspector {

    private val sensitiveKeywords = listOf(
        "CAMERA",
        "RECORD_AUDIO",
        "ACCESS_FINE_LOCATION",
        "ACCESS_COARSE_LOCATION",
        "ACCESS_BACKGROUND_LOCATION",
        "READ_CONTACTS",
        "WRITE_CONTACTS",
        "READ_SMS",
        "SEND_SMS",
        "CALL_PHONE",
        "READ_CALL_LOG",
        "READ_EXTERNAL_STORAGE",
        "WRITE_EXTERNAL_STORAGE",
        "MANAGE_EXTERNAL_STORAGE",
        "REQUEST_INSTALL_PACKAGES",
        "SYSTEM_ALERT_WINDOW",
        "BIND_ACCESSIBILITY_SERVICE",
        "QUERY_ALL_PACKAGES",
    )

    suspend fun inspect(context: Context, apkFile: File): Result<ApkInspectionReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val flags = PackageManager.GET_PERMISSIONS or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        PackageManager.GET_SIGNING_CERTIFICATES
                    } else {
                        @Suppress("DEPRECATION")
                        PackageManager.GET_SIGNATURES
                    }

                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
                } ?: throw IllegalStateException("Não foi possível ler os metadados deste APK.")

                val pkg = info.packageName.orEmpty()
                val verName = info.versionName.orEmpty()
                val verCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toLong()
                }
                val appInfo = info.applicationInfo
                val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo?.minSdkVersion ?: 0 else 0
                val targetSdk = appInfo?.targetSdkVersion ?: 0

                val perms = info.requestedPermissions?.toList().orEmpty()
                val sensitive = perms.filter { p -> sensitiveKeywords.any { p.endsWith(it) } }

                val abis = runCatching {
                    ZipFile(apkFile).use { zip ->
                        zip.entries().asSequence()
                            .map { it.name }
                            .filter { it.startsWith("lib/") && it.endsWith(".so") }
                            .mapNotNull { it.split('/').getOrNull(1) }
                            .distinct()
                            .sorted()
                            .toList()
                    }
                }.getOrDefault(emptyList())

                val apkCert = extractCertSha256(info)
                val sigMatch = if (pkg.isNotBlank() && apkCert.isNotBlank()) {
                    runCatching {
                        val instInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getPackageInfo(
                                pkg,
                                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getPackageInfo(pkg, flags)
                        }
                        val instCert = extractCertSha256(instInfo)
                        if (instCert.isBlank()) null else instCert.equals(apkCert, ignoreCase = true)
                    }.getOrNull()
                } else {
                    null
                }

                ApkInspectionReport(
                    packageName = pkg,
                    versionName = verName,
                    versionCode = verCode,
                    minSdk = minSdk,
                    targetSdk = targetSdk,
                    abis = if (abis.isEmpty()) listOf("Universal (Java/Kotlin)") else abis,
                    permissions = perms,
                    sensitivePermissions = sensitive,
                    certSha256 = apkCert,
                    signatureMatchesInstalled = sigMatch,
                )
            }
        }

    private fun extractCertSha256(info: android.content.pm.PackageInfo): String {
        val rawBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return ""
            val sig = if (signing.hasMultipleSigners()) {
                signing.apkContentsSigners.firstOrNull()
            } else {
                signing.signingCertificateHistory.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return ""

        val digest = MessageDigest.getInstance("SHA-256").digest(rawBytes)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
