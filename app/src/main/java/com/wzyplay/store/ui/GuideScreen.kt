package com.wzyplay.store.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.normalizeSearch
import com.wzyplay.store.platform.WzySounds

private data class GuideItem(
    val chapter: String,
    val title: String,
    val body: String,
    val icon: ImageVector,
    val actionId: String? = null,
)

private val GUIDE_ITEMS = listOf(
    GuideItem("A Loja", "Apps, PC e TV", "Catálogos separados para Android, PC (com filtro Windows, macOS e Linux) e Android TV.", Icons.Filled.Apps, "home"),
    GuideItem("A Loja", "Prateleiras e Rankings", "Destaques coloridos, Recomendados, Novos e atualizados, Navegar por categoria, Mais populares e Joias escondidas.", Icons.Filled.AutoAwesome),
    GuideItem("A Loja", "WzyPlay IA", "Arraste a estrelinha flutuante para onde quiser e toque para encontrar apps descrevendo o que precisa.", Icons.Filled.AutoAwesome, "ai"),
    GuideItem("A Loja", "Gestos Swipe & Voltar ao topo", "Deslize um app para a direita para favoritar, para a esquerda para baixar rápido, e use a seta flutuante para voltar ao topo.", Icons.Filled.Swipe),
    GuideItem("Downloads", "Segundo plano & Fila", "Downloads rodam em ForegroundService nativo com barra na notificação e limite configurável de 1 a 3 simultâneos.", Icons.Filled.Download, "downloads"),
    GuideItem("Downloads", "Instalador Externo", "Abra qualquer arquivo .apk do WhatsApp ou Gerenciador de Arquivos com o WzyPlay para inspecionar permissões antes de instalar.", Icons.Filled.InstallMobile),
    GuideItem("Downloads", "Auto-atualização", "O WzyPlay avisa em segundo plano a cada 12h quando sai versão nova da loja ou dos seus apps instalados.", Icons.Filled.SystemUpdate, "releases"),
    GuideItem("Segurança", "Guardian com Selo de Risco", "Veja permissões sensíveis em português com classificação Seguro / Atenção / Crítico e exporte o APK de qualquer app instalado.", Icons.Filled.Shield, "guardian"),
    GuideItem("Segurança", "Limpeza (Sweep)", "Veja quanto espaço ocupam APKs temporários, cache de imagens (Coil) e modelos de IA, limpando em 1 toque.", Icons.Filled.CleaningServices, "sweep"),
    GuideItem("Personalização", "10 Paletas + Criador HSV", "Escolha entre 5 temas (incluindo OLED), 10 paletas prontas, criador livre de cores e 6 ícones do aplicativo.", Icons.Filled.Palette, "settings"),
    GuideItem("Personalização", "WzyPlay Wrapped & Mini-game", "Acompanhe suas estatísticas com card compartilhável em imagem e jogue o WzyRunner quando estiver offline.", Icons.Filled.BarChart, "wrapped"),
)

@Composable
fun GuideScreen(
    onNavigateAction: (String) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    var query by remember { mutableStateOf("") }
    var selectedChapter by remember { mutableStateOf("Todos") }
    val chapters = listOf("Todos", "A Loja", "Downloads", "Segurança", "Personalização")

    val filtered = remember(query, selectedChapter) {
        val q = normalizeSearch(query)
        GUIDE_ITEMS.filter { item ->
            val matchChap = selectedChapter == "Todos" || item.chapter == selectedChapter
            val matchQ = q.isEmpty() || normalizeSearch(item.title).contains(q) || normalizeSearch(item.body).contains(q)
            matchChap && matchQ
        }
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
                        Text("Conheça o WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold)
                        Text("Guia prático dos recursos", color = p.muted, fontSize = 12.sp)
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
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar recursos...") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(chapters) { chap ->
                        FilterChip(
                            selected = selectedChapter == chap,
                            onClick = {
                                WzySounds.tap()
                                selectedChapter = chap
                            },
                            label = { Text(chap) },
                        )
                    }
                }
            }

            items(filtered) { item ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth().clickable(enabled = item.actionId != null) {
                        WzySounds.tap()
                        item.actionId?.let(onNavigateAction)
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(color = p.heroStart, shape = RoundedCornerShape(14.dp)) {
                            Icon(item.icon, null, tint = p.primary, modifier = Modifier.padding(10.dp).size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(item.chapter.uppercase(), color = p.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text(item.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(item.body, color = p.muted, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                        if (item.actionId != null) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = p.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
