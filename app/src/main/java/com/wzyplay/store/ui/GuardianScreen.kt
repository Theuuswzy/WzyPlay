package com.wzyplay.store.ui

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.WzySounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val SENSITIVE_PERMS = mapOf(
    "android.permission.CAMERA" to "Câmera",
    "android.permission.RECORD_AUDIO" to "Microfone",
    "android.permission.ACCESS_FINE_LOCATION" to "GPS preciso",
    "android.permission.ACCESS_BACKGROUND_LOCATION" to "Localização em 2º plano",
    "android.permission.READ_CONTACTS" to "Contatos",
    "android.permission.READ_SMS" to "Mensagens SMS",
    "android.permission.READ_CALL_LOG" to "Histórico de chamadas",
    "android.permission.SYSTEM_ALERT_WINDOW" to "Sobrepor outros apps",
    "android.permission.REQUEST_INSTALL_PACKAGES" to "Instalar APKs",
    "android.permission.MANAGE_EXTERNAL_STORAGE" to "Acesso total a arquivos",
)

private data class DeviceAppItem(
    val label: String,
    val packageName: String,
    val versionName: String,
    val sourceApkPath: String,
    val sizeBytes: Long,
    val permissionCount: Int,
    val sensitiveLabels: List<String>,
)

@Composable
fun GuardianScreen(onBack: () -> Unit) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var deviceApps by remember { mutableStateOf<List<DeviceAppItem>>(emptyList()) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        loading = true
        deviceApps = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val flags = PackageManager.GET_PERMISSIONS
            val pkgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(flags)
            }
            pkgs.mapNotNull { info ->
                val appInfo = info.applicationInfo ?: return@mapNotNull null
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (isSystem) return@mapNotNull null
                val src = appInfo.sourceDir.orEmpty()
                val size = if (src.isNotBlank()) runCatching { File(src).length() }.getOrDefault(0L) else 0L
                val reqPerms = info.requestedPermissions?.toList().orEmpty()
                val sensitive = reqPerms.mapNotNull { SENSITIVE_PERMS[it] }.distinct()
                DeviceAppItem(
                    label = pm.getApplicationLabel(appInfo).toString(),
                    packageName = info.packageName,
                    versionName = info.versionName.orEmpty(),
                    sourceApkPath = src,
                    sizeBytes = size,
                    permissionCount = reqPerms.size,
                    sensitiveLabels = sensitive,
                )
            }.sortedBy { it.label.lowercase() }
        }
        loading = false
    }

    val filtered = remember(deviceApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) deviceApps
        else deviceApps.filter { it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
    }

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
                        Text("Guardian", color = p.text, fontWeight = FontWeight.ExtraBold)
                        Text("${deviceApps.size} apps do usuário • Exportar APK e permissões", color = p.muted, fontSize = 11.sp)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filtrar apps instalados...") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            statusMsg?.let {
                Surface(shape = RoundedCornerShape(14.dp), color = p.heroStart, modifier = Modifier.fillMaxWidth()) {
                    Text(it, color = p.primary, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }
            }

            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = p.primary)
                }
            } else {
                var expandedPkg by remember { mutableStateOf<String?>(null) }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(filtered, key = { it.packageName }) { item ->
                        val riskCount = item.sensitiveLabels.size
                        val (riskLabel, riskColor) = when {
                            riskCount >= 3 -> "Crítico" to Color(0xFFFF5A5F)
                            riskCount >= 1 -> "Atenção" to Color(0xFFFFC15E)
                            else -> "Seguro" to p.primary
                        }
                        val isExpanded = expandedPkg == item.packageName
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = p.surface,
                            border = BorderStroke(1.dp, if (riskCount >= 3) riskColor.copy(alpha = 0.45f) else p.border),
                            modifier = Modifier.fillMaxWidth().clickable {
                                WzySounds.tap()
                                expandedPkg = if (isExpanded) null else item.packageName
                            },
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Filled.Security, null, tint = riskColor)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(item.label, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                            Surface(color = riskColor.copy(alpha = 0.16f), shape = RoundedCornerShape(999.dp)) {
                                                Text(riskLabel, color = riskColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                            }
                                        }
                                        Text("${item.packageName} • v${item.versionName}", color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${ApkInstaller.formatBytes(item.sizeBytes)} • ${item.permissionCount} permissões ($riskCount sensíveis)", color = p.muted, fontSize = 11.sp)
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val exported = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val src = File(item.sourceApkPath)
                                                        val outDir = File(
                                                            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                                                            "WzyPlay-Backups",
                                                        ).apply { mkdirs() }
                                                        val dst = File(outDir, "${item.packageName}_${item.versionName}.apk")
                                                        src.copyTo(dst, overwrite = true)
                                                        dst.absolutePath
                                                    }
                                                }
                                                statusMsg = exported.fold(
                                                    onSuccess = { "APK exportado para: $it" },
                                                    onFailure = { "Erro ao exportar: ${it.message}" },
                                                )
                                            }
                                        },
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = "Exportar APK", tint = p.primary)
                                    }
                                    IconButton(
                                        onClick = {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", item.packageName, null)
                                            }
                                            runCatching { context.startActivity(intent) }
                                        },
                                    ) {
                                        Icon(Icons.Filled.Settings, contentDescription = "Permissões", tint = p.muted)
                                    }
                                }
                                AnimatedVisibility(visible = isExpanded) {
                                    Text(
                                        if (item.sensitiveLabels.isEmpty()) "Nenhuma permissão sensível detectada."
                                        else "Permissões sensíveis: ${item.sensitiveLabels.joinToString(", ")}",
                                        color = riskColor,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
