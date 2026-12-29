package com.wzyplay.store.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.wzyplay.store.data.*
import com.wzyplay.store.platform.*
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Forma recortada em 12 pétalas suaves (estilo moeda/selo orgânico) usada tanto
 * no emblema 3D do Perfil quanto no anel animado durante downloads.
 */
fun scallopedBadgeShape(lobes: Int = 12, depthFraction: Float = 0.075f): Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val baseR = minOf(cx, cy) * (1f - depthFraction)
    val amp = minOf(cx, cy) * depthFraction
    val steps = 180
    for (i in 0..steps) {
        val theta = (2.0 * PI * i / steps)
        val r = baseR + amp * cos(lobes * theta).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Barra de progresso ondulada animada (estilo Material 3 Expressive) para o botão de download fixo.
 */
@Composable
fun WavyDownloadProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.28f),
) {
    val reducedMotion = LocalWzyReducedMotion.current
    val transition = rememberInfiniteTransition(label = "wavyProgress")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (reducedMotion) 0f else (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )
    val clamped = progress.coerceIn(0f, 1f)

    Canvas(modifier = modifier.height(14.dp)) {
        val midY = size.height / 2f
        val fillX = (size.width * clamped).coerceAtLeast(8f)

        // Track line ahead of wave
        if (fillX < size.width) {
            drawLine(
                color = trackColor,
                start = Offset(fillX + 4f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = activeColor,
                radius = 2.4.dp.toPx(),
                center = Offset(size.width - 2.dp.toPx(), midY),
            )
        }

        // Animated sine wave up to fillX
        val path = Path()
        val amp = 3.2.dp.toPx()
        val wavelength = 24.dp.toPx()
        var x = 0f
        var first = true
        while (x <= fillX) {
            val y = midY + sin((x / wavelength) * 2f * PI.toFloat() - phase) * amp
            if (first) {
                path.moveTo(x, y)
                first = false
            } else {
                path.lineTo(x, y)
            }
            x += 3f
        }
        drawPath(
            path = path,
            color = activeColor,
            style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpressiveAppDetailScreen(
    app: AppEntry,
    relatedApps: List<AppEntry>,
    installedInfo: InstalledAppInfo?,
    activeDownload: ActiveDownload?,
    isFavorite: Boolean,
    isUpdateIgnored: Boolean,
    vtApiKey: String,
    onToggleFavorite: () -> Unit,
    onToggleIgnoreUpdate: () -> Unit,
    onHideApp: () -> Unit,
    onOpenDeveloper: (String) -> Unit,
    onStartBackgroundDownload: (AppEntry) -> Unit,
    onCancelBackgroundDownload: (String) -> Unit,
    onDownloadRecorded: (DownloadRecord) -> Unit,
    onOpenRelated: (AppEntry) -> Unit,
    repo: CatalogRepository,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val reducedMotion = LocalWzyReducedMotion.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var resolving by remember(app.id) { mutableStateOf(false) }
    var allReleases by remember(app.id) { mutableStateOf<List<ResolvedRelease>>(emptyList()) }
    var selectedReleaseIdx by remember(app.id) { mutableStateOf(0) }
    var variants by remember(app.id) { mutableStateOf<List<ResolvedApk>>(emptyList()) }
    var selectedVariant by remember(app.id) { mutableStateOf<ResolvedApk?>(null) }

    var localDownloading by remember(app.id) { mutableStateOf(false) }
    var localProgress by remember(app.id) { mutableStateOf(0f) }
    var downloadedFile by remember(app.id) { mutableStateOf<File?>(null) }
    var lastSha256 by remember(app.id) { mutableStateOf(app.sha256.takeIf { it.isNotBlank() }) }
    var inspection by remember(app.id) { mutableStateOf<ApkInspectionReport?>(null) }
    var vtStatus by remember(app.id) { mutableStateOf<String?>(null) }
    var vtChecking by remember(app.id) { mutableStateOf(false) }

    var fullscreenIndex by remember { mutableStateOf<Int?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showVersionSheet by remember { mutableStateOf(false) }
    var showInspectSheet by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var descExpanded by remember(app.id) { mutableStateOf(false) }
    var notesExpanded by remember(app.id) { mutableStateOf(false) }

    var translatedDesc by remember(app.id, app.description) { mutableStateOf(app.description) }
    var translatedNotes by remember(app.id) { mutableStateOf<String?>(null) }

    val resolved = selectedVariant ?: variants.firstOrNull()
    val isDownloading = localDownloading || (activeDownload != null && activeDownload.status == "Baixando")
    val liveProgress = when {
        localDownloading -> localProgress
        activeDownload != null && activeDownload.status == "Baixando" -> activeDownload.progress
        else -> 0f
    }

    // Check if an APK for this app is already cached locally
    LaunchedEffect(app.id, resolved?.fileName, activeDownload?.status) {
        val dlDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads")
        val targetName = resolved?.fileName
        val existing = if (!targetName.isNullOrBlank()) {
            File(dlDir, targetName).takeIf { it.exists() && it.length() > 1024 }
        } else null
        if (existing != null) {
            downloadedFile = existing
        }
    }

    LaunchedEffect(app) {
        resolving = true
        vtStatus = null
        selectedReleaseIdx = 0
        lastSha256 = app.sha256.takeIf { it.isNotBlank() }
        repo.resolveAllReleases(app)
            .onSuccess { rels ->
                allReleases = rels
                val bestIdx = rels.indexOfFirst { !it.isPrerelease }.takeIf { it >= 0 } ?: 0
                selectedReleaseIdx = bestIdx
                val first = rels.getOrNull(bestIdx)
                if (first != null) {
                    variants = first.variants
                    selectedVariant = first.preferred
                }
            }
        resolving = false
    }

    LaunchedEffect(app.id, app.description) {
        if (app.description.isNotBlank() && !AutoTranslator.looksPortuguese(app.description)) {
            translatedDesc = AutoTranslator.ensurePortuguese(repo.client, app.description)
        }
    }

    LaunchedEffect(resolved?.notes) {
        val rawNotes = resolved?.notes.orEmpty()
        if (rawNotes.isBlank()) {
            translatedNotes = null
        } else {
            val clean = formatReleaseNotes(rawNotes)
            translatedNotes = if (AutoTranslator.looksPortuguese(clean)) clean else AutoTranslator.ensurePortuguese(repo.client, clean)
        }
    }

    fun startLocalDownloadAndOptionallyInspect(inspectOnly: Boolean) {
        val target = resolved ?: return
        scope.launch {
            localDownloading = true
            localProgress = 0f
            WzySounds.pop()
            ApkInstaller.downloadApk(
                context = context,
                client = repo.client,
                url = target.downloadUrl,
                fileName = target.fileName,
                wifiOnly = LocalPrefs(context).isWifiOnly(),
                onProgress = { prog ->
                    localProgress = prog
                    WzyDownloadNotifier.showProgress(context, app.id.ifBlank { app.name }, app.name, prog)
                },
            ).onSuccess { dl ->
                WzyDownloadNotifier.showComplete(context, app.id.ifBlank { app.name }, app.name)
                WzySounds.success()
                downloadedFile = dl.file
                lastSha256 = dl.sha256
                ApkInspector.inspect(context, dl.file).onSuccess { inspection = it }
                onDownloadRecorded(
                    DownloadRecord(
                        appId = app.id.ifBlank { app.name },
                        appName = app.name,
                        versionName = target.versionName,
                        fileName = target.fileName,
                        sha256 = dl.sha256,
                        timestampMs = System.currentTimeMillis(),
                    ),
                )
                if (!inspectOnly) {
                    snackbarHostState.showSnackbar("Pronto para instalar (${ApkInstaller.formatBytes(dl.sizeBytes)})")
                }
            }.onFailure { err ->
                WzyDownloadNotifier.dismiss(context, app.id.ifBlank { app.name })
                snackbarHostState.showSnackbar(err.message ?: "Falha no download.")
            }
            localDownloading = false
        }
    }

    fun triggerInstallNow(file: File) {
        scope.launch {
            WzySounds.tap()
            val prefsLocal = LocalPrefs(context)
            val silentDone = if (prefsLocal.isSilentInstallEnabled() && file.name.endsWith(".apk", ignoreCase = true) && SilentInstallBridge.canInstallSilently(context)) {
                SilentInstallBridge.trySilentInstallApk(context, file).onSuccess {
                    WzySounds.success()
                    runCatching { file.delete() }
                    downloadedFile = null
                    snackbarHostState.showSnackbar("Instalado silenciosamente • APK limpo")
                }.isSuccess
            } else false

            if (!silentDone) {
                BundleInstaller.installPackageOrBundle(context, file)
                    .onFailure { snackbarHostState.showSnackbar("Erro ao abrir instalador: ${it.message}") }
            }
        }
    }

    // Rotating scalloped ring while downloading
    val spinTransition = rememberInfiniteTransition(label = "dlRingSpin")
    val ringRotation by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (reducedMotion) 0f else 360f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing)),
        label = "ringAngle",
    )

    // Fullscreen Lightbox
    if (fullscreenIndex != null && app.screenshots.isNotEmpty()) {
        val shots = app.screenshots.take(8)
        val pagerState = rememberPagerState(
            initialPage = fullscreenIndex!!.coerceIn(0, shots.lastIndex),
            pageCount = { shots.size },
        )
        Dialog(
            onDismissRequest = { fullscreenIndex = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.97f))) {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = shots[page],
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(20.dp),
                        )
                    }
                }
                Surface(
                    color = p.surface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 24.dp),
                ) {
                    Text("${pagerState.currentPage + 1} / ${shots.size}", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                IconButton(
                    onClick = { fullscreenIndex = null },
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = p.text)
                }
            }
        }
    }

    // Sheet: Escolher versão
    if (showVersionSheet) {
        ModalBottomSheet(onDismissRequest = { showVersionSheet = false }, containerColor = p.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(color = p.primary.copy(alpha = 0.18f), shape = CircleShape) {
                        Icon(Icons.Filled.History, null, tint = p.primary, modifier = Modifier.padding(10.dp).size(22.dp))
                    }
                    Column {
                        Text("Escolher versão", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                        Text("Escolha seu canal de lançamento", color = p.muted, fontSize = 12.sp)
                    }
                }
                val latestStableIdx = allReleases.indexOfFirst { !it.isPrerelease }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(allReleases) { idx, rel ->
                        val active = idx == selectedReleaseIdx
                        val isRecommendedStable = idx == latestStableIdx
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) p.heroStart else p.surfaceHigh,
                            border = BorderStroke(1.dp, if (active) p.primary else p.border),
                            modifier = Modifier.fillMaxWidth().clickable {
                                WzySounds.tap()
                                selectedReleaseIdx = idx
                                variants = rel.variants
                                selectedVariant = rel.preferred
                                downloadedFile = null
                                showVersionSheet = false
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(rel.versionName.ifBlank { "v${idx + 1}" }, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        val badgeColor = when (rel.channel) {
                                            "ESTÁVEL" -> Color(0xFF065F46)
                                            "BETA" -> Color(0xFF9A3412)
                                            "ALPHA" -> Color(0xFF7E22CE)
                                            else -> Color(0xFF1E3A8A)
                                        }
                                        Surface(
                                            color = badgeColor,
                                            shape = RoundedCornerShape(6.dp),
                                        ) {
                                            Text(
                                                rel.channel,
                                                color = Color.White,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (isRecommendedStable) {
                                            Surface(color = p.primary.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                                                Text(
                                                    "★ RECOMENDADA",
                                                    color = p.primary,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 9.sp,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                    val sizeLabel = ApkInstaller.formatBytes(rel.preferred.sizeBytes)
                                    val dateStr = rel.publishedAt.take(10).takeIf { it.isNotBlank() }
                                    Text(
                                        listOfNotNull(dateStr, "${rel.variants.size} APK(s)", sizeLabel).joinToString(" • "),
                                        color = p.muted,
                                        fontSize = 12.sp,
                                    )
                                }
                                Icon(
                                    if (active) Icons.Filled.Check else Icons.Filled.ChevronRight,
                                    null,
                                    tint = if (active) p.primary else p.muted,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    // Sheet: Inspecionar pacote
    if (showInspectSheet) {
        ModalBottomSheet(onDismissRequest = { showInspectSheet = false }, containerColor = p.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = p.primary.copy(alpha = 0.16f), shape = CircleShape) {
                        Icon(Icons.Filled.Science, null, tint = p.primary, modifier = Modifier.padding(10.dp).size(20.dp))
                    }
                    Column {
                        Text("Inspecionar pacote", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                        Text(
                            if (downloadedFile != null) "Do APK que você baixou" else "${app.name} ${resolved?.versionName ?: app.displayVersion}",
                            color = p.muted,
                            fontSize = 12.sp,
                        )
                    }
                }

                if (inspection != null) {
                    val rep = inspection!!
                    Surface(shape = RoundedCornerShape(18.dp), color = p.surfaceHigh, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("SDK: min ${rep.minSdk} • target ${rep.targetSdk}", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("ABIs: ${rep.abis.joinToString(", ").ifBlank { "Universal" }}", color = p.muted, fontSize = 12.sp)
                            Text(
                                when (rep.signatureMatchesInstalled) {
                                    true -> "✓ Assinatura compatível com o app instalado"
                                    false -> "⚠ Assinatura diferente do app instalado"
                                    null -> "App ainda não instalado neste aparelho"
                                },
                                color = if (rep.signatureMatchesInstalled == false) MaterialTheme.colorScheme.error else p.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                if (rep.sensitivePermissions.isEmpty()) "Permissões sensíveis: nenhuma (${rep.permissions.size} total)"
                                else "Permissões sensíveis (${rep.sensitivePermissions.size}/${rep.permissions.size}): ${rep.sensitivePermissions.joinToString(", ") { it.substringAfterLast('.') }}",
                                color = p.muted,
                                fontSize = 12.sp,
                            )
                            lastSha256?.let { hash ->
                                Text("SHA-256: ${hash.take(28)}...", color = p.muted, fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    AppIconBox(app = app, size = 64)
                    Text("Veja o que há por dentro antes de instalar", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
                    val sz = resolved?.let { ApkInstaller.formatBytes(it.sizeBytes) } ?: "este pacote"
                    Text(
                        "O WzyPlay baixa esta versão ($sz), analisa permissões e assinatura direto no celular e guarda o arquivo. Depois, instalar usa esse mesmo download.",
                        color = p.muted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp,
                    )
                    Button(
                        enabled = !isDownloading && resolved != null,
                        onClick = {
                            if (downloadedFile != null) {
                                scope.launch {
                                    ApkInspector.inspect(context, downloadedFile!!).onSuccess { inspection = it }
                                }
                            } else {
                                startLocalDownloadAndOptionallyInspect(inspectOnly = true)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Filled.Science, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isDownloading) "Baixando ${(liveProgress * 100).toInt()}%..." else "Baixar e inspecionar", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    // Sheet: Info do app
    if (showInfoSheet) {
        ModalBottomSheet(onDismissRequest = { showInfoSheet = false }, containerColor = p.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Informações do aplicativo", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                Text("Desenvolvedor: ${app.author.ifBlank { "Open Source" }}", color = p.text, fontSize = 14.sp)
                if (app.packageName.isNotBlank()) Text("Pacote: ${app.packageName}", color = p.muted, fontSize = 13.sp)
                Text("Categoria: ${app.category.ifBlank { "Geral" }} • Plataforma: ${app.platform.ifBlank { "Android" }}", color = p.muted, fontSize = 13.sp)
                resolved?.let {
                    Text("Arquivo: ${it.fileName} (${it.abiLabel}) • ${ApkInstaller.formatBytes(it.sizeBytes)}", color = p.muted, fontSize = 13.sp)
                }
                lastSha256?.let { hash ->
                    Surface(shape = RoundedCornerShape(14.dp), color = p.surfaceHigh, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("SHA-256", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                TextButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", hash))
                                    scope.launch { snackbarHostState.showSnackbar("SHA-256 copiado!") }
                                }) { Text("Copiar", fontSize = 11.sp) }
                            }
                            Text(hash, color = p.muted, fontSize = 11.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    Scaffold(
        containerColor = p.bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                title = { },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = p.text)
                    }
                },
                actions = {
                    IconButton(onClick = { WzySounds.tap(); onToggleFavorite() }) {
                        Icon(
                            if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favoritar",
                            tint = if (isFavorite) p.primary else p.text,
                        )
                    }
                    IconButton(onClick = {
                        WzySounds.tap()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Confira ${app.name} no WzyPlay: ${app.repoUrl.ifBlank { WzyConfig.WEBSITE_URL }}")
                        }
                        runCatching { context.startActivity(Intent.createChooser(shareIntent, "Compartilhar ${app.name}")) }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "Compartilhar", tint = p.text)
                    }
                    Box {
                        IconButton(onClick = { WzySounds.tap(); showOverflowMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Mais opções", tint = p.text)
                        }
                        DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (isUpdateIgnored) "Voltar a avisar atualizações" else "Ignorar atualizações") },
                                leadingIcon = { Icon(Icons.Filled.NotificationsOff, null) },
                                onClick = { showOverflowMenu = false; onToggleIgnoreUpdate() },
                            )
                            DropdownMenuItem(
                                text = { Text("Ocultar este app da loja") },
                                leadingIcon = { Icon(Icons.Filled.VisibilityOff, null) },
                                onClick = { showOverflowMenu = false; onHideApp(); onBack() },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            // Sticky Expressive Bottom Bar (Baixar -> Wavy Progress + X -> Instalar agora + Trash -> Abrir + Trash)
            Surface(
                color = p.bg.copy(alpha = 0.96f),
                shadowElevation = 12.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    val barState = when {
                        isDownloading -> "downloading"
                        downloadedFile != null -> "ready"
                        installedInfo != null && app.packageName.isNotBlank() -> "installed"
                        else -> "idle"
                    }

                    AnimatedContent(
                        targetState = barState,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "bottomActionBar",
                    ) { state ->
                        when (state) {
                            "downloading" -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = p.primary.copy(alpha = 0.24f),
                                        border = BorderStroke(1.dp, p.primary.copy(alpha = 0.5f)),
                                        modifier = Modifier.weight(1f).height(52.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            WavyDownloadProgressBar(
                                                progress = liveProgress,
                                                activeColor = p.primary,
                                                trackColor = p.muted.copy(alpha = 0.35f),
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                "${(liveProgress * 100).toInt()}%",
                                                color = p.text,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = p.surfaceHigh,
                                        border = BorderStroke(1.dp, p.border),
                                        modifier = Modifier.size(52.dp).clickable {
                                            WzySounds.tap()
                                            localDownloading = false
                                            onCancelBackgroundDownload(app.id.ifBlank { app.name })
                                        },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.Close, contentDescription = "Cancelar", tint = p.text)
                                        }
                                    }
                                }
                            }
                            "ready" -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = { downloadedFile?.let { triggerInstallNow(it) } },
                                        modifier = Modifier.weight(1f).height(52.dp),
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Icon(Icons.Filled.InstallMobile, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Instalar agora", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = p.surfaceHigh,
                                        border = BorderStroke(1.dp, p.border),
                                        modifier = Modifier.size(52.dp).clickable {
                                            WzySounds.tap()
                                            runCatching { downloadedFile?.delete() }
                                            downloadedFile = null
                                            scope.launch { snackbarHostState.showSnackbar("APK apagado do cache") }
                                        },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Apagar APK", tint = p.text)
                                        }
                                    }
                                }
                            }
                            "installed" -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            WzySounds.tap()
                                            runCatching {
                                                context.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                                                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    context.startActivity(it)
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(52.dp),
                                        shape = RoundedCornerShape(999.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Abrir", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            WzySounds.tap()
                                            if (selectedReleaseIdx == 0) {
                                                onStartBackgroundDownload(app)
                                            } else {
                                                startLocalDownloadAndOptionallyInspect(inspectOnly = false)
                                            }
                                        },
                                        modifier = Modifier.size(52.dp),
                                    ) {
                                        Icon(Icons.Filled.Download, contentDescription = "Atualizar / Reinstalar")
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = p.surfaceHigh,
                                        border = BorderStroke(1.dp, p.border),
                                        modifier = Modifier.size(52.dp).clickable {
                                            WzySounds.tap()
                                            runCatching {
                                                val uninstallIntent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(uninstallIntent)
                                            }
                                        },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Desinstalar", tint = p.text)
                                        }
                                    }
                                }
                            }
                            else -> {
                                Button(
                                    enabled = !resolving && resolved != null,
                                    onClick = {
                                        WzySounds.pop()
                                        if (selectedReleaseIdx == 0 && variants.size <= 1) {
                                            onStartBackgroundDownload(app)
                                        } else {
                                            startLocalDownloadAndOptionallyInspect(inspectOnly = false)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(52.dp),
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (resolving) "Verificando release..." else "Baixar", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. App Header with rotating scalloped ring while downloading
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
                        if (isDownloading) {
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .rotate(ringRotation)
                                    .clip(scallopedBadgeShape(lobes = 12, depthFraction = 0.08f))
                                    .background(p.primary.copy(alpha = 0.25f)),
                            )
                        }
                        AppIconBox(app = app, size = 70)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(app.name, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 23.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.clickable {
                                if (app.author.isNotBlank()) {
                                    WzySounds.tap()
                                    onOpenDeveloper(app.author)
                                }
                            },
                        ) {
                            Text(app.author.ifBlank { "Open Source" }, color = p.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Icon(Icons.Filled.Verified, null, tint = p.primary, modifier = Modifier.size(15.dp))
                        }
                        val starsLabel = formatStars(app.stars)
                        val dlLabel = if (app.downloadCount >= 1000) "${formatStars(app.downloadCount.toInt())} downloads"
                            else if (app.downloadCount > 0) "${app.downloadCount} downloads" else ""
                        val statsLine = listOfNotNull(
                            starsLabel.takeIf { it.isNotBlank() }?.let { "★ $it estrelas" },
                            dlLabel.takeIf { it.isNotBlank() },
                            app.category.takeIf { it.isNotBlank() },
                        ).joinToString(" • ")
                        if (statsLine.isNotBlank()) {
                            Text(statsLine, color = p.muted, fontSize = 12.sp)
                        }
                        // Live status line
                        when {
                            isDownloading -> Text("Baixando ${(liveProgress * 100).toInt()}%", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            downloadedFile != null -> Text("✓ Pronto para instalar", color = Color(0xFF34D399), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            installedInfo != null -> Text("✓ Instalado • v${installedInfo.versionName}", color = Color(0xFF34D399), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 2. 4-Column Interactive Metadata Row (Versão ▾ | Tamanho | Android | Inspecionar)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Versão (abre bottom sheet)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = allReleases.isNotEmpty()) {
                                WzySounds.tap()
                                showVersionSheet = true
                            }
                            .padding(vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                (resolved?.versionName ?: app.displayVersion).ifBlank { "—" }.take(10),
                                color = p.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (allReleases.size > 1) {
                                Icon(Icons.Filled.KeyboardArrowDown, null, tint = p.muted, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text("Versão", color = p.muted, fontSize = 11.sp)
                    }

                    // Tamanho (mostra instantaneamente do catálogo pré-indexado ou da release)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                        val displaySize = when {
                            resolved != null && resolved.sizeBytes > 0L -> ApkInstaller.formatBytes(resolved.sizeBytes)
                            app.sizeBytes > 0L -> ApkInstaller.formatBytes(app.sizeBytes)
                            app.size.isNotBlank() -> app.size
                            else -> "—"
                        }
                        Text(
                            displaySize,
                            color = p.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                        Text("Tamanho", color = p.muted, fontSize = 11.sp)
                    }

                    // Plataforma
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Icon(
                            when {
                                app.platform.contains("TV", true) -> Icons.Filled.Tv
                                app.platform.contains("PC", true) -> Icons.Filled.Computer
                                else -> Icons.Filled.Android
                            },
                            null,
                            tint = p.text,
                            modifier = Modifier.size(19.dp),
                        )
                        Text(app.platform.ifBlank { "Android" }, color = p.muted, fontSize = 11.sp)
                    }

                    // Inspecionar (abre bottom sheet)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                WzySounds.tap()
                                showInspectSheet = true
                            }
                            .padding(vertical = 6.dp),
                    ) {
                        Icon(Icons.Filled.Science, null, tint = p.primary, modifier = Modifier.size(19.dp))
                        Text("Inspecionar", color = p.muted, fontSize = 11.sp)
                    }
                }
            }

            // 3. Smart Multi-APK / Flavor & ABI Selector (identifica cada app/variante e estabilidade)
            if (variants.size > 1) {
                item {
                    val currentRelPre = allReleases.getOrNull(selectedReleaseIdx)?.isPrerelease == true
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Pacotes nesta release (${variants.size} APKs) — toque para escolher",
                            color = p.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(variants, key = { it.downloadUrl }) { v ->
                                val flavor = remember(v.fileName, app.name) { identifyApkFlavor(v.fileName, app.name) }
                                val apkBeta = remember(v.fileName, currentRelPre) { isApkPrerelease(v.fileName, currentRelPre) }
                                val stabTag = if (apkBeta) "BETA" else "ESTÁVEL"
                                val isSelected = selectedVariant?.downloadUrl == v.downloadUrl
                                val isRecommended = variants.firstOrNull()?.downloadUrl == v.downloadUrl &&
                                    isAbiCompatibleWithDevice(v.abiLabel)
                                val labelText = buildString {
                                    append(if (flavor.equals(v.abiLabel, ignoreCase = true)) v.abiLabel else "$flavor (${v.abiLabel})")
                                    append(" • $stabTag • ${ApkInstaller.formatBytes(v.sizeBytes)}")
                                    if (isRecommended) append(" • RECOMENDADO")
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { WzySounds.tap(); selectedVariant = v; downloadedFile = null },
                                    label = { Text(labelText, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                )
                            }
                        }
                    }
                }
            }

            // Experience 2.0: richer app identity and verified catalog facts.
            item {
                WzyReveal {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        WzySectionHeading(
                            title = "Sobre o aplicativo",
                            subtitle = "Informações disponíveis na ficha do catálogo",
                        )
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = p.surface,
                            border = BorderStroke(1.dp, p.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (app.category.isNotBlank()) WzyInfoChip(app.category)
                                    if (app.platform.isNotBlank()) WzyInfoChip(app.platform, tint = p.muted)
                                }
                                val facts = listOf(
                                    "Versão" to app.displayVersion,
                                    "Desenvolvedor" to app.author,
                                    "Pacote" to app.packageName,
                                    "Tamanho" to app.size,
                                    "Origem" to app.source,
                                ).filter { it.second.isNotBlank() }
                                facts.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        pair.forEach { (label, value) ->
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(label, color = p.muted, fontSize = 11.sp)
                                                Text(value, color = p.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Horizontal Screenshots Strip
            if (app.screenshots.isNotEmpty()) {
                item {
                    WzyReveal {
                        WzySectionHeading(
                            title = "Capturas de tela",
                            subtitle = "Toque em uma imagem para ampliar",
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(app.screenshots.take(8)) { idx, img ->
                            AsyncImage(
                                model = img,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(178.dp)
                                    .height(316.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(p.surfaceHigh)
                                    .clickable { fullscreenIndex = idx },
                            )
                        }
                    }
                }
            }

            // 5. Assistente de Dados / OBB para Ports & Jogos
            if (PortDataHelper.isPortOrGame(app.category, app.name)) {
                item {
                    var packStatus by remember(app.id) { mutableStateOf<String?>(null) }
                    var importingPack by remember(app.id) { mutableStateOf(false) }
                    val dataPicker = rememberLauncherForActivityResult(
                        contract = ActivityResultContracts.OpenDocument(),
                    ) { uri ->
                        if (uri != null) {
                            scope.launch {
                                importingPack = true
                                packStatus = "Extraindo pacote de dados..."
                                PortDataHelper.importDataPack(context, uri, app.name, app.packageName)
                                    .onSuccess { res ->
                                        WzySounds.success()
                                        packStatus = "Pronto! ${res.filesExtracted} arquivo(s) (${ApkInstaller.formatBytes(res.bytesWritten)}) extraídos em:\n${res.destinationPath}"
                                    }
                                    .onFailure { err -> packStatus = "Falha ao importar: ${err.message}" }
                                importingPack = false
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = p.heroStart,
                        border = BorderStroke(1.dp, p.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.SportsEsports, null, tint = p.primary, modifier = Modifier.size(20.dp))
                                Text("Assistente de Dados / OBB", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            Text(PortDataHelper.getDataHint(app.name, app.packageName), color = p.muted, fontSize = 12.sp, lineHeight = 18.sp)
                            FilledTonalButton(
                                enabled = !importingPack,
                                onClick = {
                                    WzySounds.tap()
                                    runCatching { dataPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
                                },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Filled.FolderZip, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (importingPack) "Extraindo..." else "Selecionar pacote .zip / .obb", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                            packStatus?.let { Text(it, color = p.primary, fontSize = 12.sp, lineHeight = 17.sp) }
                        }
                    }
                }
            }

            // 6. Sobre este app (auto-translated PT-BR + "Ler mais")
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sobre este app", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    val descText = translatedDesc.ifBlank { "Aplicativo open-source verificado no catálogo WzyPlay." }
                    Text(
                        descText,
                        color = p.muted,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = if (descExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (descText.length > 110) {
                        Text(
                            if (descExpanded) "Mostrar menos" else "Ler mais",
                            color = p.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable { WzySounds.tap(); descExpanded = !descExpanded },
                        )
                    }
                }
            }

            // 7. Novidades (collapsible card)
            if (resolved != null && resolved.notes.isNotBlank()) {
                item {
                    val cleanNotes = translatedNotes ?: remember(resolved.notes) { formatReleaseNotes(resolved.notes) }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth().clickable { WzySounds.tap(); notesExpanded = !notesExpanded },
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(color = p.heroStart, shape = CircleShape) {
                                    Icon(Icons.Filled.NewReleases, null, tint = p.primary, modifier = Modifier.padding(8.dp).size(18.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Novidades", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text("Versão ${resolved.versionName}", color = p.muted, fontSize = 12.sp)
                                }
                                Icon(if (notesExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = p.muted)
                            }
                            AnimatedVisibility(visible = notesExpanded) {
                                Text(cleanNotes, color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
                            }
                        }
                    }
                }
            }

            // 8. Fonte e segurança (grouped card: GitHub, VirusTotal, Info do app)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Fonte e segurança", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            if (app.repoUrl.startsWith("http")) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            WzySounds.tap()
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.repoUrl))) }
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Filled.Code, null, tint = p.primary, modifier = Modifier.size(22.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("GitHub", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(app.repoUrl.removePrefix("https://github.com/"), color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = p.muted, modifier = Modifier.size(18.dp))
                                }
                                HorizontalDivider(color = p.border, modifier = Modifier.padding(horizontal = 16.dp))
                            }

                            // Escanear no VirusTotal
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !vtChecking) {
                                        WzySounds.tap()
                                        val hash = lastSha256
                                        if (hash.isNullOrBlank()) {
                                            showInspectSheet = true
                                        } else {
                                            scope.launch {
                                                vtChecking = true
                                                vtStatus = "Consultando VirusTotal..."
                                                VirusTotalClient.lookupSha256(repo.client, vtApiKey, hash)
                                                    .onSuccess { vtStatus = it.statusText }
                                                    .onFailure { vtStatus = it.message ?: "Erro ao consultar." }
                                                vtChecking = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Filled.Shield, null, tint = p.primary, modifier = Modifier.size(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Escanear no VirusTotal", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(vtStatus ?: "Confira o download em mais de 70 antivírus", color = if (vtStatus != null) p.primary else p.muted, fontSize = 12.sp, maxLines = 2)
                                }
                                Icon(Icons.Filled.ChevronRight, null, tint = p.muted, modifier = Modifier.size(18.dp))
                            }
                            HorizontalDivider(color = p.border, modifier = Modifier.padding(horizontal = 16.dp))

                            // Info do app
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { WzySounds.tap(); showInfoSheet = true }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Filled.Info, null, tint = p.primary, modifier = Modifier.size(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Info do app", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Desenvolvedor, pacote, tamanho e SHA-256", color = p.muted, fontSize = 12.sp)
                                }
                                Icon(Icons.Filled.ChevronRight, null, tint = p.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // 9. Related Apps
            if (relatedApps.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Aplicativos relacionados", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(relatedApps, key = { "rel_${it.id}_${it.name}" }) { relApp ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = p.surface,
                                    border = BorderStroke(1.dp, p.border),
                                    modifier = Modifier.width(122.dp).clickable { onOpenRelated(relApp) },
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AppIconBox(app = relApp, size = 56)
                                        Text(relApp.name, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(relApp.category, color = p.muted, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
