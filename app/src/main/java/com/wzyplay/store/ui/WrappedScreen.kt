package com.wzyplay.store.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.wzyplay.store.data.AppEntry
import com.wzyplay.store.data.DownloadRecord
import com.wzyplay.store.data.InstalledAppInfo
import com.wzyplay.store.platform.WzySounds
import java.io.File
import java.io.FileOutputStream

private fun shareWrappedCard(
    context: Context,
    accentArgb: Int,
    downloads: Int,
    installedCount: Int,
    favoritesCount: Int,
    topCategory: String,
    bestScore: Int,
): Result<Unit> = runCatching {
    val w = 1080
    val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFF080B10.toInt(), 0xFF0F2620.toInt(), Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC111823.toInt() }
    canvas.drawRoundRect(RectF(72f, 90f, w - 72f, h - 90f), 56f, 56f, cardPaint)

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = accentArgb
    }
    canvas.drawRoundRect(RectF(72f, 90f, w - 72f, h - 90f), 56f, 56f, strokePaint)

    val accentText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentArgb
        textSize = 44f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val titleText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF3F6FA.toInt()
        textSize = 84f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val statNum = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF3F6FA.toInt()
        textSize = 72f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val mutedText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF94A3B8.toInt()
        textSize = 36f
    }

    canvas.drawText("WZYPLAY WRAPPED", 136f, 210f, accentText)
    canvas.drawText("Meu Resumo", 136f, 310f, titleText)

    val rows = listOf(
        "$downloads" to "Downloads realizados",
        "$installedCount" to "Apps do catálogo instalados",
        "$favoritesCount" to "Apps favoritados",
        topCategory to "Categoria favorita",
        "$bestScore pts" to "Recorde no WzyRunner",
    )
    var y = 460f
    rows.forEach { (value, label) ->
        canvas.drawText(value, 136f, y, statNum)
        canvas.drawText(label, 136f, y + 46f, mutedText)
        y += 155f
    }

    canvas.drawText("wzyplay.pages.dev • por Theuswzy", 136f, h - 145f, accentText.apply { textSize = 34f })

    val outDir = File(context.cacheDir, "downloads").apply { mkdirs() }
    val outFile = File(outDir, "wzyplay_wrapped.png")
    FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Meu resumo no WzyPlay! Baixe em https://wzyplay.pages.dev/")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Compartilhar WzyPlay Wrapped"))
}

@Composable
fun WrappedScreen(
    apps: List<AppEntry>,
    history: List<DownloadRecord>,
    totalDownloads: Int = history.size,
    appDownloadCounts: Map<String, Int> = emptyMap(),
    favorites: Set<String>,
    installed: Map<String, InstalledAppInfo>,
    adsWatched: Int,
    bestGameScore: Int,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    var shareMsg by remember { mutableStateOf<String?>(null) }
    var storyVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { storyVisible = true }

    val topCategory = remember(apps, favorites, installed, history) {
        val favApps = apps.filter { favorites.contains(it.id.ifBlank { it.name }) || installed.containsKey(it.packageName) }
        favApps.groupingBy { it.category.ifBlank { "Utilitários" } }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key ?: "Utilitários"
    }

    val effectiveDownloads = maxOf(totalDownloads, history.size)
    val topDownloadedApp = remember(history, appDownloadCounts, apps) {
        val byId = appDownloadCounts.maxByOrNull { it.value }?.key
        val resolvedName = byId?.let { id ->
            apps.firstOrNull { it.id == id || it.name == id }?.name
                ?: history.firstOrNull { it.appId == id }?.appName
        }
        resolvedName ?: history.groupingBy { it.appName }.eachCount().maxByOrNull { it.value }?.key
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
                title = { Text("WzyPlay Wrapped", color = p.text, fontWeight = FontWeight.ExtraBold) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                AnimatedVisibility(
                    visible = storyVisible,
                    enter = fadeIn(animationSpec = tween(650)) + slideInVertically(
                        initialOffsetY = { it / 5 }, animationSpec = tween(650)
                    ),
                ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.5.dp, p.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(p.heroStart, p.surface)))
                            .padding(24.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("SEU RESUMO NO WZYPLAY", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Explorador oficial", color = p.text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Categoria #1: $topCategory", color = p.muted, fontSize = 14.sp)
                            Text(
                                topDownloadedApp?.let { "Seu app destaque: $it" } ?: "Sua jornada começa no próximo download.",
                                color = p.text.copy(alpha = 0.88f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                WrappedStatBox("$effectiveDownloads", "Downloads", Modifier.weight(1f))
                                WrappedStatBox("${installed.size}", "Instalados", Modifier.weight(1f))
                                WrappedStatBox("${favorites.size}", "Favoritos", Modifier.weight(1f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                WrappedStatBox("$adsWatched", "Apoios", Modifier.weight(1f))
                                WrappedStatBox("$bestGameScore", "WzyRunner", Modifier.weight(1f))
                            }
                        }
                    }
                }
                }
            }

            item {
                AnimatedVisibility(
                    visible = storyVisible,
                    enter = fadeIn(animationSpec = tween(850, delayMillis = 180)) + slideInVertically(
                        initialOffsetY = { it / 4 }, animationSpec = tween(850, delayMillis = 180)
                    ),
                ) {
                Button(
                    onClick = {
                        WzySounds.success()
                        shareWrappedCard(
                            context = context,
                            accentArgb = p.primary.toArgb(),
                            downloads = effectiveDownloads,
                            installedCount = installed.size,
                            favoritesCount = favorites.size,
                            topCategory = topCategory,
                            bestScore = bestGameScore,
                        ).onFailure { shareMsg = "Erro ao compartilhar: ${it.message}" }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Compartilhar card como imagem", fontWeight = FontWeight.Bold)
                }
                shareMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun WrappedStatBox(value: String, label: String, modifier: Modifier = Modifier) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = p.bg.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, p.border),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val numeric = value.takeWhile { it.isDigit() }.toIntOrNull()
            val animatedValue by animateIntAsState(targetValue = numeric ?: 0, animationSpec = tween(900), label = "wrapped-stat")
            Text(
                if (numeric != null) value.replaceFirst(numeric.toString(), animatedValue.toString()) else value,
                color = p.primary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold
            )
            Text(label, color = p.muted, fontSize = 11.sp)
        }
    }
}
