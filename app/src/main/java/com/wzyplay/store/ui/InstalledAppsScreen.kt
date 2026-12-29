package com.wzyplay.store.ui

import com.wzyplay.store.platform.AutoTranslator
import com.wzyplay.store.platform.PortDataHelper
import com.wzyplay.store.platform.SilentInstallBridge
import com.wzyplay.store.platform.UpdateCheckWorker
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.wzyplay.store.BuildConfig
import com.wzyplay.store.data.*
import com.wzyplay.store.platform.AiProvider
import com.wzyplay.store.platform.ApkInspectionReport
import com.wzyplay.store.platform.ApkInspector
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.BundleInstaller
import com.wzyplay.store.platform.CacheSweep
import com.wzyplay.store.platform.DownloadQueueGate
import com.wzyplay.store.platform.ProfileBackupManager
import com.wzyplay.store.platform.RangeApkProbe
import com.wzyplay.store.platform.UnitySupport
import com.wzyplay.store.platform.UpdateScheduler
import com.wzyplay.store.platform.VirusTotalClient
import com.wzyplay.store.platform.WzyDownloadNotifier
import com.wzyplay.store.platform.WzyDownloadService
import com.wzyplay.store.platform.WzySounds
import com.wzyplay.store.ui.viewmodel.CatalogViewModel
import com.wzyplay.store.ui.viewmodel.CatalogViewModelFactory
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File


@Composable
internal fun InstalledAppsScreen(
    apps: List<AppEntry>,
    trackedApps: List<AppEntry>,
    installed: Map<String, InstalledAppInfo>,
    latestVersions: Map<String, String>,
    history: List<DownloadRecord>,
    onAddTrackedUrl: (String) -> Result<AppEntry>,
    onRemoveTracked: (String) -> Unit,
    onUpdateAll: (List<AppEntry>) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    onRefresh: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val matched = remember(apps, installed) { apps.filter { installed.containsKey(it.packageName) } }
    val outdatedApps = remember(matched, installed, latestVersions) {
        matched.filter { app ->
            val inst = installed[app.packageName] ?: return@filter false
            val available = latestVersions[app.id.ifBlank { app.packageName }] ?: app.displayVersion
            isNewerVersion(inst.versionName, available)
        }
    }
    var trackInput by remember { mutableStateOf("") }
    var trackMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            WzyReveal {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = p.heroStart,
                    border = BorderStroke(1.dp, p.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WzySectionHeading(
                            title = "Sua biblioteca",
                            subtitle = "${matched.size} apps do catálogo instalados • ${outdatedApps.size} atualizações disponíveis",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WzyInfoChip("Instalados: ${matched.size}")
                            WzyInfoChip("Atualizações: ${outdatedApps.size}", tint = if (outdatedApps.isNotEmpty()) p.primary else p.muted)
                        }
                    }
                }
            }
        }
        // Universal repository tracker (GitHub / GitLab / Codeberg / direct APK)
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rastrear qualquer app por link", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Cole um link do GitHub, GitLab, Codeberg ou .apk direto para acompanhar aqui.", color = p.muted, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = trackInput,
                            onValueChange = { trackInput = it },
                            placeholder = { Text("https://github.com/autor/app") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                onAddTrackedUrl(trackInput)
                                    .onSuccess { added ->
                                        trackMsg = "Adicionado: ${added.name} (${added.source})"
                                        trackInput = ""
                                    }
                                    .onFailure { err ->
                                        trackMsg = err.message ?: "Link inválido."
                                    }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Add")
                        }
                    }
                    trackMsg?.let { Text(it, color = p.primary, fontSize = 12.sp) }
                }
            }
        }

        if (trackedApps.isNotEmpty()) {
            item {
                WzySectionHeading("Links rastreados", "${trackedApps.size} fontes acompanhadas")
            }
            items(trackedApps, key = { "trk_${it.id}" }) { app ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenApp(app) },
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppIconBox(app = app, size = 44)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.name, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.source, color = p.primary, fontSize = 11.sp)
                        }
                        IconButton(onClick = { onRemoveTracked(app.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remover", tint = p.muted)
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                WzySectionHeading("Apps instalados", "${matched.size} encontrados", modifier = Modifier.weight(1f))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (outdatedApps.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = {
                                WzySounds.tap()
                                onUpdateAll(outdatedApps)
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text("Atualizar todos (${outdatedApps.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = onRefresh) { Text("Verificar", color = p.primary) }
                }
            }
        }

        if (matched.isEmpty()) {
            item {
                WzyEmptyState("Sua biblioteca está vazia", "Os aplicativos instalados que fazem parte do catálogo aparecerão aqui.")
            }
        } else {
            items(matched, key = { it.id.ifBlank { it.name } }) { app ->
                val instInfo = installed[app.packageName]
                val instVer = instInfo?.versionName.orEmpty()
                val latestVer = latestVersions[app.id.ifBlank { app.packageName }] ?: app.displayVersion
                val hasUpdate = (app.versionCode > 0 && (instInfo?.versionCode ?: 0L) > 0L && app.versionCode > (instInfo?.versionCode ?: 0L)) ||
                    isNewerVersion(instVer, latestVer)
                WzyReveal {
                    AppCard(
                        app = app,
                        isInstalled = true,
                        installedVersion = instVer,
                        updateAvailableVersion = if (hasUpdate) latestVer else null,
                        onClick = { onOpenApp(app) },
                    )
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Histórico de downloads (${history.size})", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            items(history.take(12), key = { "${it.appId}_${it.timestampMs}" }) { item ->
                Surface(shape = RoundedCornerShape(14.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${item.appName} (${item.versionName})", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(item.fileName, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("SHA-256: ${item.sha256.take(18)}...", color = p.primary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

