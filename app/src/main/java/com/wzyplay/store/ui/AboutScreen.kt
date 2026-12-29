package com.wzyplay.store.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.BuildConfig
import com.wzyplay.store.data.WzyConfig
import com.wzyplay.store.platform.WzySounds

private val WzyFaqs = listOf(
    "De onde vêm os aplicativos?" to "Os APKs vêm diretamente dos repositórios oficiais no GitHub, GitLab e Codeberg, indexados diariamente pelo catálogo próprio do WzyPlay.",
    "Como funciona a verificação de segurança?" to "Todo APK baixado tem sua integridade verificada no aparelho e inspecionada pelo Guardian (permissões, assinatura e ABIs), além da consulta opcional no VirusTotal.",
    "Os anúncios são obrigatórios?" to "Não! O WzyPlay não tem anúncios invasivos. O botão 'Abasteça o WzyPlay' só carrega o Unity Ads quando você escolhe voluntariamente apoiar.",
    "Como atualizar o próprio WzyPlay?" to "Quando uma nova versão é publicada, o app avisa automaticamente e instala por cima sem perder seus favoritos.",
)

private data class HallBadge(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val unlocked: Boolean,
    val tint: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutWzyScreen(
    adsWatched: Int,
    installedCount: Int = 0,
    favoritesCount: Int = 0,
    downloadsCount: Int = 0,
    showBackButton: Boolean = true,
    onSupportAd: ((String) -> Unit) -> Unit,
    onOpenReleases: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
    onOpenGuardian: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenWrapped: () -> Unit = {},
    onOpenUrl: (String) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    var adMsg by remember { mutableStateOf<String?>(null) }
    var showFaqList by remember { mutableStateOf(false) }
    var expandedFaq by remember { mutableStateOf<Int?>(null) }
    var coinFlipped by remember { mutableStateOf(false) }
    var showHallOfFame by remember { mutableStateOf(false) }

    val adProgress = ((adsWatched % 3) / 3f).coerceIn(0f, 1f)
    val remaining = 3 - (adsWatched % 3)

    // Pulsing living aura behind the 3D coin
    val pulseTransition = rememberInfiniteTransition(label = "emblemPulse")
    val auraScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auraScale",
    )
    val coinRotation by animateFloatAsState(
        targetValue = if (coinFlipped) 180f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "coinFlip",
    )

    val badges = remember(adsWatched, installedCount, favoritesCount, downloadsCount) {
        listOf(
            HallBadge("Explorador WzyPlay", "Instalou ou sincronizou apps da loja", Icons.Filled.Explore, installedCount >= 1 || downloadsCount >= 1, Color(0xFF4CD964)),
            HallBadge("Colecionador", "Salvou 3 ou mais apps nos favoritos", Icons.Filled.Favorite, favoritesCount >= 3, Color(0xFFFF6B8B)),
            HallBadge("Caçador de Releases", "Realizou 5+ downloads pelo WzyPlay", Icons.Filled.DownloadDone, downloadsCount >= 5, Color(0xFF60A5FA)),
            HallBadge("Apoiador Oficial", "Apoiou o projeto assistindo 3+ anúncios", Icons.Filled.WorkspacePremium, adsWatched >= 3, Color(0xFFF59E0B)),
            HallBadge("Guardião da Loja", "Usa a v${BuildConfig.VERSION_NAME} com catálogo PT-BR", Icons.Filled.VerifiedUser, true, Color(0xFFA78BFA)),
        )
    }
    val unlockedCount = badges.count { it.unlocked }

    if (showHallOfFame) {
        ModalBottomSheet(
            onDismissRequest = { showHallOfFame = false },
            containerColor = p.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = Color(0xFFD9F99D), shape = CircleShape) {
                        Icon(Icons.Filled.EmojiEvents, null, tint = Color(0xFF1A2E05), modifier = Modifier.padding(10.dp).size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Salão da Fama", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                        Text("$unlockedCount de ${badges.size} selos desbloqueados", color = p.muted, fontSize = 12.sp)
                    }
                    FilledTonalButton(
                        onClick = {
                            showHallOfFame = false
                            onOpenWrapped()
                        },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text("Wrapped", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
                badges.forEach { badge ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (badge.unlocked) p.surfaceHigh else p.bg.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, if (badge.unlocked) badge.tint.copy(alpha = 0.5f) else p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                color = if (badge.unlocked) badge.tint.copy(alpha = 0.2f) else p.surface,
                                shape = CircleShape,
                            ) {
                                Icon(
                                    badge.icon,
                                    null,
                                    tint = if (badge.unlocked) badge.tint else p.muted,
                                    modifier = Modifier.padding(10.dp).size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(badge.title, color = if (badge.unlocked) p.text else p.muted, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(badge.subtitle, color = p.muted, fontSize = 12.sp)
                            }
                            Icon(
                                if (badge.unlocked) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                null,
                                tint = if (badge.unlocked) badge.tint else p.muted.copy(alpha = 0.5f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(p.bg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = p.text)
                    }
                } else {
                    Surface(color = p.primary, shape = CircleShape) {
                        Icon(Icons.Filled.PlayArrow, null, tint = p.onPrimary, modifier = Modifier.padding(8.dp).size(18.dp))
                    }
                }
                Text("Sobre o WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { WzySounds.tap(); onOpenGuide() }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Guia prático", tint = p.primary)
                }
                IconButton(onClick = { WzySounds.tap(); onOpenGuardian() }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.GppGood, contentDescription = "Guardian", tint = Color(0xFFFF6B8B))
                }
                IconButton(onClick = { WzySounds.tap(); onOpenSettings() }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Filled.Settings, contentDescription = "Configurações", tint = p.text)
                }
                Surface(
                    shape = CircleShape,
                    color = p.surfaceHigh,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.size(34.dp).clickable { WzySounds.tap(); onOpenWrapped() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("W", color = p.primary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }

        // Center 3D Living Developer Emblem (Theuswzy <-> Salão da Fama)
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    // Pulsing living aura
                    Box(
                        modifier = Modifier
                            .size(152.dp)
                            .scale(auraScale)
                            .clip(RoundedCornerShape(48.dp))
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        (if (coinFlipped) Color(0xFFD9F99D) else p.primary).copy(alpha = 0.28f),
                                        Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                    // Outer scalloped coin frame (12-lobe organic badge)
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .clip(scallopedBadgeShape(lobes = 12, depthFraction = 0.08f))
                            .background(p.surfaceHigh),
                    )
                    // 3D Flipping Scalloped Coin
                    val showingBack = coinRotation > 90f
                    Surface(
                        color = if (showingBack) Color(0xFFD9F99D) else p.primary,
                        shape = scallopedBadgeShape(lobes = 12, depthFraction = 0.08f),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .size(116.dp)
                            .graphicsLayer {
                                rotationY = coinRotation
                                cameraDistance = 14f * density
                            }
                            .clickable {
                                WzySounds.pop()
                                if (!coinFlipped) {
                                    coinFlipped = true
                                } else {
                                    showHallOfFame = true
                                }
                            },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (showingBack) rotationY = 180f
                                },
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (showingBack) {
                                Icon(Icons.Filled.EmojiEvents, null, tint = Color(0xFF1A2E05), modifier = Modifier.size(32.dp))
                                Text("Salão da", color = Color(0xFF1A2E05), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                Text("Fama", color = Color(0xFF1A2E05), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            } else {
                                Icon(Icons.Filled.AutoAwesome, null, tint = p.onPrimary, modifier = Modifier.size(30.dp))
                                Text("WzyPlay", color = p.onPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Text("$unlockedCount/${badges.size} selos", color = p.onPrimary.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Text(WzyConfig.DEVELOPER, color = p.text, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (coinFlipped) "Toque de novo para abrir o Salão da Fama" else "Toque no emblema para girar em 3D",
                    color = p.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Loja Android independente, rápida e 100% em português — sem rastreamento, com catálogo próprio atualizado diariamente.",
                    color = p.muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                OutlinedButton(
                    onClick = {
                        WzySounds.tap()
                        showHallOfFame = true
                    },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, p.border),
                ) {
                    Icon(Icons.Filled.EmojiEvents, null, tint = p.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ver meus selos ($unlockedCount/${badges.size})", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Resumo local do perfil: atividade do usuário sem exigir conta ou login.
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = p.surface,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.Person, null, tint = p.primary, modifier = Modifier.size(20.dp))
                        Text("Seu perfil WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Spacer(Modifier.weight(1f))
                        Text("Neste aparelho", color = p.muted, fontSize = 11.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ProfileMetric("Instalados", installedCount, Icons.Filled.Apps, Modifier.weight(1f))
                        ProfileMetric("Favoritos", favoritesCount, Icons.Filled.Favorite, Modifier.weight(1f))
                        ProfileMetric("Downloads", downloadsCount, Icons.Filled.Download, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("$unlockedCount de ${badges.size} selos conquistados", color = p.muted, fontSize = 12.sp)
                        TextButton(onClick = { WzySounds.tap(); onOpenWrapped() }) {
                            Text("Ver retrospectiva", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Conectar (4 geometric icon tiles)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Conectar", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ConnectGeoTile("GitHub", Icons.Filled.Code, Color(0xFF2E323C), CircleShape) {
                        WzySounds.tap(); onOpenUrl("https://github.com/Theuuswzy/WzyPlay")
                    }
                    ConnectGeoTile("Site", Icons.Filled.Language, Color(0xFF1F2B6B), RoundedCornerShape(18.dp)) {
                        WzySounds.tap(); onOpenUrl(WzyConfig.WEBSITE_URL)
                    }
                    ConnectGeoTile("Releases", Icons.Filled.NewReleases, Color(0xFF1A5A46), RoundedCornerShape(24.dp)) {
                        WzySounds.tap(); onOpenReleases()
                    }
                    ConnectGeoTile("Privacidade", Icons.Filled.VerifiedUser, Color(0xFF3E266B), RoundedCornerShape(14.dp)) {
                        WzySounds.tap(); onOpenUrl(WzyConfig.PRIVACY_URL)
                    }
                }
            }
        }

        // Apoie o WzyPlay (Wide purple support card with progress bar)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Apoie o WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF5A186B),
                    modifier = Modifier.fillMaxWidth().clickable {
                        WzySounds.tap()
                        onSupportAd { adMsg = it }
                    },
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
                                Icon(Icons.Filled.RocketLaunch, null, tint = Color.White, modifier = Modifier.padding(12.dp).size(24.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Abasteça o WzyPlay", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                Text(adMsg ?: "Apoie o projeto gratuitamente", color = Color.White.copy(alpha = 0.78f), fontSize = 13.sp)
                            }
                            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        LinearProgressIndicator(
                            progress = { adProgress },
                            color = Color(0xFFE0A3FF),
                            trackColor = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                        )
                        Text("$adsWatched assistidos • faltam $remaining para Apoiador", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    }
                }
            }
        }

        // Ajuda (2x1 Bento Cards: FAQ + Novidades)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Ajuda", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f).height(148.dp).clickable {
                            WzySounds.tap()
                            showFaqList = !showFaqList
                        },
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Surface(color = p.heroStart, shape = CircleShape) {
                                Icon(Icons.AutoMirrored.Filled.HelpOutline, null, tint = p.primary, modifier = Modifier.padding(10.dp).size(20.dp))
                            }
                            Column {
                                Text("Perguntas frequentes", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Segurança e dúvidas", color = p.muted, fontSize = 12.sp)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f).height(148.dp).clickable {
                            WzySounds.tap()
                            onOpenReleases()
                        },
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Surface(color = p.heroStart, shape = CircleShape) {
                                Icon(Icons.Filled.Verified, null, tint = p.primary, modifier = Modifier.padding(10.dp).size(20.dp))
                            }
                            Column {
                                Text("Novidades", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Notas de lançamento", color = p.muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Expandable FAQ accordion when tapped
        if (showFaqList) {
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
                        AnimatedVisibility(visible = open) {
                            Text(a, color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }
        }

        // Footer version pills
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(color = p.surfaceHigh, shape = RoundedCornerShape(999.dp)) {
                        Text("v${BuildConfig.VERSION_NAME}", color = p.text, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                    Surface(color = p.primary, shape = RoundedCornerShape(999.dp)) {
                        Text("Nativo", color = p.onPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                    Surface(color = p.heroStart, shape = RoundedCornerShape(999.dp)) {
                        Text("Fonte: Remoto", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                }
                Text("Desenvolvido por ${WzyConfig.DEVELOPER}", color = p.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ConnectGeoTile(
    label: String,
    icon: ImageVector,
    bgColor: Color,
    shape: Shape,
    onClick: () -> Unit,
) {
    val p = LocalWzyPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Surface(color = bgColor, shape = shape, modifier = Modifier.size(62.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
        Text(label, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}


@Composable
private fun ProfileMetric(
    label: String,
    value: Int,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val p = LocalWzyPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = p.surfaceHigh,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
            Text(value.toString(), color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
            Text(label, color = p.muted, fontSize = 10.sp, maxLines = 1)
        }
    }
}
