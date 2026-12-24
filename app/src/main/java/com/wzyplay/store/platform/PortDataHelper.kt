package com.wzyplay.store.platform

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

data class PortPackResult(
    val filesExtracted: Int,
    val bytesWritten: Long,
    val destinationPath: String,
)

/**
 * Assistente de instalação de pacotes de dados (.zip / .obb / arquivos de jogo)
 * para a seção Ports & Jogos do WzyPlay.
 */
object PortDataHelper {

    fun isPortOrGame(category: String, name: String): Boolean {
        val c = category.lowercase()
        val n = name.lowercase()
        return c.contains("port") || c.contains("jogo") || c.contains("game") ||
            n.contains("openmw") || n.contains("devilution") || n.contains("scummvm") ||
            n.contains("dolphin") || n.contains("ppsspp") || n.contains("retroarch") ||
            n.contains("vcmi") || n.contains("julius") || n.contains("augustus") ||
            n.contains("corsixth") || n.contains("openxcom")
    }

    fun getTargetFolder(context: Context, gameName: String, packageName: String): File {
        val safeName = gameName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(36).ifBlank { "Port" }
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val preferred = File(docsDir, "WzyPlayPorts/$safeName")
        return if (preferred.exists() || preferred.mkdirs()) {
            preferred
        } else {
            val fallback = File(context.getExternalFilesDir(null) ?: context.filesDir, "Ports/$safeName")
            fallback.mkdirs()
            fallback
        }
    }

    fun getDataHint(gameName: String, packageName: String): String {
        val n = gameName.lowercase()
        return when {
            n.contains("devilution") -> "Copie o arquivo DIABDAT.MPQ (ou .zip com os dados) e aponte a pasta no DevilutionX."
            n.contains("openmw") -> "Selecione o .zip com a pasta Data Files do Morrowind para extrair pronto para o OpenMW."
            n.contains("openrct") -> "Selecione o .zip com os arquivos de dados originais do RollerCoaster Tycoon 2."
            n.contains("vcmi") -> "Selecione o .zip com as pastas Data/Maps/Mp3 do Heroes III para importar no VCMI."
            n.contains("julius") || n.contains("augustus") -> "Selecione o .zip com os arquivos originais do Caesar III."
            n.contains("scummvm") -> "Extraia a pasta do jogo clássico em .zip e adicione-a direto no ScummVM."
            n.contains("ppsspp") || n.contains("dolphin") || n.contains("flycast") || n.contains("duckstation") || n.contains("melonds") || n.contains("retroarch") || n.contains("lemuroid") ->
                "Selecione um .zip de backup/BIOS ou pacote de dados para extrair na pasta WzyPlayPorts."
            else -> "Selecione um pacote .zip ou .obb de dados para extrair automaticamente na pasta do jogo ($packageName)."
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx).orEmpty()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "dados_port.bin"
    }

    suspend fun importDataPack(
        context: Context,
        uri: Uri,
        gameName: String,
        packageName: String,
    ): Result<PortPackResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = resolveDisplayName(context, uri)
            val destDir = getTargetFolder(context, gameName, packageName)
            val canonicalDest = destDir.canonicalPath
            var count = 0
            var totalBytes = 0L

            if (fileName.endsWith(".zip", ignoreCase = true)) {
                context.contentResolver.openInputStream(uri)?.use { raw ->
                    ZipInputStream(raw.buffered()).use { zis ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val entry = zis.nextEntry ?: break
                            val outFile = File(destDir, entry.name)
                            if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                                zis.closeEntry()
                                continue
                            }
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                FileOutputStream(outFile).use { fos ->
                                    while (true) {
                                        val r = zis.read(buf)
                                        if (r <= 0) break
                                        fos.write(buf, 0, r)
                                        totalBytes += r
                                    }
                                }
                                count++
                            }
                            zis.closeEntry()
                        }
                    }
                } ?: error("Não foi possível abrir o arquivo selecionado.")
            } else {
                val outFile = File(destDir, fileName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output ->
                        totalBytes = input.copyTo(output)
                        count = 1
                    }
                } ?: error("Não foi possível ler o arquivo selecionado.")
            }

            PortPackResult(
                filesExtracted = count,
                bytesWritten = totalBytes,
                destinationPath = destDir.absolutePath,
            )
        }
    }
}
