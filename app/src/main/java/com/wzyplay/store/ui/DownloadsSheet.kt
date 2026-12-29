package com.wzyplay.store.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(color = p.heroStart, shape = RoundedCornerShape(16.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        tint = p.primary,
                        modifier = Modifier.padding(12.dp).size(24.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Central de downloads", color = p.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${activeDownloads.size} ativos • ${history.size} concluídos • $updatesCount atualizações",
                        color = p.muted,
                        fontSize = 12.sp,
                    )
                }
                if (history.isNotEmpty()) {
                    TextButton(onClick = onClearHistory) {
                        Text("Limpar", color = p.primary)
                    }
                }
            }

            if (activeDownloads.isEmpty() && history.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = p.surfaceHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Tudo tranquilo por aqui. Seus downloads e atualizações aparecerão nesta central.",
                        color = p.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(activeDownloads, key = { "act_${it.appId}" }) { dl ->
                        WzyReveal {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = p.surfaceHigh,
                            border = BorderStroke(1.dp, p.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dl.appName, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${dl.status} ${(dl.progress * 100).toInt()}%", color = p.primary, fontSize = 12.sp)
                                    }
                                    IconButton(onClick = { onCancel(dl.appId) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Cancelar", tint = p.muted)
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { dl.progress },
                                    color = p.primary,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                        }
                    }

                    items(history.take(10), key = { "hist_${it.appId}_${it.timestampMs}" }) { rec ->
                        WzyReveal {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = p.surfaceHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${rec.appName} (${rec.versionName})", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(rec.fileName, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    SimpleDateFormat("dd/MM/yyyy • HH:mm", Locale("pt", "BR")).format(Date(rec.timestampMs)),
                                    color = p.muted,
                                    fontSize = 11.sp,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("SHA-256: ${rec.sha256.take(18)}...", color = p.primary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { onRedownload(rec.appId) }) {
                                        Text("Baixar novamente", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}
