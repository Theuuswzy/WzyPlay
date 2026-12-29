package com.wzyplay.store.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.GithubRelease
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.WzySounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

private val releaseNotesJson = Json { ignoreUnknownKeys = true }

@Composable
fun ReleaseNotesScreen(
    client: OkHttpClient,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    var releases by remember { mutableStateOf<List<GithubRelease>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var expandedIdx by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        loading = true
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://api.github.com/repos/Theuuswzy/WzyPlay/releases?per_page=15")
                    .header("User-Agent", "WzyPlay/1.1")
                    .header("Accept", "application/vnd.github+json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body.string()
                    releaseNotesJson.decodeFromString<List<GithubRelease>>(body)
                }
            }
        }
        res.onSuccess { releases = it }.onFailure { errorMsg = it.message }
        loading = false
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
                        Text("Histórico de versões", color = p.text, fontWeight = FontWeight.ExtraBold)
                        Text("Releases oficiais do WzyPlay", color = p.muted, fontSize = 12.sp)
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
            if (loading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = p.primary)
                    }
                }
            } else if (errorMsg != null) {
                item {
                    Text("Não foi possível carregar o histórico ($errorMsg).", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
            } else if (releases.isEmpty()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PixelMascot(MascotKind.ROCKET, size = 56.dp)
                        Text("Nenhuma release encontrada ainda.", color = p.muted, fontSize = 13.sp)
                    }
                }
            } else {
                itemsIndexed(releases) { idx, rel ->
                    val expanded = expandedIdx == idx
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (idx == 0) p.heroStart else p.surface,
                        border = BorderStroke(1.dp, if (idx == 0) p.primary.copy(alpha = 0.5f) else p.border),
                        modifier = Modifier.fillMaxWidth().clickable {
                            WzySounds.tap()
                            expandedIdx = if (expanded) -1 else idx
                        },
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(rel.name.ifBlank { rel.tag_name }, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                    if (idx == 0) {
                                        Surface(color = p.primary, shape = RoundedCornerShape(999.dp)) {
                                            Text("Mais recente", color = p.onPrimary, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = p.muted)
                            }
                            val apkAsset = rel.assets.firstOrNull { it.name.endsWith(".apk", true) }
                            if (apkAsset != null) {
                                Text("${apkAsset.name} • ${ApkInstaller.formatBytes(apkAsset.size)}", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            AnimatedVisibility(visible = expanded) {
                                Text(
                                    rel.body.ifBlank { "Melhorias gerais de desempenho e estabilidade." },
                                    color = p.muted,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
