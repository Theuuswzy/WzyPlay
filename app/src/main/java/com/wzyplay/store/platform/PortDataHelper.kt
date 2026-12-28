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

data class PortPackResult(val filesExtracted: Int, val bytesWritten: Long, val destinationPath: String)

/** Imports game data packs with Zip Slip and decompression-bomb protections. */
object PortDataHelper {
    private const val MAX_ARCHIVE_ENTRIES = 5_000
    private const val MAX_ENTRY_BYTES = 256L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 1024L * 1024L * 1024L
    private const val BUFFER_SIZE = 16 * 1024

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
        val preferred = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            "WzyPlayPorts/$safeName",
        )
        return if ((preferred.exists() && preferred.isDirectory) || preferred.mkdirs()) preferred else {
            File(context.getExternalFilesDir(null) ?: context.filesDir, "Ports/$safeName").apply {
                check((exists() && isDirectory) || mkdirs()) { "Não foi possível criar a pasta de destino." }
            }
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
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) return cursor.getString(index).orEmpty()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "dados_port.bin"
    }

    /** Returns a normalized relative path, rejecting absolute paths and traversal segments. */
    internal fun safeArchivePath(entryName: String): String? {
        val normalized = entryName.replace('\\', '/').trimEnd('/')
        if (normalized.isBlank() || normalized.startsWith('/') ||
            Regex("^[A-Za-z]:").containsMatchIn(normalized)
        ) return null
        val parts = normalized.split('/')
        if (parts.any { it == ".." || it == "." || it.isBlank() }) return null
        return parts.joinToString(File.separator)
    }

    private fun isInside(parent: File, child: File): Boolean {
        val root = parent.canonicalFile
        val candidate = child.canonicalFile
        return candidate == root || candidate.path.startsWith(root.path + File.separator)
    }

    suspend fun importDataPack(context: Context, uri: Uri, gameName: String, packageName: String): Result<PortPackResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = resolveDisplayName(context, uri)
                val destination = getTargetFolder(context, gameName, packageName).canonicalFile
                check(destination.isDirectory) { "A pasta de destino não está disponível." }
                var extractedFiles = 0
                var totalBytes = 0L

                if (displayName.endsWith(".zip", ignoreCase = true)) {
                    context.contentResolver.openInputStream(uri)?.use { raw ->
                        ZipInputStream(raw.buffered()).use { zip ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            var entries = 0
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                entries++
                                check(entries <= MAX_ARCHIVE_ENTRIES) { "O pacote contém arquivos demais." }
                                val relative = safeArchivePath(entry.name)
                                    ?: error("O pacote contém um caminho inválido: ${entry.name}")
                                val output = File(destination, relative)
                                check(isInside(destination, output)) { "O pacote tentou acessar uma pasta externa." }

                                if (entry.isDirectory) {
                                    check((output.exists() && output.isDirectory) || output.mkdirs()) {
                                        "Não foi possível criar uma pasta do pacote."
                                    }
                                } else {
                                    output.parentFile?.let { parent ->
                                        check((parent.exists() && parent.isDirectory) || parent.mkdirs()) {
                                            "Não foi possível preparar a pasta do arquivo."
                                        }
                                    }
                                    var entryBytes = 0L
                                    FileOutputStream(output).use { stream ->
                                        while (true) {
                                            val read = zip.read(buffer)
                                            if (read < 0) break
                                            entryBytes += read
                                            totalBytes += read
                                            check(entryBytes <= MAX_ENTRY_BYTES && totalBytes <= MAX_TOTAL_BYTES) {
                                                "O pacote excede o limite seguro de extração."
                                            }
                                            stream.write(buffer, 0, read)
                                        }
                                    }
                                    extractedFiles++
                                }
                                zip.closeEntry()
                            }
                        }
                    } ?: error("Não foi possível abrir o arquivo selecionado.")
                } else {
                    val safeName = displayName.replace('\\', '/').substringAfterLast('/')
                        .replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "dados_port.bin" }
                    val output = File(destination, safeName)
                    check(isInside(destination, output)) { "Nome de arquivo inválido." }
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(output).use { stream ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                check(totalBytes <= MAX_TOTAL_BYTES) { "O arquivo excede o limite seguro de importação." }
                                stream.write(buffer, 0, read)
                            }
                        }
                        extractedFiles = 1
                    } ?: error("Não foi possível ler o arquivo selecionado.")
                }
                PortPackResult(extractedFiles, totalBytes, destination.absolutePath)
            }
        }
}
