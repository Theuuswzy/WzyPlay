package com.wzyplay.store.ui

import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.CacheSweep
import com.wzyplay.store.platform.WzySounds
import java.io.File

private fun dirBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

private fun deleteDirContents(dir: File): Long {
    val before = dirBytes(dir)
    if (dir.exists()) {
        dir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
    }
    return before
}

private fun phoneStorageGb(): Pair<Double, Double> = runCatching {
    val stat = StatFs(Environment.getDataDirectory().path)
    val total = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
    val free = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
    free to (total - free).coerceAtLeast(0.0)
}.getOrDefault(0.0 to 0.0)

@Composable
fun SweepScreen(
    onCatalogCleared: () -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current

    var apkBytes by remember { mutableStateOf(0L) }
    var imgBytes by remember { mutableStateOf(0L) }
    var catalogBytes by remember { mutableStateOf(0L) }
    var aiBytes by remember { mutableStateOf(0L) }
    var freedTotal by remember { mutableStateOf(0L) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun measure(ctx: Context) {
        apkBytes = CacheSweep.getDownloadsBytes(ctx)
        imgBytes = dirBytes(File(ctx.cacheDir, "image_cache"))
        catalogBytes = File(ctx.filesDir, "wzyplay_apps_cache.json").length() +
            File(ctx.filesDir, "wzyplay_config_cache.json").length()
        aiBytes = dirBytes(File(ctx.filesDir, "ai_models"))
    }

    LaunchedEffect(Unit) { measure(context) }

    val totalCleanable = apkBytes + imgBytes + catalogBytes
    val (freeGb, usedGb) = remember(freedTotal) { phoneStorageGb() }
    val usedRatio by animateFloatAsState(
        targetValue = (usedGb / (freeGb + usedGb).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f),
        label = "sweepBar",
    )

    Scaffold(
        containerColor = p.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = p.text)
                    }
                },
                title = {
                    Column {
                        Text("Limpeza do WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold)
                        Text("Controle de espaço e cache", color = p.muted, fontSize = 12.sp)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = p.heroStart,
                    border = BorderStroke(1.dp, p.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Espaço limpável no app", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(ApkInstaller.formatBytes(totalCleanable), color = p.text, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                        LinearProgressIndicator(
                            progress = { usedRatio },
                            color = p.primary,
                            trackColor = p.surface,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        )
                        Text(
                            "Armazenamento do aparelho: %.1f GB livres de %.1f GB".format(freeGb, freeGb + usedGb),
                            color = p.muted,
                            fontSize = 12.sp,
                        )
                        Button(
                            enabled = totalCleanable > 0L,
                            onClick = {
                                WzySounds.success()
                                val f1 = CacheSweep.clearDownloads(context)
                                val f2 = deleteDirContents(File(context.cacheDir, "image_cache"))
                                val f3 = File(context.filesDir, "wzyplay_apps_cache.json").length() +
                                    File(context.filesDir, "wzyplay_config_cache.json").length()
                                onCatalogCleared()
                                freedTotal += (f1 + f2 + f3)
                                statusMsg = "Liberados ${ApkInstaller.formatBytes(f1 + f2 + f3)} com sucesso!"
                                measure(context)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Filled.CleaningServices, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (totalCleanable > 0L) "Limpar tudo agora" else "Tudo limpo!", fontWeight = FontWeight.Bold)
                        }
                        statusMsg?.let { Text(it, color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }

            item {
                SweepItemRow(
                    icon = Icons.Filled.Android,
                    title = "APKs baixados",
                    subtitle = "Instaladores temporários já usados",
                    sizeText = ApkInstaller.formatBytes(apkBytes),
                    enabled = apkBytes > 0L,
                    onClean = {
                        WzySounds.pop()
                        val freed = CacheSweep.clearDownloads(context)
                        freedTotal += freed
                        statusMsg = "APKs limpos: ${ApkInstaller.formatBytes(freed)} liberados."
                        measure(context)
                    },
                )
            }

            item {
                SweepItemRow(
                    icon = Icons.Filled.Image,
                    title = "Cache de ícones e capturas",
                    subtitle = "Imagens temporárias carregadas da rede",
                    sizeText = ApkInstaller.formatBytes(imgBytes),
                    enabled = imgBytes > 0L,
                    onClean = {
                        WzySounds.pop()
                        val freed = deleteDirContents(File(context.cacheDir, "image_cache"))
                        freedTotal += freed
                        statusMsg = "Cache de imagens limpo: ${ApkInstaller.formatBytes(freed)} liberados."
                        measure(context)
                    },
                )
            }

            item {
                SweepItemRow(
                    icon = Icons.Filled.Storage,
                    title = "Cache do catálogo",
                    subtitle = "Força recarregar a lista mais recente do servidor",
                    sizeText = ApkInstaller.formatBytes(catalogBytes),
                    enabled = catalogBytes > 0L,
                    onClean = {
                        WzySounds.pop()
                        val freed = catalogBytes
                        onCatalogCleared()
                        freedTotal += freed
                        statusMsg = "Catálogo atualizado e cache limpo."
                        measure(context)
                    },
                )
            }

            item {
                SweepItemRow(
                    icon = Icons.Filled.AutoAwesome,
                    title = "Modelos locais da WzyPlay IA",
                    subtitle = "Arquivos de modelo baixados no aparelho",
                    sizeText = ApkInstaller.formatBytes(aiBytes),
                    enabled = aiBytes > 0L,
                    onClean = {
                        WzySounds.pop()
                        val freed = deleteDirContents(File(context.filesDir, "ai_models"))
                        freedTotal += freed
                        statusMsg = "Modelos de IA removidos: ${ApkInstaller.formatBytes(freed)} liberados."
                        measure(context)
                    },
                )
            }
        }
    }
}

@Composable
private fun SweepItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    sizeText: String,
    enabled: Boolean,
    onClean: () -> Unit,
) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(color = p.heroStart, shape = RoundedCornerShape(14.dp)) {
                Icon(icon, null, tint = p.primary, modifier = Modifier.padding(10.dp).size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, color = p.muted, fontSize = 11.sp)
                Text(sizeText, color = p.primary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }
            FilledTonalButton(
                enabled = enabled,
                onClick = onClean,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text("Limpar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
