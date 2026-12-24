package com.wzyplay.store.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.WzyConfig
import com.wzyplay.store.platform.WzySounds
import kotlinx.coroutines.delay

@Composable
fun ExtrasScreen(
    bestScore: Int,
    onNewBestScore: (Int) -> Unit,
    onOpenUrl: (String) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current

    // WzyRunner offline mini-game state
    var playing by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var score by remember { mutableStateOf(0) }
    var localBest by remember(bestScore) { mutableStateOf(bestScore) }
    var playerY by remember { mutableStateOf(0f) } // 0 = ground, >0 = up
    var velocityY by remember { mutableStateOf(0f) }
    var obstacleX by remember { mutableStateOf(1.1f) } // normalized 0..1.1

    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var speed = 0.017f
        while (playing) {
            delay(16L)
            velocityY -= 0.0042f
            playerY = (playerY + velocityY).coerceAtLeast(0f)
            if (playerY == 0f && velocityY < 0f) velocityY = 0f

            obstacleX -= speed
            if (obstacleX < -0.1f) {
                obstacleX = 1.05f + (score % 3) * 0.08f
                score += 1
                speed = (0.017f + score * 0.0005f).coerceAtMost(0.036f)
                if (score > localBest) {
                    localBest = score
                    onNewBestScore(score)
                }
            }

            // Simple collision box check (player at x=0.16..0.24)
            if (obstacleX in 0.12f..0.24f && playerY < 0.24f) {
                playing = false
                gameOver = true
                WzySounds.pop()
            }
        }
    }

    fun jump() {
        if (!playing) {
            score = 0
            playerY = 0f
            velocityY = 0.068f
            obstacleX = 1.05f
            gameOver = false
            playing = true
            WzySounds.tap()
        } else if (playerY <= 0.02f) {
            velocityY = 0.072f
            WzySounds.tap()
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
                        Text("Comunidade & Mini-game", color = p.text, fontWeight = FontWeight.ExtraBold)
                        Text("Diversão offline e canais oficiais", color = p.muted, fontSize = 12.sp)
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
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.SportsEsports, null, tint = p.primary)
                                Text("WzyRunner (Offline)", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                            Text("Pontos: $score • Recorde: $localBest", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(p.bg)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { jump() },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val groundY = size.height * 0.82f
                                drawLine(
                                    color = p.border,
                                    start = Offset(0f, groundY),
                                    end = Offset(size.width, groundY),
                                    strokeWidth = 3f,
                                )
                                // Player cube
                                val pSize = size.height * 0.22f
                                val px = size.width * 0.16f
                                val py = groundY - pSize - (playerY * size.height * 0.72f)
                                drawRoundRect(
                                    color = p.primary,
                                    topLeft = Offset(px, py),
                                    size = Size(pSize, pSize),
                                    cornerRadius = CornerRadius(12f, 12f),
                                )
                                // Obstacle
                                val obsW = size.height * 0.14f
                                val obsH = size.height * 0.24f
                                val ox = obstacleX * size.width
                                drawRoundRect(
                                    color = p.muted,
                                    topLeft = Offset(ox, groundY - obsH),
                                    size = Size(obsW, obsH),
                                    cornerRadius = CornerRadius(8f, 8f),
                                )
                            }
                            if (!playing) {
                                Surface(color = p.surface.copy(alpha = 0.9f), shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, p.primary)) {
                                    Text(
                                        if (gameOver) "Fim de jogo ($score pts) • Toque para jogar de novo" else "Toque na tela para pular!",
                                        color = p.text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Comunidade WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth().clickable {
                        WzySounds.tap()
                        onOpenUrl(WzyConfig.WEBSITE_URL)
                    },
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.Language, null, tint = p.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Site oficial", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("wzyplay.pages.dev", color = p.muted, fontSize = 12.sp)
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = p.muted)
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth().clickable {
                        WzySounds.tap()
                        onOpenUrl("https://github.com/Theuuswzy/WzyPlay")
                    },
                ) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.Code, null, tint = p.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Repositório no GitHub", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Código-fonte, releases e sugestões", color = p.muted, fontSize = 12.sp)
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = p.muted)
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        WzySounds.tap()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Baixe o WzyPlay — loja Android independente com mais de 1.467 apps verificados: https://wzyplay.pages.dev/")
                        }
                        runCatching { context.startActivity(Intent.createChooser(shareIntent, "Compartilhar WzyPlay")) }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Indicar o WzyPlay para amigos", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
