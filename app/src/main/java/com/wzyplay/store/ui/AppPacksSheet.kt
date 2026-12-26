package com.wzyplay.store.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.AppEntry
import com.wzyplay.store.data.CustomAppPack
import com.wzyplay.store.platform.WzySounds

data class AppPackView(
    val id: String,
    val title: String,
    val badge: String,
    val color: Color,
    val apps: List<AppEntry>,
    val isCustom: Boolean = false,
)

fun buildRecommendedPacks(apps: List<AppEntry>, customPacks: List<CustomAppPack>): List<AppPackView> {
    val result = mutableListOf<AppPackView>()
    customPacks.forEach { cp ->
        val resolved = cp.appIds.mapNotNull { id -> apps.firstOrNull { (it.id.ifBlank { it.name }) == id } }
        if (resolved.isNotEmpty()) {
            result += AppPackView(cp.id, cp.name, "Seu pacote", Color(0xFF4D1A78), resolved, isCustom = true)
        }
    }
    val patchers = apps.filter { app ->
        val h = "${app.name} ${app.author} ${app.repoUrl}".lowercase()
        h.contains("morphe") || h.contains("revanced") || h.contains("gmscore") || h.contains("microg-re") || h.contains("rvx")
    }.sortedByDescending { it.stars }.take(6)
    if (patchers.size >= 2) {
        result += AppPackView("curated_patchers", "Kit Patchers & MicroG", "Morphe & ReVanced", Color(0xFF5B21B6), patchers)
    }

    val powerUsers = apps.filter { app ->
        val n = app.name.lowercase()
        n.contains("shizuku") || n.contains("lspatch") || n.contains("canta") || n.contains("hail") ||
            n.contains("rethinkdns") || n.contains("adaway") || n.contains("seal") || n.contains("localsend") || n.contains("sd maid")
    }.sortedByDescending { it.stars }.take(6)
    if (powerUsers.size >= 2) {
        result += AppPackView("curated_power", "Kit Power User (Sem Root)", "Essencial", Color(0xFF1D4ED8), powerUsers)
    }

    val freeStreaming = apps.filter { app ->
        val n = app.name.lowercase()
        n.contains("newpipe") || n.contains("pipepipe") || n.contains("libretube") || n.contains("tubular") ||
            n.contains("metrolist") || n.contains("outertune") || n.contains("simpmusic") || n.contains("spotube") || n.contains("grayjay")
    }.sortedByDescending { it.stars }.take(6)
    if (freeStreaming.size >= 2) {
        result += AppPackView("curated_streaming", "Kit Streaming & Música Livre", "Sem anúncios", Color(0xFF0F766E), freeStreaming)
    }

    val specs = listOf(
        Triple("Kit Ports & Jogos", "Mobile Ports", Color(0xFF1A575B)) to listOf("ports", "jogos"),
        Triple("Kit Mídia & Música", "Em alta", Color(0xFF285E1E)) to listOf("mídia", "música"),
        Triple("Kit Privacidade", "Essencial", Color(0xFF1B3F72)) to listOf("privacidade", "internet"),
        Triple("Kit Utilitários", "Popular", Color(0xFF6B1D1B)) to listOf("utilitários", "produtividade"),
    )
    specs.forEachIndexed { idx, (meta, cats) ->
        val picked = apps.filter { app -> cats.any { app.category.lowercase().contains(it) } }
            .sortedByDescending { it.stars }
            .take(4)
        if (picked.size >= 2) {
            result += AppPackView("curated_$idx", meta.first, meta.second, meta.third, picked)
        }
    }
    return result
}

@Composable
fun PackDetailSheet(
    pack: AppPackView,
    onInstallAll: (List<AppEntry>) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    onDeleteCustom: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val p = LocalWzyPalette.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(pack.badge.uppercase(), color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(pack.title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                    Text("${pack.apps.size} aplicativos selecionados", color = p.muted, fontSize = 12.sp)
                }
                if (pack.isCustom && onDeleteCustom != null) {
                    IconButton(onClick = { onDeleteCustom(pack.id); onDismiss() }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Apagar pacote", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Button(
                onClick = {
                    WzySounds.success()
                    onInstallAll(pack.apps)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Instalar todos (${pack.apps.size})", fontWeight = FontWeight.Bold)
            }

            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pack.apps, key = { "pk_${it.id}_${it.name}" }) { app ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = p.bg,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth().clickable { onDismiss(); onOpenApp(app) },
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AppIconBox(app = app, size = 42)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.category, color = p.muted, fontSize = 11.sp)
                            }
                            Icon(Icons.Filled.ChevronRight, null, tint = p.muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun CreatePackSheet(
    apps: List<AppEntry>,
    onSavePack: (CustomAppPack) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalWzyPalette.current
    var title by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<Set<String>>(emptySet()) }

    val filtered = remember(apps, search) {
        val q = search.trim().lowercase()
        (if (q.isEmpty()) apps.sortedByDescending { it.stars } else apps.filter { it.name.lowercase().contains(q) }).take(30)
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = p.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Criar meu pacote", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("Nome do pacote (ex.: Meu Kit Diário)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filtrar apps para adicionar...") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(filtered, key = { "cp_${it.id}_${it.name}" }) { app ->
                    val key = app.id.ifBlank { app.name }
                    val selected = picked.contains(key)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) p.heroStart else p.bg,
                        border = BorderStroke(1.dp, if (selected) p.primary else p.border),
                        modifier = Modifier.fillMaxWidth().clickable {
                            WzySounds.tap()
                            picked = if (selected) picked - key else picked + key
                        },
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Checkbox(checked = selected, onCheckedChange = null)
                            Text(app.name, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(app.category, color = p.muted, fontSize = 11.sp)
                        }
                    }
                }
            }
            Button(
                enabled = title.isNotBlank() && picked.isNotEmpty(),
                onClick = {
                    WzySounds.success()
                    onSavePack(CustomAppPack("pack_${System.currentTimeMillis()}", title.trim(), picked.toList()))
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Salvar pacote (${picked.size} apps)", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
