package com.wzyplay.store.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.DownloadRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ActiveDownload(
    val appId: String,
    val appName: String,
    val fileName: String,
    val progress: Float,
    val status: String,
)

private enum class DownloadSection { ACTIVE, HISTORY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsBottomSheet(
    activeDownloads: List<ActiveDownload>,
    history: List<DownloadRecord>,
    updatesCount: Int,
    onCancel: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRedownload: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalWzyPalette.current
    var section by remember { mutableStateOf(DownloadSection.ACTIVE) }
    val completedCount = history.size
    val activeCount = activeDownloads.size

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        dragHandle = {
            Surface(
                modifier = Modifier.padding(top = 10.dp).width(38.dp).height(4.dp),
                color = p.muted.copy(alpha = 0.35f),
                shape = CircleShape,
            ) {}
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Premium download overview
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = p.surfaceHigh,
                border = BorderStroke(1.dp, p.primary.copy(alpha = 0.18f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .background(Brush.linearGradient(listOf(p.heroStart, p.surfaceHigh, p.surface)))
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(17.dp),
                                color = p.primary.copy(alpha = 0.14f),
                            ) {
                                Icon(
                                    Icons.Filled.Download,
                                    contentDescription = null,
                                    tint = p.primary,
                                    modifier = Modifier.padding(12.dp).size(25.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Central de downloads", color = p.text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Acompanhe arquivos e instalações", color = p.muted, fontSize = 12.sp)
                            }
                            if (history.isNotEmpty()) {
                                IconButton(onClick = onClearHistory) {
                                    Icon(Icons.Filled.History, contentDescription = "Limpar histórico", tint = p.muted)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.fillMaxWidth()) {
                            SummaryMetric(
                                value = activeCount.toString(),
                                label = "Ativos",
                                icon = Icons.Filled.Download,
                                modifier = Modifier.weight(1f),
                            )
                            SummaryMetric(
                                value = completedCount.toString(),
                                label = "Concluídos",
                                icon = Icons.Filled.CheckCircle,
                                modifier = Modifier.weight(1f),
                            )
                            SummaryMetric(
                                value = updatesCount.toString(),
                                label = "Atualizações",
                                icon = Icons.Filled.Refresh,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = section == DownloadSection.ACTIVE,
                    onClick = { section = DownloadSection.ACTIVE },
                    label = { Text("Em andamento ($activeCount)") },
                    leadingIcon = { Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp)) },
                )
                FilterChip(
                    selected = section == DownloadSection.HISTORY,
                    onClick = { section = DownloadSection.HISTORY },
                    label = { Text("Histórico ($completedCount)") },
                    leadingIcon = { Icon(Icons.Filled.History, null, modifier = Modifier.size(16.dp)) },
                )
            }

            AnimatedVisibility(
                visible = section == DownloadSection.ACTIVE,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 8 }),
            ) {
                if (activeDownloads.isEmpty()) {
                    EmptyDownloadState(
                        title = "Tudo tranquilo por aqui",
                        subtitle = "Seus próximos downloads aparecerão nesta área.",
                        icon = Icons.Filled.Download,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 390.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(activeDownloads, key = { "active_${it.appId}" }) { download ->
                            ActiveDownloadCard(download = download, onCancel = { onCancel(download.appId) })
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = section == DownloadSection.HISTORY,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it / 8 }),
            ) {
                if (history.isEmpty()) {
                    EmptyDownloadState(
                        title = "Nenhum download concluído",
                        subtitle = "Os arquivos finalizados ficarão registrados aqui.",
                        icon = Icons.Filled.History,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 390.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        items(history.take(30), key = { "history_${it.appId}_${it.timestampMs}" }) { record ->
                            HistoryDownloadCard(record = record, onRedownload = { onRedownload(record.appId) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    value: String,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    val p = LocalWzyPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(17.dp),
        color = p.surface.copy(alpha = 0.58f),
        border = BorderStroke(1.dp, p.border.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(icon, null, tint = p.primary, modifier = Modifier.size(16.dp))
            Text(value, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
            Text(label, color = p.muted, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ActiveDownloadCard(download: ActiveDownload, onCancel: () -> Unit) {
    val p = LocalWzyPalette.current
    val progress by animateFloatAsState(
        targetValue = download.progress.coerceIn(0f, 1f),
        label = "downloadProgress_${download.appId}",
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = p.surfaceHigh,
        border = BorderStroke(1.dp, p.primary.copy(alpha = 0.32f)),
        modifier = Modifier.fillMaxWidth().animateContentSize(),
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(12.dp), color = p.primary.copy(alpha = 0.12f)) {
                    Icon(Icons.Filled.Download, null, tint = p.primary, modifier = Modifier.padding(9.dp).size(19.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(download.appName, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(download.fileName, color = p.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("${(progress * 100).toInt()}%", color = p.primary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                IconButton(onClick = onCancel) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancelar download", tint = p.muted)
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                color = p.primary,
                trackColor = p.primary.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
            )
            Text(download.status, color = p.muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun HistoryDownloadCard(record: DownloadRecord, onRedownload: () -> Unit) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = p.surfaceHigh,
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Surface(shape = CircleShape, color = p.primary.copy(alpha = 0.12f)) {
                Icon(Icons.Filled.CheckCircle, null, tint = p.primary, modifier = Modifier.padding(9.dp).size(19.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(record.appName, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Versão ${record.versionName} • ${record.fileName}", color = p.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale.forLanguageTag("pt-BR")).format(Date(record.timestampMs)),
                    color = p.muted,
                    fontSize = 10.sp,
                )
                if (record.sha256.isNotBlank()) {
                    Text("SHA-256: ${record.sha256.take(16)}…", color = p.primary, fontSize = 9.sp)
                }
            }
            FilledTonalButton(
                onClick = onRedownload,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Baixar", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun EmptyDownloadState(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = p.surfaceHigh,
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(shape = CircleShape, color = p.primary.copy(alpha = 0.12f)) {
                Icon(icon, null, tint = p.primary, modifier = Modifier.padding(14.dp).size(27.dp))
            }
            Text(title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(subtitle, color = p.muted, fontSize = 12.sp)
        }
    }
}
