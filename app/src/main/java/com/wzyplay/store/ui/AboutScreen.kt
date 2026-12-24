package com.wzyplay.store.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.wzyplay.store.BuildConfig
import com.wzyplay.store.data.WzyConfig

private val WzyFaqs = listOf(
    "De onde vêm os aplicativos?" to "Os APKs vêm diretamente dos repositórios oficiais no GitHub, GitLab e Codeberg, indexados diariamente pelo catálogo próprio do WzyPlay.",
    "Como funciona a verificação de segurança?" to "Todo APK baixado tem seu hash SHA-256 calculado no aparelho e inspecionado pelo ApkInspector (permissões, assinatura e ABIs), além da consulta opcional no VirusTotal.",
    "Os anúncios são obrigatórios?" to "Não! O WzyPlay não tem anúncios invasivos. O botão 'Abasteça o WzyPlay' só carrega o Unity Ads quando você escolhe voluntariamente apoiar.",
    "Como atualizar o próprio WzyPlay?" to "Quando uma nova versão é publicada, o app exibe um aviso no topo da tela inicial e instala por cima sem perder seus favoritos.",
)

@Composable
fun AboutWzyScreen(
    adsWatched: Int,
    onSupportAd: ((String) -> Unit) -> Unit,
    onOpenUrl: (String) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    var adMsg by remember { mutableStateOf<String?>(null) }
    var expandedFaq by remember { mutableStateOf<Int?>(null) }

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
                title = { Text("Sobre o WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(color = p.heroStart, shape = CircleShape) {
                        Icon(Icons.Filled.PlayArrow, null, tint = p.primary, modifier = Modifier.padding(22.dp).size(42.dp))
                    }
                    Text("WzyPlay", color = p.text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Desenvolvido por ${WzyConfig.DEVELOPER}", color = p.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Loja Android própria, rápida, leve e 100% em português — com catálogo aberto, inspeção de pacotes e atualizações diretas.",
                        color = p.muted,
                        fontSize = 13.sp,
                    )
                }
            }

            // Connect row
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f).clickable { onOpenUrl(WzyConfig.DATA_REPO_URL) },
                    ) {
                        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.Code, null, tint = p.primary)
                            Text("GitHub", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f).clickable { onOpenUrl(WzyConfig.WEBSITE_URL) },
                    ) {
                        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.Language, null, tint = p.primary)
                            Text("Site", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f).clickable { onOpenUrl(WzyConfig.PRIVACY_URL) },
                    ) {
                        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Filled.VerifiedUser, null, tint = p.primary)
                            Text("Privacidade", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            // Support card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = p.heroStart,
                    border = BorderStroke(1.dp, p.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().clickable { onSupportAd { adMsg = it } },
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Abasteça o WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(adMsg ?: "$adsWatched anúncio(s) assistidos • toque para apoiar gratuitamente", color = p.primary, fontSize = 12.sp)
                    }
                }
            }

            // FAQ section
            item {
                Text("Perguntas frequentes", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            }
            items(WzyFaqs.size) { idx ->
                val (q, a) = WzyFaqs[idx]
                val open = expandedFaq == idx
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth().clickable { expandedFaq = if (open) null else idx },
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(q, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        if (open) {
                            Text(a, color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }

            // Release notes
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Novidades da versão ${BuildConfig.VERSION_NAME}", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "• Auto-atualização em segundo plano com notificação do Android\n" +
                                "• Catálogo próprio com 1.467+ aplicativos (Android, TV e PC)\n" +
                                "• WzyPlay IA + Guardian (exportar APK e auditoria de permissões)\n" +
                                "• 6 ícones alternativos do app + 5 temas + 4 paletas\n" +
                                "• Suporte a .apks/.xapk, SHA-256 e downloads retomáveis",
                            color = p.muted,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text("v${BuildConfig.VERSION_NAME}") })
                    AssistChip(onClick = {}, label = { Text("Nativo") })
                    AssistChip(onClick = {}, label = { Text("Fonte: Remoto") })
                }
            }
        }
    }
}
