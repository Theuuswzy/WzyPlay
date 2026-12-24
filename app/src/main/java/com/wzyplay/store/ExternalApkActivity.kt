package com.wzyplay.store

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.LocalPrefs
import com.wzyplay.store.platform.ApkInspectionReport
import com.wzyplay.store.platform.ApkInspector
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.BundleInstaller
import com.wzyplay.store.platform.WzySounds
import com.wzyplay.store.ui.LocalWzyPalette
import com.wzyplay.store.ui.WzyPlayTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ExternalApkActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uri: Uri? = intent?.data
        val prefs = LocalPrefs(this)

        setContent {
            WzyPlayTheme(
                mode = prefs.getThemeMode(),
                accent = prefs.getAccentPreset(),
                customAccentArgb = prefs.getCustomAccentArgb(),
                fontScale = prefs.getFontScale(),
            ) {
                ExternalApkScreen(
                    uri = uri,
                    onClose = { finish() },
                )
            }
        }
    }
}

@Composable
private fun ExternalApkScreen(uri: Uri?, onClose: () -> Unit) {
    val p = LocalWzyPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var copiedFile by remember { mutableStateOf<File?>(null) }
    var report by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        if (uri == null) {
            statusMsg = "Nenhum arquivo APK recebido."
            loading = false
            return@LaunchedEffect
        }
        val file = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "downloads").apply { mkdirs() }
                val out = File(dir, "external_${System.currentTimeMillis()}.apk")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    out.outputStream().use { output -> input.copyTo(output) }
                }
                out
            }.getOrNull()
        }
        copiedFile = file
        if (file != null && file.exists()) {
            ApkInspector.inspect(context, file)
                .onSuccess { report = it }
                .onFailure { statusMsg = "Arquivo pronto (${ApkInstaller.formatBytes(file.length())})." }
        } else {
            statusMsg = "Não foi possível ler o arquivo selecionado."
        }
        loading = false
    }

    Scaffold(
        containerColor = p.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                title = { Text("Instalador WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold) },
                actions = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = p.text)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = p.primary)
                    }
                }
            } else {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Filled.Android, null, tint = p.primary, modifier = Modifier.size(32.dp))
                                Column {
                                    Text(report?.packageName?.ifBlank { "Pacote Android" } ?: "Arquivo APK externo", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                                    val sizeLabel = copiedFile?.let { ApkInstaller.formatBytes(it.length()) }.orEmpty()
                                    Text("Versão ${report?.versionName ?: "—"} • $sizeLabel", color = p.muted, fontSize = 12.sp)
                                }
                            }
                            report?.let { r ->
                                HorizontalDivider(color = p.border)
                                Text("SDK mínimo: ${r.minSdk} • Alvo: ${r.targetSdk}", color = p.muted, fontSize = 12.sp)
                                Text("Arquiteturas: ${r.abis.joinToString(", ").ifBlank { "Universal" }}", color = p.muted, fontSize = 12.sp)
                                if (r.certSha256.isNotBlank()) {
                                    Text("Assinatura: ${r.certSha256.take(32)}...", color = p.muted, fontSize = 11.sp)
                                }
                                Text(
                                    if (r.sensitivePermissions.isEmpty()) "Permissões sensíveis: nenhuma (${r.permissions.size} total)"
                                    else "Permissões sensíveis (${r.sensitivePermissions.size}): ${r.sensitivePermissions.joinToString(", ") { it.substringAfterLast('.') }}",
                                    color = if (r.sensitivePermissions.isEmpty()) p.primary else p.text,
                                    fontSize = 12.sp,
                                )
                            }
                            statusMsg?.let { Text(it, color = p.primary, fontSize = 12.sp) }
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onClose,
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Cancelar")
                        }
                        Button(
                            enabled = copiedFile != null,
                            onClick = {
                                val f = copiedFile ?: return@Button
                                WzySounds.tap()
                                scope.launch {
                                    BundleInstaller.installPackageOrBundle(context, f)
                                        .onSuccess { statusMsg = "Instalador do Android aberto." }
                                        .onFailure { statusMsg = "Erro: ${it.message}" }
                                }
                            },
                            modifier = Modifier.weight(1.5f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Instalar APK", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
