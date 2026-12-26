package com.wzyplay.store.ui

import com.wzyplay.store.platform.AutoTranslator
import com.wzyplay.store.platform.PortDataHelper
import com.wzyplay.store.platform.SilentInstallBridge
import com.wzyplay.store.platform.UpdateCheckWorker
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.wzyplay.store.BuildConfig
import com.wzyplay.store.data.*
import com.wzyplay.store.platform.AiProvider
import com.wzyplay.store.platform.ApkInspectionReport
import com.wzyplay.store.platform.ApkInspector
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.BundleInstaller
import com.wzyplay.store.platform.CacheSweep
import com.wzyplay.store.platform.DownloadQueueGate
import com.wzyplay.store.platform.ProfileBackupManager
import com.wzyplay.store.platform.RangeApkProbe
import com.wzyplay.store.platform.UnitySupport
import com.wzyplay.store.platform.UpdateScheduler
import com.wzyplay.store.platform.VirusTotalClient
import com.wzyplay.store.platform.WzyDownloadNotifier
import com.wzyplay.store.platform.WzyDownloadService
import com.wzyplay.store.platform.WzySounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class StoreTab(val label: String) {
    HOME("Apps"),
    PC("PC"),
    TV("TV"),
    ABOUT("Sobre"),
    SHIZUKU("Relay"),
    MAGISK("Magisk"),
    DISCOVER("Buscar"),
    UPDATES("Meus"),
    CONFIG("Config"),
}

internal fun formatStars(stars: Int): String = when {
    stars >= 1000 -> "%.1fk".format(stars / 1000.0).replace(".0k", "k")
    stars > 0 -> stars.toString()
    else -> ""
}

@Composable
fun WzyPlayApp(
    themeMode: ThemeMode,
    accentPreset: AccentPreset,
    customAccentArgb: Int,
    materialYou: Boolean = false,
    fullscreenMode: Boolean = false,
    fontStyle: FontStylePreset = FontStylePreset.DEFAULT,
    fontScale: Float,
    onChangeTheme: (ThemeMode) -> Unit,
    onChangeAccent: (AccentPreset) -> Unit,
    onChangeCustomAccent: (Int) -> Unit,
    onToggleMaterialYou: () -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    onChangeFontStyle: (FontStylePreset) -> Unit = {},
    onChangeFontScale: (Float) -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val repo = remember { CatalogRepository(context) }
    val prefs = remember { LocalPrefs(context) }
    val trackedStore = remember { TrackedReposStore(context) }

    var activeTab by remember { mutableStateOf(StoreTab.HOME) }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var trackedApps by remember { mutableStateOf(trackedStore.getAll()) }
    var config by remember { mutableStateOf(StoreConfig()) }
    var storeUpdate by remember { mutableStateOf<ResolvedApk?>(null) }
    var updatingStore by remember { mutableStateOf(false) }
    var storeUpdateProgress by remember { mutableStateOf(0f) }
    var storeUpdateMsg by remember { mutableStateOf<String?>(null) }

    var installed by remember { mutableStateOf<Map<String, InstalledAppInfo>>(emptyMap()) }
    var latestVersions by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var favorites by remember { mutableStateOf(prefs.getFavorites()) }
    var history by remember { mutableStateOf(prefs.getHistory()) }

    var loading by remember { mutableStateOf(true) }
    var expandingIndex by remember { mutableStateOf(false) }
    var indexError by remember { mutableStateOf<String?>(null) }
    var selectedApp by remember { mutableStateOf<AppEntry?>(null) }

    var compactMode by remember { mutableStateOf(prefs.isCompactMode()) }
    var wifiOnly by remember { mutableStateOf(prefs.isWifiOnly()) }
    var modernLayout by remember { mutableStateOf(prefs.isModernLayout()) }
    var performanceMode by remember { mutableStateOf(prefs.isPerformanceMode()) }
    var glassBar by remember { mutableStateOf(prefs.isGlassBar()) }
    var refreshMascot by remember {
        mutableStateOf(runCatching { MascotKind.valueOf(prefs.getRefreshMascotName()) }.getOrDefault(MascotKind.CAT))
    }
    var hiddenApps by remember { mutableStateOf(prefs.getHiddenApps()) }
    var ignoredUpdates by remember { mutableStateOf(prefs.getIgnoredUpdates()) }
    var customPacks by remember { mutableStateOf(prefs.getCustomPacks()) }
    var activePackSheet by remember { mutableStateOf<AppPackView?>(null) }
    var showCreatePackSheet by remember { mutableStateOf(false) }
    var developerFilter by remember { mutableStateOf<String?>(null) }
    var pillBarStyle by remember { mutableStateOf(prefs.isPillBar()) }
    var barScale by remember { mutableStateOf(prefs.getBarScale()) }
    var aiStarEnabled by remember { mutableStateOf(prefs.isAiStarEnabled()) }
    var showPcTab by remember { mutableStateOf(prefs.isTabEnabled("pc", true)) }
    var showTvTab by remember { mutableStateOf(prefs.isTabEnabled("tv", true)) }
    var showShizukuTab by remember { mutableStateOf(prefs.isTabEnabled("shizuku", false)) }
    var showMagiskTab by remember { mutableStateOf(prefs.isTabEnabled("magisk", false)) }
    var showOnboarding by remember { mutableStateOf(!prefs.isOnboardingDone()) }
    var showAiScreen by remember { mutableStateOf(false) }
    var showGuardianScreen by remember { mutableStateOf(false) }
    var showAboutScreen by remember { mutableStateOf(false) }
    var showSweepScreen by remember { mutableStateOf(false) }
    var showWrappedScreen by remember { mutableStateOf(false) }
    var showExtrasScreen by remember { mutableStateOf(false) }
    var showReleasesScreen by remember { mutableStateOf(false) }
    var showGuideScreen by remember { mutableStateOf(false) }
    var dockVisible by remember { mutableStateOf(true) }
    var secondBarActive by remember { mutableStateOf(false) }
    val dualBarEnabled = remember { prefs.isDualBarEnabled() }
    var aiOffsetX by remember { mutableStateOf(0f) }
    var aiOffsetY by remember { mutableStateOf(0f) }
    var bestGameScore by remember { mutableStateOf(prefs.getMiniGameBest()) }
    var adsWatched by remember { mutableStateOf(prefs.getAdsWatched()) }
    var showDownloadsSheet by remember { mutableStateOf(false) }
    val serviceDownloads by WzyDownloadService.downloads.collectAsState()
    var activeDownloads by remember { mutableStateOf<List<ActiveDownload>>(emptyList()) }
    val combinedDownloads = remember(serviceDownloads, activeDownloads) {
        val byId = LinkedHashMap<String, ActiveDownload>()
        activeDownloads.forEach { byId[it.appId] = it }
        serviceDownloads.forEach { byId[it.appId] = it }
        byId.values.toList()
    }
    LaunchedEffect(Unit) {
        WzyDownloadService.setMaxConcurrent(prefs.getMaxConcurrentDownloads())
        UpdateCheckWorker.syncSchedule(context, prefs.isBgUpdateCheckEnabled(), wifiOnly)
    }
    val activeJobs = remember { mutableMapOf<String, Job>() }
    val downloadGate = remember { DownloadQueueGate(prefs.getMaxConcurrentDownloads()) }
    var dismissedNotice by remember { mutableStateOf(prefs.getDismissedAnnouncement()) }

    val backupRestorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (!raw.isNullOrBlank()) {
                    ProfileBackupManager.restoreFromText(context, raw).onSuccess {
                        favorites = prefs.getFavorites()
                        compactMode = prefs.isCompactMode()
                        wifiOnly = prefs.isWifiOnly()
                        modernLayout = prefs.isModernLayout()
                        performanceMode = prefs.isPerformanceMode()
                        bestGameScore = prefs.getMiniGameBest()
                        onChangeTheme(prefs.getThemeMode())
                        onChangeAccent(prefs.getAccentPreset())
                        WzySounds.success()
                    }
                }
            }
        }
    }

    val localApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val copied = withContext(Dispatchers.IO) {
                    runCatching {
                        val dir = File(context.cacheDir, "downloads").apply { mkdirs() }
                        val outFile = File(dir, "local_install_${System.currentTimeMillis()}.apk")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            outFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        outFile
                    }.getOrNull()
                }
                if (copied != null && copied.exists()) {
                    BundleInstaller.installPackageOrBundle(context, copied)
                }
            }
        }
    }

    fun startQuickDownload(app: AppEntry) {
        val key = app.id.ifBlank { app.name }
        showDownloadsSheet = true
        activeJobs[key]?.cancel()
        val job = scope.launch {
            activeDownloads = activeDownloads.filterNot { it.appId == key } +
                ActiveDownload(key, app.name, "${app.name}.apk", 0f, "Resolvendo")
            repo.resolveLatestApk(app)
                .onSuccess { resolved ->
                    activeDownloads = activeDownloads.filterNot { it.appId == key }
                    WzyDownloadService.enqueue(
                        context = context,
                        appId = key,
                        appName = app.name,
                        versionName = resolved.versionName,
                        url = resolved.downloadUrl,
                        fileName = resolved.fileName,
                        wifiOnly = wifiOnly,
                    )
                }
                .onFailure { err ->
                    activeDownloads = activeDownloads.map {
                        if (it.appId == key) it.copy(status = err.message ?: "Indisponível") else it
                    }
                }
            activeJobs.remove(key)
        }
        activeJobs[key] = job
    }

    // Live GitHub discovery state
    var discoverQuery by remember { mutableStateOf("") }
    var discoverCategory by remember { mutableStateOf("Todos") }
    var discoverApps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var discoverLoading by remember { mutableStateOf(false) }
    var discoverError by remember { mutableStateOf<String?>(null) }

    fun loadDiscovery(query: String, category: String) {
        scope.launch {
            discoverLoading = true
            discoverError = null
            repo.discoverGithubApps(query, category)
                .onSuccess { discoverApps = it }
                .onFailure { discoverError = it.message ?: "Erro ao buscar no GitHub." }
            discoverLoading = false
        }
    }

    fun triggerStoreUpdate(target: ResolvedApk) {
        scope.launch {
            updatingStore = true
            storeUpdateProgress = 0f
            storeUpdateMsg = "Baixando ${target.versionName}..."
            ApkInstaller.downloadApk(
                context = context,
                client = repo.client,
                url = target.downloadUrl,
                fileName = target.fileName,
                onProgress = { storeUpdateProgress = it },
            ).onSuccess { dl ->
                storeUpdateMsg = "Abrindo instalador (${ApkInstaller.formatBytes(dl.sizeBytes)})..."
                runCatching { ApkInstaller.launchInstall(context, dl.file) }
                    .onFailure { storeUpdateMsg = "Erro: ${it.message}" }
            }.onFailure { err ->
                storeUpdateMsg = err.message ?: "Falha ao baixar."
            }
            updatingStore = false
        }
    }

    fun checkInstalledUpdates(list: List<AppEntry>, instMap: Map<String, InstalledAppInfo>) {
        scope.launch {
            val matched = list.filter { instMap.containsKey(it.packageName) }
            val resolvedMap = latestVersions.toMutableMap()
            for (app in matched) {
                repo.resolveLatestApk(app).onSuccess { rel ->
                    if (rel.versionName.isNotBlank()) {
                        resolvedMap[app.id.ifBlank { app.packageName }] = rel.versionName
                    }
                }
            }
            latestVersions = resolvedMap
        }
    }

    fun refresh(force: Boolean) {
        scope.launch {
            loading = true
            indexError = null
            val cfg = repo.loadConfig()
            config = cfg
            storeUpdate = repo.checkSelfUpdate(cfg, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
            repo.loadCatalog(forceRefresh = force)
                .onSuccess { list ->
                    apps = list
                    val instMap = repo.getInstalledAppsMap(list.map { it.packageName })
                    installed = instMap
                    checkInstalledUpdates(list, instMap)
                }
                .onFailure { err ->
                    indexError = err.message ?: "Erro ao carregar catálogo."
                }
            loading = false
            expandingIndex = false
        }
    }

    LaunchedEffect(Unit) {
        WzySounds.init(context)
        refresh(force = false)
        loadDiscovery("", "Todos")
    }

    val updatesCount = remember(apps, installed, latestVersions) {
        apps.count { app ->
            val inst = installed[app.packageName] ?: return@count false
            if (app.versionCode > 0 && inst.versionCode > 0 && app.versionCode > inst.versionCode) {
                true
            } else {
                val available = latestVersions[app.id.ifBlank { app.packageName }] ?: app.displayVersion
                isNewerVersion(inst.versionName, available)
            }
        }
    }

    // Keep last opened app so exit slide animation renders cleanly
    var lastSelectedApp by remember { mutableStateOf<AppEntry?>(null) }
    LaunchedEffect(selectedApp) {
        if (selectedApp != null) lastSelectedApp = selectedApp
    }

    // Real-time package install/uninstall detection
    DisposableEffect(context, apps) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (apps.isNotEmpty()) {
                    installed = repo.getInstalledAppsMap(apps.map { it.packageName })
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, filter)
            }
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    fun openInstalledPackage(pkg: String) {
        if (pkg.isBlank()) return
        runCatching {
            context.packageManager.getLaunchIntentForPackage(pkg)?.let { intent ->
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }

    // Native Android Back gesture support
    BackHandler(enabled = selectedApp != null || showAiScreen || showGuardianScreen || showAboutScreen || showSweepScreen || showWrappedScreen || showExtrasScreen || showReleasesScreen || showGuideScreen || activeTab != StoreTab.HOME) {
        WzySounds.tap()
        when {
            selectedApp != null -> selectedApp = null
            showAiScreen -> showAiScreen = false
            showGuardianScreen -> showGuardianScreen = false
            showAboutScreen -> showAboutScreen = false
            showSweepScreen -> showSweepScreen = false
            showWrappedScreen -> showWrappedScreen = false
            showExtrasScreen -> showExtrasScreen = false
            showReleasesScreen -> showReleasesScreen = false
            showGuideScreen -> showGuideScreen = false
            activeTab != StoreTab.HOME -> {
                dockVisible = true
                activeTab = StoreTab.HOME
            }
        }
    }

    // Remote announcement modal (when config.announcement is set)
    if (config.announcement.isNotBlank() && config.announcement != dismissedNotice) {
        AlertDialog(
            onDismissRequest = {
                dismissedNotice = config.announcement
                prefs.setDismissedAnnouncement(config.announcement)
            },
            icon = { Icon(Icons.Filled.Campaign, null, tint = p.primary) },
            title = { Text("Aviso do WzyPlay", fontWeight = FontWeight.ExtraBold) },
            text = { Text(config.announcement) },
            confirmButton = {
                Button(onClick = {
                    dismissedNotice = config.announcement
                    prefs.setDismissedAnnouncement(config.announcement)
                }) {
                    Text("Entendi")
                }
            },
        )
    }

    // Maintenance Mode Gate
    if (config.maintenanceMode) {
        Surface(color = p.bg, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PixelMascot(MascotKind.SHIELD, size = 72.dp)
                Spacer(Modifier.height(18.dp))
                Text("WzyPlay em manutenção", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    config.maintenanceMessage.ifBlank { "Estamos atualizando nossos servidores. Volte em alguns instantes." },
                    color = p.muted,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(22.dp))
                Button(onClick = { refresh(force = true) }, shape = RoundedCornerShape(14.dp)) {
                    Text("Tentar novamente", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    // Forced Update Gate (when minStoreVersion > current installed version)
    if (config.minStoreVersion.isNotBlank() && isNewerVersion(BuildConfig.VERSION_NAME, config.minStoreVersion) && storeUpdate != null) {
        Surface(color = p.bg, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PixelMascot(MascotKind.ROCKET, size = 72.dp)
                Spacer(Modifier.height(18.dp))
                Text("Atualização obrigatória", color = p.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sua versão (${BuildConfig.VERSION_NAME}) precisa ser atualizada para ${storeUpdate!!.versionName} para continuar usando o WzyPlay.",
                    color = p.muted,
                    fontSize = 14.sp,
                )
                if (updatingStore) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(progress = { storeUpdateProgress }, color = p.primary, modifier = Modifier.fillMaxWidth())
                }
                storeUpdateMsg?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = p.primary, fontSize = 12.sp)
                }
                Spacer(Modifier.height(20.dp))
                Button(
                    enabled = !updatingStore,
                    onClick = { triggerStoreUpdate(storeUpdate!!) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    Text(if (updatingStore) "Baixando..." else "Atualizar para ${storeUpdate!!.versionName}", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    if (showDownloadsSheet) {
        DownloadsBottomSheet(
            activeDownloads = combinedDownloads,
            history = history,
            updatesCount = updatesCount,
            onCancel = { id ->
                activeJobs.remove(id)?.cancel()
                WzyDownloadService.cancel(context, id)
                activeDownloads = activeDownloads.filterNot { it.appId == id }
            },
            onClearHistory = {
                prefs.clearHistory()
                history = emptyList()
            },
            onDismiss = { showDownloadsSheet = false },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg)
            .statusBarsPadding(),
    ) {
        val androidApps = remember(apps) {
            apps.filter { it.platform.isBlank() || it.platform.equals("Android", ignoreCase = true) }
        }
        val pcCatalog = remember(apps) {
            apps.filter {
                it.platform.equals("PC", true) ||
                    it.platform.equals("Windows", true) ||
                    it.platform.equals("macOS", true) ||
                    it.platform.equals("Linux", true)
            }.ifEmpty { ExtraCatalogs.pcApps }
        }
        val tvCatalog = remember(apps) {
            apps.filter { it.platform.equals("TV", ignoreCase = true) }.ifEmpty { ExtraCatalogs.tvApps }
        }

        val outdatedList = remember(apps, installed, latestVersions, ignoredUpdates) {
            apps.filter { app ->
                val appKey = app.id.ifBlank { app.name }
                if (ignoredUpdates.contains(appKey)) return@filter false
                val inst = installed[app.packageName] ?: return@filter false
                val available = latestVersions[app.id.ifBlank { app.packageName }] ?: app.displayVersion
                isNewerVersion(inst.versionName, available)
            }
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                (fadeIn(tween(210)) + scaleIn(initialScale = 0.985f, animationSpec = tween(210)))
                    .togetherWith(fadeOut(tween(150)))
            },
            label = "mainTabTransition",
        ) { currentTab ->
        when (currentTab) {
            StoreTab.HOME -> ExpressiveHomeScreen(
                apps = androidApps,
                discoverApps = discoverApps,
                config = config,
                storeUpdate = storeUpdate,
                updatingStore = updatingStore,
                storeUpdateProgress = storeUpdateProgress,
                storeUpdateMsg = storeUpdateMsg,
                expandingIndex = expandingIndex,
                indexError = indexError,
                favorites = favorites,
                hiddenApps = hiddenApps,
                customPacks = customPacks,
                refreshMascot = refreshMascot,
                installed = installed,
                activeDownloads = combinedDownloads,
                updatesCount = outdatedList.size,
                firstUpdateApp = outdatedList.firstOrNull(),
                searchHint = "Buscar aplicativos...",
                showOsFilters = false,
                compactMode = compactMode,
                modernLayout = modernLayout,
                performanceMode = performanceMode,
                isLightTheme = themeMode == ThemeMode.LIGHT,
                onInstallStoreUpdate = { triggerStoreUpdate(it) },
                onOpenSearch = { activeTab = StoreTab.DISCOVER },
                onOpenUpdates = { activeTab = StoreTab.UPDATES },
                onUpdateAll = { outdatedList.forEach { startQuickDownload(it) } },
                onOpenGuardian = { showGuardianScreen = true },
                onOpenReleases = { showReleasesScreen = true },
                onOpenWrapped = { showWrappedScreen = true },
                onOpenPack = { activePackSheet = it },
                onCreatePack = { showCreatePackSheet = true },
                onOpenDownloadsSheet = { showDownloadsSheet = true },
                onOpenSettings = { activeTab = StoreTab.CONFIG },
                onOpenSubmitApp = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WzyConfig.SUBMIT_APP_URL))) }
                },
                onQuickDownload = { startQuickDownload(it) },
                onToggleFavorite = { app -> favorites = prefs.toggleFavorite(app.id.ifBlank { app.name }) },
                onOpenInstalledApp = { openInstalledPackage(it) },
                onOpenApp = { selectedApp = it },
                onRetryIndex = { refresh(force = true) },
                onDockVisibleChange = { dockVisible = it },
            )
            StoreTab.PC -> ExpressiveHomeScreen(
                apps = pcCatalog,
                discoverApps = emptyList(),
                config = config,
                storeUpdate = null,
                updatingStore = false,
                storeUpdateProgress = 0f,
                storeUpdateMsg = null,
                expandingIndex = false,
                indexError = null,
                favorites = favorites,
                installed = installed,
                activeDownloads = combinedDownloads,
                updatesCount = updatesCount,
                searchHint = "Buscar PC",
                showOsFilters = true,
                compactMode = compactMode,
                modernLayout = modernLayout,
                performanceMode = performanceMode,
                isLightTheme = themeMode == ThemeMode.LIGHT,
                onInstallStoreUpdate = {},
                onOpenSearch = { activeTab = StoreTab.DISCOVER },
                onOpenUpdates = { activeTab = StoreTab.UPDATES },
                onOpenGuardian = { showGuardianScreen = true },
                onOpenReleases = { showReleasesScreen = true },
                onOpenWrapped = { showWrappedScreen = true },
                onOpenDownloadsSheet = { showDownloadsSheet = true },
                onOpenSettings = { activeTab = StoreTab.CONFIG },
                onOpenSubmitApp = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WzyConfig.SUBMIT_APP_URL))) } },
                onQuickDownload = { startQuickDownload(it) },
                onToggleFavorite = { app -> favorites = prefs.toggleFavorite(app.id.ifBlank { app.name }) },
                onOpenInstalledApp = { openInstalledPackage(it) },
                onOpenApp = { selectedApp = it },
                onRetryIndex = {},
            )
            StoreTab.TV -> ExpressiveHomeScreen(
                apps = tvCatalog,
                discoverApps = emptyList(),
                config = config,
                storeUpdate = null,
                updatingStore = false,
                storeUpdateProgress = 0f,
                storeUpdateMsg = null,
                expandingIndex = false,
                indexError = null,
                favorites = favorites,
                installed = installed,
                activeDownloads = combinedDownloads,
                updatesCount = updatesCount,
                searchHint = "Buscar TV",
                showOsFilters = false,
                compactMode = compactMode,
                modernLayout = modernLayout,
                performanceMode = performanceMode,
                isLightTheme = themeMode == ThemeMode.LIGHT,
                onInstallStoreUpdate = {},
                onOpenSearch = { activeTab = StoreTab.DISCOVER },
                onOpenUpdates = { activeTab = StoreTab.UPDATES },
                onOpenGuardian = { showGuardianScreen = true },
                onOpenReleases = { showReleasesScreen = true },
                onOpenWrapped = { showWrappedScreen = true },
                onOpenDownloadsSheet = { showDownloadsSheet = true },
                onOpenSettings = { activeTab = StoreTab.CONFIG },
                onOpenSubmitApp = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WzyConfig.SUBMIT_APP_URL))) } },
                onQuickDownload = { startQuickDownload(it) },
                onToggleFavorite = { app -> favorites = prefs.toggleFavorite(app.id.ifBlank { app.name }) },
                onOpenInstalledApp = { openInstalledPackage(it) },
                onOpenApp = { selectedApp = it },
                onRetryIndex = {},
            )
            StoreTab.ABOUT -> AboutWzyScreen(
                adsWatched = adsWatched,
                installedCount = installed.size,
                favoritesCount = favorites.size,
                downloadsCount = history.size,
                showBackButton = false,
                onSupportAd = { onStatus ->
                    UnitySupport.showOptionalSupportAd(context, activity) { msg ->
                        if (msg.contains("Obrigado por apoiar", ignoreCase = true)) {
                            adsWatched = prefs.incrementAdsWatched()
                        }
                        onStatus(msg)
                    }
                },
                onOpenReleases = { showReleasesScreen = true },
                onOpenGuide = { showGuideScreen = true },
                onOpenGuardian = { showGuardianScreen = true },
                onOpenSettings = { activeTab = StoreTab.CONFIG },
                onOpenWrapped = { showWrappedScreen = true },
                onOpenUrl = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
                onBack = { activeTab = StoreTab.HOME },
            )
            StoreTab.SHIZUKU -> ExpressiveHomeScreen(
                apps = ExtraCatalogs.shizukuApps,
                discoverApps = emptyList(),
                config = config,
                storeUpdate = null,
                updatingStore = false,
                storeUpdateProgress = 0f,
                storeUpdateMsg = null,
                expandingIndex = false,
                indexError = null,
                favorites = favorites,
                installed = installed,
                activeDownloads = activeDownloads,
                updatesCount = 0,
                compactMode = compactMode,
                modernLayout = modernLayout,
                performanceMode = performanceMode,
                isLightTheme = themeMode == ThemeMode.LIGHT,
                onInstallStoreUpdate = {},
                onOpenSearch = { activeTab = StoreTab.DISCOVER },
                onOpenUpdates = { activeTab = StoreTab.UPDATES },
                onOpenDownloadsSheet = { showDownloadsSheet = true },
                onOpenSettings = { activeTab = StoreTab.CONFIG },
                onOpenSubmitApp = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WzyConfig.SUBMIT_APP_URL))) } },
                onQuickDownload = { startQuickDownload(it) },
                onToggleFavorite = { app -> favorites = prefs.toggleFavorite(app.id.ifBlank { app.name }) },
                onOpenInstalledApp = { openInstalledPackage(it) },
                onOpenApp = { selectedApp = it },
                onRetryIndex = {},
            )
            StoreTab.MAGISK -> ExpressiveHomeScreen(
                apps = ExtraCatalogs.magiskModules,
                discoverApps = emptyList(),
                config = config,
                storeUpdate = null,
                updatingStore = false,
                storeUpdateProgress = 0f,
                storeUpdateMsg = null,
                expandingIndex = false,
                indexError = null,
                favorites = favorites,
                installed = installed,
                activeDownloads = activeDownloads,
                updatesCount = 0,
                compactMode = compactMode,
                modernLayout = modernLayout,
                performanceMode = performanceMode,
                isLightTheme = themeMode == ThemeMode.LIGHT,
                onInstallStoreUpdate = {},
                onOpenSearch = { activeTab = StoreTab.DISCOVER },
                onOpenUpdates = { activeTab = StoreTab.UPDATES },
                onOpenDownloadsSheet = { showDownloadsSheet = true },
                onOpenSettings = { activeTab = StoreTab.CONFIG },
                onOpenSubmitApp = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(WzyConfig.SUBMIT_APP_URL))) } },
                onQuickDownload = { startQuickDownload(it) },
                onToggleFavorite = { app -> favorites = prefs.toggleFavorite(app.id.ifBlank { app.name }) },
                onOpenInstalledApp = { openInstalledPackage(it) },
                onOpenApp = { selectedApp = it },
                onRetryIndex = {},
            )
            StoreTab.DISCOVER -> DiscoverScreen(
                localApps = apps,
                githubApps = discoverApps,
                query = discoverQuery,
                onQueryChange = { discoverQuery = it },
                category = discoverCategory,
                onCategoryChange = {
                    discoverCategory = it
                    loadDiscovery(discoverQuery, it)
                },
                loading = discoverLoading,
                errorMsg = discoverError,
                onSearchSubmit = { loadDiscovery(discoverQuery, discoverCategory) },
                installed = installed,
                favorites = favorites,
                onOpenApp = { selectedApp = it },
            )
            StoreTab.UPDATES -> InstalledAppsScreen(
                apps = apps,
                trackedApps = trackedApps,
                installed = installed,
                latestVersions = latestVersions,
                history = history,
                onAddTrackedUrl = { url ->
                    RepoLinkDetector.buildTrackedEntry(url).map { entry ->
                        trackedApps = trackedStore.add(entry)
                        if (entry.downloadUrl.endsWith(".apk", ignoreCase = true)) {
                            scope.launch {
                                RangeApkProbe.probe(repo.client, entry.downloadUrl).onSuccess { probe ->
                                    if (probe.sizeBytes > 0L) {
                                        trackedApps = trackedStore.add(entry.copy(sizeBytes = probe.sizeBytes))
                                    }
                                }
                            }
                        }
                        entry
                    }
                },
                onRemoveTracked = { id -> trackedApps = trackedStore.remove(id) },
                onUpdateAll = { outdated -> outdated.forEach { startQuickDownload(it) } },
                onOpenApp = { selectedApp = it },
                onRefresh = { refresh(force = true) },
            )
            StoreTab.CONFIG -> BentoSettingsScreen(
                themeMode = themeMode,
                accentPreset = accentPreset,
                customAccentArgb = customAccentArgb,
                materialYou = materialYou,
                fullscreenMode = fullscreenMode,
                glassBar = glassBar,
                fontStyle = fontStyle,
                fontScale = fontScale,
                barScale = barScale,
                refreshMascot = refreshMascot,
                hiddenAppsCount = hiddenApps.size,
                compactMode = compactMode,
                wifiOnly = wifiOnly,
                modernLayout = modernLayout,
                performanceMode = performanceMode,
                pillBarStyle = pillBarStyle,
                aiStarEnabled = aiStarEnabled,
                showPcTab = showPcTab,
                showTvTab = showTvTab,
                showShizukuTab = showShizukuTab,
                showMagiskTab = showMagiskTab,
                adsWatched = adsWatched,
                vtApiKey = prefs.getVirusTotalKey(),
                activeDownloadsCount = activeDownloads.size,
                downloadsCount = history.size,
                updatesCount = updatesCount,
                totalAppsCount = apps.size,
                installedCount = installed.size,
                favoritesCount = favorites.size,
                config = config,
                storeUpdate = storeUpdate,
                updatingStore = updatingStore,
                onChangeTheme = onChangeTheme,
                onChangeAccent = onChangeAccent,
                onChangeCustomAccent = onChangeCustomAccent,
                onToggleMaterialYou = onToggleMaterialYou,
                onToggleFullscreen = onToggleFullscreen,
                onToggleGlassBar = {
                    glassBar = !glassBar
                    prefs.setGlassBar(glassBar)
                },
                onChangeFontStyle = onChangeFontStyle,
                onChangeFontScale = onChangeFontScale,
                onChangeBarScale = { sc ->
                    barScale = sc
                    prefs.setBarScale(sc)
                },
                onChangeRefreshMascot = { kind ->
                    refreshMascot = kind
                    prefs.setRefreshMascotName(kind.name)
                },
                onRestoreHiddenApps = {
                    prefs.clearHiddenApps()
                    hiddenApps = emptySet()
                },
                onToggleCompact = {
                    compactMode = !compactMode
                    prefs.setCompactMode(compactMode)
                },
                onToggleWifiOnly = {
                    wifiOnly = !wifiOnly
                    prefs.setWifiOnly(wifiOnly)
                },
                onToggleLayout = {
                    modernLayout = !modernLayout
                    prefs.setModernLayout(modernLayout)
                },
                onTogglePerformanceMode = {
                    performanceMode = !performanceMode
                    prefs.setPerformanceMode(performanceMode)
                },
                onTogglePillBar = {
                    pillBarStyle = !pillBarStyle
                    prefs.setPillBar(pillBarStyle)
                },
                onToggleAiStar = {
                    aiStarEnabled = !aiStarEnabled
                    prefs.setAiStarEnabled(aiStarEnabled)
                },
                onToggleExtraTab = { key ->
                    when (key) {
                        "pc" -> { showPcTab = !showPcTab; prefs.setTabEnabled("pc", showPcTab) }
                        "tv" -> { showTvTab = !showTvTab; prefs.setTabEnabled("tv", showTvTab) }
                        "shizuku" -> { showShizukuTab = !showShizukuTab; prefs.setTabEnabled("shizuku", showShizukuTab) }
                        "magisk" -> { showMagiskTab = !showMagiskTab; prefs.setTabEnabled("magisk", showMagiskTab) }
                    }
                },
                onOpenAi = { showAiScreen = true },
                onOpenGuardian = { showGuardianScreen = true },
                onOpenAbout = { showAboutScreen = true },
                onOpenSweep = { showSweepScreen = true },
                onOpenWrapped = { showWrappedScreen = true },
                onOpenExtras = { showExtrasScreen = true },
                onOpenReleases = { showReleasesScreen = true },
                onOpenOnboarding = { showOnboarding = true },
                onOpenGuide = { showGuideScreen = true },
                onBackupExport = { ProfileBackupManager.exportAndShare(context) },
                onBackupRestore = { runCatching { backupRestorePicker.launch(arrayOf("*/*")) } },
                onOpenTracker = { activeTab = StoreTab.UPDATES },
                onBack = { activeTab = StoreTab.HOME },
                onChangeMaxConcurrent = { limit ->
                    downloadGate.maxConcurrent = limit
                    WzyDownloadService.setMaxConcurrent(limit)
                },
                onPickLocalApk = {
                    runCatching {
                        localApkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                    }
                },
                onOpenDownloadsSheet = { showDownloadsSheet = true },
                onSaveVtKey = { prefs.setVirusTotalKey(it) },
                onInstallStoreUpdate = { triggerStoreUpdate(it) },
                onClearCache = {
                    repo.clearCache()
                    refresh(force = true)
                },
                onSupportAd = { onStatus ->
                    UnitySupport.showOptionalSupportAd(context, activity) { msg ->
                        if (msg.contains("Obrigado por apoiar", ignoreCase = true)) {
                            adsWatched = prefs.incrementAdsWatched()
                        }
                        onStatus(msg)
                    }
                },
                onOpenUrl = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
            )
        }
        }

        // Draggable Floating AI Sparkle Button (Estrela da IA)
        if (aiStarEnabled) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = p.primary,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 92.dp)
                    .offset { IntOffset(aiOffsetX.roundToInt(), aiOffsetY.roundToInt()) }
                    .size(48.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            aiOffsetX = (aiOffsetX + dragAmount.x).coerceIn(-650f, 30f)
                            aiOffsetY = (aiOffsetY + dragAmount.y).coerceIn(-900f, 60f)
                        }
                    }
                    .clickable {
                        WzySounds.pop()
                        showAiScreen = true
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "WzyPlay IA", tint = p.onPrimary, modifier = Modifier.size(22.dp))
                }
            }
        }

        // Auto-hiding Floating Pill vs Classic Navigation Bar
        if (pillBarStyle) {
            AnimatedVisibility(
                visible = dockVisible || activeTab != StoreTab.HOME,
                enter = slideInVertically(tween(220)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
            ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (glassBar) p.surface.copy(alpha = 0.80f) else p.surface,
                border = BorderStroke(1.dp, p.border),
                shadowElevation = 10.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = (8 * barScale).dp, vertical = (6 * barScale).dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val navItems = if (dualBarEnabled && secondBarActive) {
                        listOf(
                            Triple(StoreTab.DISCOVER, Icons.Filled.Search, "Buscar"),
                            Triple(StoreTab.UPDATES, Icons.Filled.SystemUpdate, "Meus"),
                            Triple(StoreTab.SHIZUKU, Icons.Filled.Bolt, "Relay"),
                            Triple(StoreTab.MAGISK, Icons.Filled.Extension, "Magisk"),
                        )
                    } else {
                        buildList {
                            add(Triple(StoreTab.HOME, Icons.Filled.Android, "Apps"))
                            if (showPcTab) add(Triple(StoreTab.PC, Icons.Filled.Computer, "PC"))
                            if (showTvTab) add(Triple(StoreTab.TV, Icons.Filled.Tv, "TV"))
                            if (showShizukuTab && !dualBarEnabled) add(Triple(StoreTab.SHIZUKU, Icons.Filled.Bolt, "Relay"))
                            if (showMagiskTab && !dualBarEnabled) add(Triple(StoreTab.MAGISK, Icons.Filled.Extension, "Magisk"))
                            add(Triple(StoreTab.ABOUT, Icons.Filled.Code, "Dev"))
                        }
                    }
                    navItems.forEach { (tab, icon, label) ->
                        val selected = activeTab == tab
                        val pillBg by animateColorAsState(
                            targetValue = if (selected) p.heroStart else Color.Transparent,
                            animationSpec = tween(220),
                            label = "pillBg",
                        )
                        val iconTint by animateColorAsState(
                            targetValue = if (selected) p.primary else p.muted,
                            animationSpec = tween(220),
                            label = "iconTint",
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pillBg,
                            modifier = Modifier
                                .animateContentSize(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                                .clickable {
                                    WzySounds.tap()
                                    activeTab = tab
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = ((if (selected) 14 else 11) * barScale).dp,
                                    vertical = (9 * barScale).dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (tab == StoreTab.UPDATES && updatesCount > 0) {
                                            Badge { Text(updatesCount.toString()) }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = iconTint,
                                        modifier = Modifier.size((20 * barScale).dp),
                                    )
                                }
                                AnimatedVisibility(
                                    visible = selected,
                                    enter = expandHorizontally(tween(200)) + fadeIn(tween(180)),
                                    exit = shrinkHorizontally(tween(160)) + fadeOut(tween(120)),
                                ) {
                                    Text(label, color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    if (dualBarEnabled) {
                        Surface(
                            shape = CircleShape,
                            color = if (secondBarActive) p.primary.copy(alpha = 0.2f) else Color.Transparent,
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .clickable {
                                    WzySounds.pop()
                                    secondBarActive = !secondBarActive
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = "Alternar segunda barra",
                                tint = if (secondBarActive) p.primary else p.muted,
                                modifier = Modifier.padding((9 * barScale).dp).size((19 * barScale).dp),
                            )
                        }
                    }
                }
            }
            }
        } else {
            NavigationBar(
                containerColor = p.surface,
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                NavigationBarItem(selected = activeTab == StoreTab.HOME, onClick = { activeTab = StoreTab.HOME }, icon = { Icon(Icons.Filled.Home, null) }, label = { Text("Apps") })
                NavigationBarItem(selected = activeTab == StoreTab.DISCOVER, onClick = { activeTab = StoreTab.DISCOVER }, icon = { Icon(Icons.Filled.Explore, null) }, label = { Text("Buscar") })
                NavigationBarItem(
                    selected = activeTab == StoreTab.UPDATES,
                    onClick = { activeTab = StoreTab.UPDATES },
                    icon = { BadgedBox(badge = { if (updatesCount > 0) Badge { Text(updatesCount.toString()) } }) { Icon(Icons.Filled.Apps, null) } },
                    label = { Text("Meus") },
                )
                NavigationBarItem(selected = activeTab == StoreTab.CONFIG, onClick = { activeTab = StoreTab.CONFIG }, icon = { Icon(Icons.Filled.Settings, null) }, label = { Text("Config") })
            }
        }

        // Smooth Animated Overlay Screens (preserves scroll position underneath!)
        AnimatedVisibility(
            visible = showGuardianScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            GuardianScreen(onBack = { showGuardianScreen = false })
        }

        AnimatedVisibility(
            visible = showAboutScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            AboutWzyScreen(
                adsWatched = adsWatched,
                showBackButton = true,
                onSupportAd = { onStatus ->
                    UnitySupport.showOptionalSupportAd(context, activity) { msg ->
                        if (msg.contains("Obrigado por apoiar", ignoreCase = true)) {
                            adsWatched = prefs.incrementAdsWatched()
                        }
                        onStatus(msg)
                    }
                },
                onOpenReleases = { showReleasesScreen = true },
                onOpenGuide = { showGuideScreen = true },
                onOpenGuardian = { showGuardianScreen = true },
                onOpenSettings = {
                    showAboutScreen = false
                    activeTab = StoreTab.CONFIG
                },
                onOpenWrapped = { showWrappedScreen = true },
                onOpenUrl = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
                onBack = { showAboutScreen = false },
            )
        }

        AnimatedVisibility(
            visible = showAiScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            val savedProv = runCatching { AiProvider.valueOf(prefs.getAiProviderName()) }.getOrDefault(AiProvider.GEMINI)
            WzyAiScreen(
                catalog = apps,
                client = repo.client,
                savedProvider = savedProv,
                savedKey = prefs.getAiKey(),
                savedModel = prefs.getAiModel(),
                onSaveConfig = { prov, key, mod ->
                    prefs.setAiProviderName(prov.name)
                    prefs.setAiKey(key)
                    prefs.setAiModel(mod)
                },
                onOpenUrl = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
                onOpenApp = { app ->
                    showAiScreen = false
                    selectedApp = app
                },
                onBack = { showAiScreen = false },
            )
        }

        AnimatedVisibility(
            visible = showSweepScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            SweepScreen(
                onCatalogCleared = {
                    repo.clearCache()
                    refresh(force = true)
                },
                onBack = { showSweepScreen = false },
            )
        }

        AnimatedVisibility(
            visible = showWrappedScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            WrappedScreen(
                apps = apps,
                history = history,
                favorites = favorites,
                installed = installed,
                adsWatched = adsWatched,
                bestGameScore = bestGameScore,
                onBack = { showWrappedScreen = false },
            )
        }

        AnimatedVisibility(
            visible = showExtrasScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            ExtrasScreen(
                bestScore = bestGameScore,
                onNewBestScore = { s ->
                    bestGameScore = s
                    prefs.setMiniGameBest(s)
                },
                onOpenUrl = { url ->
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                },
                onBack = { showExtrasScreen = false },
            )
        }

        AnimatedVisibility(
            visible = showGuideScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            GuideScreen(
                onNavigateAction = { id ->
                    showGuideScreen = false
                    when (id) {
                        "home" -> activeTab = StoreTab.HOME
                        "ai" -> showAiScreen = true
                        "downloads" -> showDownloadsSheet = true
                        "releases" -> showReleasesScreen = true
                        "guardian" -> showGuardianScreen = true
                        "sweep" -> showSweepScreen = true
                        "settings" -> activeTab = StoreTab.CONFIG
                        "wrapped" -> showWrappedScreen = true
                    }
                },
                onBack = { showGuideScreen = false },
            )
        }

        AnimatedVisibility(
            visible = showReleasesScreen,
            enter = slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            ReleaseNotesScreen(
                client = repo.client,
                onBack = { showReleasesScreen = false },
            )
        }

        AnimatedVisibility(
            visible = selectedApp != null,
            enter = slideInHorizontally(tween(250)) { it / 3 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
        ) {
            val currentApp = selectedApp ?: lastSelectedApp
            if (currentApp != null) {
                val appKey = currentApp.id.ifBlank { currentApp.name }
                val related = remember(apps, currentApp) {
                    apps.filter {
                        it.category.equals(currentApp.category, ignoreCase = true) &&
                            it.id != currentApp.id
                    }.take(8)
                }
                ExpressiveAppDetailScreen(
                    app = currentApp,
                    relatedApps = related,
                    installedInfo = installed[currentApp.packageName],
                    activeDownload = combinedDownloads.firstOrNull { it.appId == appKey },
                    isFavorite = favorites.contains(appKey),
                    isUpdateIgnored = ignoredUpdates.contains(appKey),
                    vtApiKey = prefs.getVirusTotalKey(),
                    onToggleFavorite = {
                        WzySounds.pop()
                        favorites = prefs.toggleFavorite(appKey)
                    },
                    onToggleIgnoreUpdate = {
                        WzySounds.tap()
                        ignoredUpdates = prefs.toggleIgnoredUpdate(appKey)
                    },
                    onHideApp = {
                        WzySounds.pop()
                        hiddenApps = prefs.toggleHiddenApp(appKey)
                        selectedApp = null
                    },
                    onOpenDeveloper = { dev ->
                        if (dev.isNotBlank()) developerFilter = dev
                    },
                    onStartBackgroundDownload = { startQuickDownload(it) },
                    onCancelBackgroundDownload = { id ->
                        activeJobs[id]?.cancel()
                        activeJobs.remove(id)
                        activeDownloads = activeDownloads.filterNot { it.appId == id }
                        WzyDownloadService.cancel(context, id)
                    },
                    onDownloadRecorded = { rec -> history = prefs.addHistory(rec) },
                    onOpenRelated = { selectedApp = it },
                    repo = repo,
                    onBack = { selectedApp = null },
                )
            }
        }

        // Pack Detail & Create Pack Sheets
        activePackSheet?.let { pack ->
            PackDetailSheet(
                pack = pack,
                onInstallAll = { list -> list.forEach { startQuickDownload(it) } },
                onOpenApp = { selectedApp = it },
                onDeleteCustom = { id -> customPacks = prefs.removeCustomPack(id) },
                onDismiss = { activePackSheet = null },
            )
        }
        if (showCreatePackSheet) {
            CreatePackSheet(
                apps = androidApps,
                onSavePack = { pack -> customPacks = prefs.addCustomPack(pack) },
                onDismiss = { showCreatePackSheet = false },
            )
        }

        // Developer Apps Sheet (tap developer name on AppDetailScreen)
        developerFilter?.let { devName ->
            val devApps = remember(apps, devName) {
                apps.filter { it.author.equals(devName, ignoreCase = true) }
            }
            ModalBottomSheet(onDismissRequest = { developerFilter = null }, containerColor = p.surface) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Apps de $devName", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Text("${devApps.size} aplicativo(s) no catálogo", color = p.muted, fontSize = 12.sp)
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(devApps, key = { "dev_${it.id}_${it.name}" }) { devApp ->
                            AppCard(
                                app = devApp,
                                isInstalled = installed.containsKey(devApp.packageName),
                                isFavorite = favorites.contains(devApp.id.ifBlank { devApp.name }),
                                onClick = {
                                    developerFilter = null
                                    selectedApp = devApp
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        AnimatedVisibility(
            visible = showOnboarding,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(240)),
        ) {
            OnboardingScreen(
                themeMode = themeMode,
                onChangeTheme = onChangeTheme,
                onFinish = {
                    prefs.setOnboardingDone(true)
                    showOnboarding = false
                },
            )
        }
    }
}

@Composable
private fun HomeScreen(
    apps: List<AppEntry>,
    discoverApps: List<AppEntry>,
    config: StoreConfig,
    storeUpdate: ResolvedApk?,
    updatingStore: Boolean,
    storeUpdateProgress: Float,
    storeUpdateMsg: String?,
    onInstallStoreUpdate: (ResolvedApk) -> Unit,
    favorites: Set<String>,
    installed: Map<String, InstalledAppInfo>,
    loading: Boolean,
    onOpenApp: (AppEntry) -> Unit,
    onSeeMore: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val featured = remember(apps) { apps.filter { it.featured }.ifEmpty { apps.take(6) } }
    val favApps = remember(apps, favorites) { apps.filter { favorites.contains(it.id.ifBlank { it.name }) } }
    val grouped = remember(apps) {
        apps.groupBy { it.category.ifBlank { "Geral" } }
            .entries
            .sortedByDescending { it.value.size }
    }

    if (loading && apps.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = p.primary)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (storeUpdate != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = p.heroStart,
                    border = BorderStroke(1.dp, p.primary),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Nova versão do WzyPlay: ${storeUpdate.versionName}", color = p.text, fontWeight = FontWeight.Bold)
                        if (updatingStore) LinearProgressIndicator(progress = { storeUpdateProgress }, color = p.primary, modifier = Modifier.fillMaxWidth())
                        storeUpdateMsg?.let { Text(it, color = p.primary, fontSize = 12.sp) }
                        Button(enabled = !updatingStore, onClick = { onInstallStoreUpdate(storeUpdate) }, shape = RoundedCornerShape(12.dp)) {
                            Text(if (updatingStore) "Baixando..." else "Atualizar loja agora")
                        }
                    }
                }
            }
        }

        if (config.announcement.isNotBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    Text(config.announcement, color = p.text, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                }
            }
        }

        // Featured Hero Carousel
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader("Destaques", null)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(featured, key = { "feat_${it.id}_${it.name}" }) { app ->
                        FeaturedCard(app = app, onClick = { onOpenApp(app) })
                    }
                }
            }
        }

        // Favorites quick shelf
        if (favApps.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Seus favoritos", null)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(favApps, key = { "fav_${it.id}_${it.name}" }) { app ->
                            CompactAppCard(app = app, onClick = { onOpenApp(app) })
                        }
                    }
                }
            }
        }

        // Category shelves
        for ((cat, list) in grouped) {
            item(key = "cat_$cat") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("$cat (${list.size})", onSeeMore)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(list.take(18), key = { "${cat}_${it.id}_${it.name}" }) { app ->
                            CompactAppCard(app = app, isInstalled = installed.containsKey(app.packageName), onClick = { onOpenApp(app) })
                        }
                    }
                }
            }
        }

        // Live GitHub trending shelf
        if (discoverApps.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Em alta no GitHub", onSeeMore)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(discoverApps.take(12), key = { "trend_${it.id}" }) { app ->
                            CompactAppCard(app = app, onClick = { onOpenApp(app) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, onSeeMore: (() -> Unit)?) {
    val p = LocalWzyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        if (onSeeMore != null) {
            Text(
                "Ver mais",
                color = p.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onSeeMore),
            )
        }
    }
}

@Composable
private fun FeaturedCard(app: AppEntry, onClick: () -> Unit) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.width(290.dp).clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .background(Brush.linearGradient(listOf(p.heroStart, p.surface)))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppIconBox(app = app, size = 56)
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.category.uppercase(), color = p.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(app.name, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val s = formatStars(app.stars)
                    Text(
                        if (s.isNotBlank()) "${app.author} • ★ $s" else app.author,
                        color = p.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(app.description, color = p.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(color = p.primary, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        "Obter",
                        color = p.onPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactAppCard(app: AppEntry, isInstalled: Boolean = false, onClick: () -> Unit) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
        modifier = Modifier.width(126.dp).clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppIconBox(app = app, size = 60)
            Text(
                app.name,
                color = p.text,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val s = formatStars(app.stars)
            Text(
                when {
                    isInstalled -> "Instalado"
                    s.isNotBlank() -> "★ $s"
                    else -> app.category
                },
                color = if (isInstalled || s.isNotBlank()) p.primary else p.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun DiscoverScreen(
    localApps: List<AppEntry>,
    githubApps: List<AppEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    category: String,
    onCategoryChange: (String) -> Unit,
    loading: Boolean,
    errorMsg: String?,
    onSearchSubmit: () -> Unit,
    installed: Map<String, InstalledAppInfo>,
    favorites: Set<String>,
    onOpenApp: (AppEntry) -> Unit,
) {
    val p = LocalWzyPalette.current
    var visibleLimit by remember(query, category) { mutableStateOf(40) }
    val cats = listOf("Todos", "Mídia", "Utilitários", "Jogos", "Internet", "Privacidade", "Leitura", "Dev")

    val localFiltered = remember(localApps, query, category) {
        rankSearchResults(localApps, query, category)
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Buscar por nome, categoria ou autor...") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Limpar")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f),
            )
            FilledIconButton(onClick = onSearchSubmit, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Filled.Search, contentDescription = "Buscar no GitHub")
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats) { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { onCategoryChange(cat) },
                    label = { Text(cat) },
                )
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (localFiltered.isNotEmpty()) {
                item {
                    Text("No catálogo (${localFiltered.size})", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                items(localFiltered.take(visibleLimit), key = { "loc_${it.id}_${it.name}" }) { app ->
                    AppCard(
                        app = app,
                        isInstalled = installed.containsKey(app.packageName),
                        isFavorite = favorites.contains(app.id.ifBlank { app.name }),
                        onClick = { onOpenApp(app) },
                    )
                }
                if (localFiltered.size > visibleLimit) {
                    item {
                        OutlinedButton(
                            onClick = { visibleLimit += 40 },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Carregar mais (${localFiltered.size - visibleLimit} restantes)")
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Descoberta ao vivo (GitHub)", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (loading) CircularProgressIndicator(color = p.primary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }

            if (errorMsg != null) {
                item { Text(errorMsg, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }

            items(githubApps, key = { "gh_${it.id}" }) { app ->
                AppCard(
                    app = app,
                    isInstalled = false,
                    isFavorite = favorites.contains(app.id),
                    onClick = { onOpenApp(app) },
                )
            }
        }
    }
}

@Composable
private fun InstalledAppsScreen(
    apps: List<AppEntry>,
    trackedApps: List<AppEntry>,
    installed: Map<String, InstalledAppInfo>,
    latestVersions: Map<String, String>,
    history: List<DownloadRecord>,
    onAddTrackedUrl: (String) -> Result<AppEntry>,
    onRemoveTracked: (String) -> Unit,
    onUpdateAll: (List<AppEntry>) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    onRefresh: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val matched = remember(apps, installed) { apps.filter { installed.containsKey(it.packageName) } }
    val outdatedApps = remember(matched, installed, latestVersions) {
        matched.filter { app ->
            val inst = installed[app.packageName] ?: return@filter false
            val available = latestVersions[app.id.ifBlank { app.packageName }] ?: app.displayVersion
            isNewerVersion(inst.versionName, available)
        }
    }
    var trackInput by remember { mutableStateOf("") }
    var trackMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Universal repository tracker (GitHub / GitLab / Codeberg / direct APK)
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Rastrear qualquer app por link", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Cole um link do GitHub, GitLab, Codeberg ou .apk direto para acompanhar aqui.", color = p.muted, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = trackInput,
                            onValueChange = { trackInput = it },
                            placeholder = { Text("https://github.com/autor/app") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                onAddTrackedUrl(trackInput)
                                    .onSuccess { added ->
                                        trackMsg = "Adicionado: ${added.name} (${added.source})"
                                        trackInput = ""
                                    }
                                    .onFailure { err ->
                                        trackMsg = err.message ?: "Link inválido."
                                    }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Add")
                        }
                    }
                    trackMsg?.let { Text(it, color = p.primary, fontSize = 12.sp) }
                }
            }
        }

        if (trackedApps.isNotEmpty()) {
            item {
                Text("Links rastreados (${trackedApps.size})", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            items(trackedApps, key = { "trk_${it.id}" }) { app ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenApp(app) },
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AppIconBox(app = app, size = 44)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.name, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(app.source, color = p.primary, fontSize = 11.sp)
                        }
                        IconButton(onClick = { onRemoveTracked(app.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remover", tint = p.muted)
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Apps instalados (${matched.size})", color = p.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (outdatedApps.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = {
                                WzySounds.tap()
                                onUpdateAll(outdatedApps)
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text("Atualizar todos (${outdatedApps.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = onRefresh) { Text("Verificar", color = p.primary) }
                }
            }
        }

        if (matched.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                    Text("Nenhum aplicativo do catálogo está instalado neste aparelho ainda.", color = p.muted, modifier = Modifier.padding(20.dp))
                }
            }
        } else {
            items(matched, key = { it.id.ifBlank { it.name } }) { app ->
                val instInfo = installed[app.packageName]
                val instVer = instInfo?.versionName.orEmpty()
                val latestVer = latestVersions[app.id.ifBlank { app.packageName }] ?: app.displayVersion
                val hasUpdate = (app.versionCode > 0 && (instInfo?.versionCode ?: 0L) > 0L && app.versionCode > (instInfo?.versionCode ?: 0L)) ||
                    isNewerVersion(instVer, latestVer)
                AppCard(
                    app = app,
                    isInstalled = true,
                    installedVersion = instVer,
                    updateAvailableVersion = if (hasUpdate) latestVer else null,
                    onClick = { onOpenApp(app) },
                )
            }
        }

        if (history.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Histórico de downloads (${history.size})", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            items(history.take(12), key = { "${it.appId}_${it.timestampMs}" }) { item ->
                Surface(shape = RoundedCornerShape(14.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${item.appName} (${item.versionName})", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(item.fileName, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("SHA-256: ${item.sha256.take(18)}...", color = p.primary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigScreen(
    themeMode: ThemeMode,
    accentPreset: AccentPreset,
    vtApiKey: String,
    totalAppsCount: Int,
    installedCount: Int,
    favoritesCount: Int,
    trackedCount: Int,
    downloadsCount: Int,
    onChangeTheme: (ThemeMode) -> Unit,
    onChangeAccent: (AccentPreset) -> Unit,
    onSaveVtKey: (String) -> Unit,
    config: StoreConfig,
    storeUpdate: ResolvedApk?,
    updatingStore: Boolean,
    onInstallStoreUpdate: (ResolvedApk) -> Unit,
    onClearCache: () -> Unit,
    onSupportAd: ((String) -> Unit) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    var adStatus by remember { mutableStateOf<String?>(null) }
    var cacheMsg by remember { mutableStateOf<String?>(null) }
    var sweepBytes by remember { mutableStateOf(CacheSweep.getDownloadsBytes(context)) }
    var sweepCount by remember { mutableStateOf(CacheSweep.getDownloadsCount(context)) }
    var sweepMsg by remember { mutableStateOf<String?>(null) }
    var vtDraft by remember { mutableStateOf(vtApiKey) }
    var vtSaved by remember { mutableStateOf(false) }
    var autoCheckEnabled by remember { mutableStateOf(UpdateScheduler.isEnabled(context)) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Surface(shape = RoundedCornerShape(22.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("WzyPlay", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = p.primary)
                    Text("Versão ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})", color = p.text, fontSize = 14.sp)
                    Text("Desenvolvido por ${WzyConfig.DEVELOPER}", color = p.muted, fontSize = 13.sp)
                    if (storeUpdate != null) {
                        Spacer(Modifier.height(6.dp))
                        Button(enabled = !updatingStore, onClick = { onInstallStoreUpdate(storeUpdate) }, shape = RoundedCornerShape(12.dp)) {
                            Text("Atualizar para ${storeUpdate.versionName}")
                        }
                    } else if (config.latestStoreVersion.isNotBlank()) {
                        Text("Loja atualizada (${config.latestStoreVersion})", color = p.primary, fontSize = 12.sp)
                    }
                }
            }
        }

        // Theme & palette selector
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Aparência", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onChangeTheme(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    Text("Cor de destaque", color = p.muted, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AccentPreset.entries) { preset ->
                            FilterChip(
                                selected = accentPreset == preset,
                                onClick = { onChangeAccent(preset) },
                                label = { Text(preset.label) },
                            )
                        }
                    }
                }
            }
        }

        // Background update notifications toggle
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notificações de atualização", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "Verifica em segundo plano a cada 12h e avisa quando sair nova versão.",
                            color = p.muted,
                            fontSize = 12.sp,
                        )
                    }
                    Switch(
                        checked = autoCheckEnabled,
                        onCheckedChange = { enabled ->
                            autoCheckEnabled = enabled
                            UpdateScheduler.setEnabled(context, enabled)
                        },
                    )
                }
            }
        }

        // VirusTotal optional key + written PT-BR guide
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Verificação de segurança (VirusTotal)", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Opcional: consulte o SHA-256 dos APKs em dezenas de antivírus sem enviar o arquivo.\n1. Crie uma conta grátis em virustotal.com.\n2. Abra seu perfil → Chave de API (API key).\n3. Cole a chave abaixo e salve.",
                        color = p.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    OutlinedTextField(
                        value = vtDraft,
                        onValueChange = {
                            vtDraft = it
                            vtSaved = false
                        },
                        placeholder = { Text("Cole sua API key do VirusTotal...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                onSaveVtKey(vtDraft)
                                vtSaved = true
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Salvar chave")
                        }
                        TextButton(onClick = { onOpenUrl("https://www.virustotal.com/gui/join-us") }) {
                            Text("Obter chave grátis", color = p.primary)
                        }
                    }
                    if (vtSaved) Text("Chave salva localmente no aparelho.", color = p.primary, fontSize = 12.sp)
                }
            }
        }

        // Unity Ads optional support
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = p.heroStart, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Apoiar o WzyPlay", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Opcional: assista a um anúncio curto para apoiar o projeto.", color = p.muted, fontSize = 12.sp)
                    Button(onClick = { onSupportAd { adStatus = it } }, shape = RoundedCornerShape(12.dp)) {
                        Text("Assistir anúncio opcional")
                    }
                    adStatus?.let { Text(it, color = p.primary, fontSize = 12.sp) }
                }
            }
        }

        // Stats overview
        item {
            Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Estatísticas da sua loja", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatMini("Catálogo", totalAppsCount.toString())
                        StatMini("Instalados", installedCount.toString())
                        StatMini("Favoritos", favoritesCount.toString())
                        StatMini("Rastreados", trackedCount.toString())
                        StatMini("Downloads", downloadsCount.toString())
                    }
                }
            }
        }

        // Sweep leftover APKs
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = p.surface,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth().clickable {
                    val res = CacheSweep.cleanDownloadedApks(context)
                    sweepBytes = CacheSweep.getDownloadsBytes(context)
                    sweepCount = CacheSweep.getDownloadsCount(context)
                    sweepMsg = if (res.filesRemoved > 0) {
                        "Removidos ${res.filesRemoved} APK(s) • ${ApkInstaller.formatBytes(res.bytesFreed)} liberados."
                    } else {
                        "Nenhum APK temporário sobrando."
                    }
                },
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Limpeza de APKs baixados", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        sweepMsg ?: "$sweepCount arquivo(s) • ${ApkInstaller.formatBytes(sweepBytes)} em cache",
                        color = if (sweepMsg != null) p.primary else p.muted,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = p.surface,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth().clickable {
                    onClearCache()
                    cacheMsg = "Cache limpo e catálogo recarregado."
                },
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Limpar cache offline", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(cacheMsg ?: "Recarrega os dados do catálogo direto do servidor.", color = if (cacheMsg != null) p.primary else p.muted, fontSize = 12.sp)
                }
            }
        }

        item { ActionRow("Site oficial", WzyConfig.WEBSITE_URL) { onOpenUrl(WzyConfig.WEBSITE_URL) } }
        item { ActionRow("Catálogo WzyPlay-Data", WzyConfig.DATA_REPO_URL) { onOpenUrl(WzyConfig.DATA_REPO_URL) } }
        item { ActionRow("Sugerir novo aplicativo", WzyConfig.SUBMIT_APP_URL) { onOpenUrl(WzyConfig.SUBMIT_APP_URL) } }
        item { ActionRow("Política de privacidade", WzyConfig.PRIVACY_URL) { onOpenUrl(WzyConfig.PRIVACY_URL) } }

        item {
            Text("© 2026 WzyPlay — Todos os direitos reservados a ${WzyConfig.DEVELOPER}.", color = p.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun StatMini(label: String, value: String) {
    val p = LocalWzyPalette.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = p.primary, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Text(label, color = p.muted, fontSize = 10.sp)
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    val p = LocalWzyPalette.current
    Surface(shape = RoundedCornerShape(16.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(subtitle, color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun AppIconBox(app: AppEntry, size: Int) {
    val p = LocalWzyPalette.current
    var imageFailed by remember(app.icon) { mutableStateOf(false) }
    val gradientColors = remember(app.category, app.name) {
        val c = app.category.lowercase()
        when {
            c.contains("port") || c.contains("jogo") -> listOf(Color(0xFF7C3AED), Color(0xFF2563EB))
            c.contains("mídia") || c.contains("media") -> listOf(Color(0xFFEC4899), Color(0xFFF97316))
            c.contains("privacidade") || c.contains("segur") -> listOf(Color(0xFF059669), Color(0xFF0D9488))
            c.contains("dev") || c.contains("ferramenta") -> listOf(Color(0xFF0284C7), Color(0xFF4F46E5))
            else -> listOf(Color(0xFF10B981), Color(0xFF06B6D4))
        }
    }
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.26f).dp))
            .background(
                if (app.icon.startsWith("http") && !imageFailed) {
                    Brush.linearGradient(listOf(p.surfaceHigh, p.surfaceHigh))
                } else {
                    Brush.linearGradient(gradientColors)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (app.icon.startsWith("http") && !imageFailed) {
            AsyncImage(
                model = app.icon,
                contentDescription = app.name,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                app.name.trim().take(2).uppercase().ifBlank { "W" },
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size * 0.34f).sp,
            )
        }
    }
}

@Composable
private fun AppCard(
    app: AppEntry,
    isInstalled: Boolean,
    isFavorite: Boolean = false,
    installedVersion: String? = null,
    updateAvailableVersion: String? = null,
    onClick: () -> Unit,
) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = p.surface,
        border = BorderStroke(1.dp, if (updateAvailableVersion != null) p.primary else p.border),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIconBox(app = app, size = 54)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        app.name,
                        color = p.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isFavorite) Icon(Icons.Filled.Favorite, contentDescription = null, tint = p.primary, modifier = Modifier.size(14.dp))
                }
                val s = formatStars(app.stars)
                Text(
                    buildString {
                        append(app.category.ifBlank { "Geral" })
                        if (app.author.isNotBlank()) append(" • ${app.author}")
                        if (s.isNotBlank()) append(" • ★ $s")
                    },
                    color = p.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        updateAvailableVersion != null -> "Atualização: $installedVersion → $updateAvailableVersion"
                        isInstalled -> "Atualizado${installedVersion?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}"
                        else -> app.description.ifBlank { app.displayVersion }
                    },
                    color = if (updateAvailableVersion != null || isInstalled) p.primary else p.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = p.muted)
        }
    }
}

@Composable
private fun AppDetailScreen(
    app: AppEntry,
    relatedApps: List<AppEntry>,
    installedInfo: InstalledAppInfo?,
    isFavorite: Boolean,
    isUpdateIgnored: Boolean = false,
    vtApiKey: String,
    onToggleFavorite: () -> Unit,
    onToggleIgnoreUpdate: () -> Unit = {},
    onHideApp: () -> Unit = {},
    onOpenDeveloper: (String) -> Unit = {},
    onDownloadRecorded: (DownloadRecord) -> Unit,
    onOpenRelated: (AppEntry) -> Unit,
    repo: CatalogRepository,
    onBack: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var resolving by remember { mutableStateOf(false) }
    var allReleases by remember { mutableStateOf<List<ResolvedRelease>>(emptyList()) }
    var selectedReleaseIdx by remember { mutableStateOf(0) }
    var variants by remember { mutableStateOf<List<ResolvedApk>>(emptyList()) }
    var selectedVariant by remember { mutableStateOf<ResolvedApk?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var lastSha256 by remember { mutableStateOf(app.sha256.takeIf { it.isNotBlank() }) }
    var inspection by remember { mutableStateOf<ApkInspectionReport?>(null) }
    var vtStatus by remember { mutableStateOf<String?>(null) }
    var vtChecking by remember { mutableStateOf(false) }
    var fullscreenIndex by remember { mutableStateOf<Int?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var translatedDesc by remember(app.id, app.description) { mutableStateOf(app.description) }
    var translatedNotes by remember(app.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(app.id, app.description) {
        if (app.description.isNotBlank() && !AutoTranslator.looksPortuguese(app.description)) {
            translatedDesc = AutoTranslator.ensurePortuguese(repo.client, app.description)
        }
    }

    LaunchedEffect(selectedVariant?.notes) {
        val rawNotes = selectedVariant?.notes.orEmpty()
        if (rawNotes.isBlank()) {
            translatedNotes = null
        } else {
            val clean = formatReleaseNotes(rawNotes)
            translatedNotes = if (AutoTranslator.looksPortuguese(clean)) clean else AutoTranslator.ensurePortuguese(repo.client, clean)
        }
    }

    LaunchedEffect(app) {
        resolving = true
        statusText = null
        vtStatus = null
        selectedReleaseIdx = 0
        lastSha256 = app.sha256.takeIf { it.isNotBlank() }
        repo.resolveAllReleases(app)
            .onSuccess { rels ->
                allReleases = rels
                val first = rels.firstOrNull()
                if (first != null) {
                    variants = first.variants
                    selectedVariant = first.preferred
                }
            }
            .onFailure { statusText = it.message ?: "Download indisponível." }
        resolving = false
    }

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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(p.bg.copy(alpha = 0.97f)),
            ) {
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
                    Text(
                        "${pagerState.currentPage + 1} / ${shots.size}",
                        color = p.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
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

    Scaffold(
        containerColor = p.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                title = { Text(app.name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = p.text) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = p.text)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val shareText = "${app.name} no WzyPlay\n${app.repoUrl.ifBlank { WzyConfig.WEBSITE_URL }}"
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching { context.startActivity(Intent.createChooser(sendIntent, "Compartilhar ${app.name}")) }
                        },
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Compartilhar", tint = p.muted)
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favoritar",
                            tint = if (isFavorite) p.primary else p.muted,
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Mais opções", tint = p.muted)
                        }
                        DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (isUpdateIgnored) "Reativar avisos de atualização" else "Ignorar atualizações") },
                                leadingIcon = { Icon(Icons.Filled.NotificationsOff, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleIgnoreUpdate()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Ocultar aplicativo da loja") },
                                leadingIcon = { Icon(Icons.Filled.VisibilityOff, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    onHideApp()
                                },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        val resolved = selectedVariant
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AppIconBox(app = app, size = 76)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(app.name, color = p.text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            buildString {
                                append(app.author.ifBlank { "Desenvolvedor independente" })
                                if (app.source.isNotBlank()) append(" • ${app.source}")
                            },
                            color = p.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable(enabled = app.author.isNotBlank()) {
                                WzySounds.tap()
                                onOpenDeveloper(app.author)
                            },
                        )
                        val s = formatStars(app.stars)
                        Text(
                            buildString {
                                append(app.category.ifBlank { "Geral" })
                                append(" • ${resolved?.versionName ?: app.displayVersion}")
                                if (s.isNotBlank()) append(" • ★ $s")
                            },
                            color = p.muted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            // Play Store-style 4-card info summary grid
            item {
                val verText = (resolved?.versionName ?: app.displayVersion).take(14)
                val abiText = resolved?.abiLabel ?: "Universal"
                val sizeText = when {
                    resolved != null && resolved.sizeBytes > 0L -> ApkInstaller.formatBytes(resolved.sizeBytes)
                    app.sizeBytes > 0L -> ApkInstaller.formatBytes(app.sizeBytes)
                    app.size.isNotBlank() -> app.size
                    else -> "—"
                }
                val starsText = formatStars(app.stars).ifBlank { app.source.ifBlank { "Oficial" } }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailInfoTile("Versão", verText, Modifier.weight(1f))
                        DetailInfoTile("Arquitetura", abiText, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DetailInfoTile("Tamanho", sizeText, Modifier.weight(1f))
                        DetailInfoTile("Popularidade", if (app.stars > 0) "★ $starsText" else starsText, Modifier.weight(1f))
                    }
                }
            }

            if (allReleases.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Versões disponíveis (${allReleases.size})", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(allReleases) { idx, rel ->
                                FilterChip(
                                    selected = selectedReleaseIdx == idx,
                                    onClick = {
                                        WzySounds.tap()
                                        selectedReleaseIdx = idx
                                        variants = rel.variants
                                        selectedVariant = rel.preferred
                                    },
                                    label = { Text(rel.versionName.ifBlank { "v${idx + 1}" }, fontSize = 12.sp) },
                                )
                            }
                        }
                    }
                }
            }

            if (variants.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Arquitetura / variante do APK", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(variants, key = { it.downloadUrl }) { v ->
                                FilterChip(
                                    selected = selectedVariant?.downloadUrl == v.downloadUrl,
                                    onClick = { selectedVariant = v },
                                    label = {
                                        Text("${v.abiLabel} • ${ApkInstaller.formatBytes(v.sizeBytes)}", fontSize = 12.sp)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        enabled = !resolving && !downloading && resolved != null,
                        onClick = {
                            val target = resolved ?: return@Button
                            scope.launch {
                                downloading = true
                                progress = 0f
                                statusText = "Baixando ${target.fileName}..."
                                ApkInstaller.downloadApk(
                                    context = context,
                                    client = repo.client,
                                    url = target.downloadUrl,
                                    fileName = target.fileName,
                                    wifiOnly = LocalPrefs(context).isWifiOnly(),
                                    onProgress = { prog ->
                                        progress = prog
                                        WzyDownloadNotifier.showProgress(context, app.id.ifBlank { app.name }, app.name, prog)
                                    },
                                ).onSuccess { dl ->
                                    WzyDownloadNotifier.showComplete(context, app.id.ifBlank { app.name }, app.name)
                                    lastSha256 = dl.sha256
                                    ApkInspector.inspect(context, dl.file)
                                        .onSuccess { inspection = it }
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
                                    val prefsLocal = LocalPrefs(context)
                                    val silentDone = if (prefsLocal.isSilentInstallEnabled() && SilentInstallBridge.hasRootBinary() && dl.file.name.endsWith(".apk", ignoreCase = true)) {
                                        statusText = "Instalando silenciosamente..."
                                        SilentInstallBridge.trySilentInstallApk(dl.file).onSuccess { msg ->
                                            statusText = msg
                                            WzySounds.success()
                                        }.isSuccess
                                    } else {
                                        false
                                    }
                                    if (!silentDone) {
                                        statusText = "Concluído (${ApkInstaller.formatBytes(dl.sizeBytes)}). Abrindo instalador..."
                                        BundleInstaller.installPackageOrBundle(context, dl.file)
                                            .onFailure { statusText = "Erro ao abrir instalador: ${it.message}" }
                                    }
                                }.onFailure { err ->
                                    WzyDownloadNotifier.dismiss(context, app.id.ifBlank { app.name })
                                    statusText = err.message ?: "Falha no download."
                                }
                                downloading = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(
                            when {
                                resolving -> "Verificando release..."
                                downloading -> "Baixando ${(progress * 100).toInt()}%"
                                installedInfo != null -> "Atualizar / Reinstalar"
                                else -> "Baixar e instalar APK"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                    }

                    if (installedInfo != null && app.packageName.isNotBlank()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = {
                                    WzySounds.tap()
                                    runCatching {
                                        context.packageManager.getLaunchIntentForPackage(app.packageName)?.let {
                                            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(it)
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Abrir", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    WzySounds.tap()
                                    runCatching {
                                        val uninstallIntent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(uninstallIntent)
                                    }
                                },
                                modifier = Modifier.weight(1f).height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Filled.Delete, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Desinstalar", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (downloading) {
                        LinearProgressIndicator(progress = { progress }, color = p.primary, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)))
                    }
                    if (resolved != null) {
                        Text("Arquivo: ${resolved.fileName} (${resolved.abiLabel}) • ${ApkInstaller.formatBytes(resolved.sizeBytes)}", color = p.muted, fontSize = 12.sp)
                    }
                    statusText?.let { Text(it, color = p.primary, fontSize = 12.sp) }
                    inspection?.let { rep ->
                        Surface(shape = RoundedCornerShape(14.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("Inspeção do APK", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("SDK: min ${rep.minSdk} • target ${rep.targetSdk} • ABIs: ${rep.abis.joinToString(", ")}", color = p.muted, fontSize = 11.sp)
                                when (rep.signatureMatchesInstalled) {
                                    true -> Text("Assinatura compatível com o app instalado", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    false -> Text("Assinatura diferente do app instalado (pode exigir desinstalar antes)", color = MaterialTheme.colorScheme.error, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    null -> Text("App ainda não instalado neste aparelho", color = p.muted, fontSize = 11.sp)
                                }
                                if (rep.certSha256.isNotBlank()) {
                                    Text("Certificado: ${rep.certSha256.take(29)}...", color = p.muted, fontSize = 10.sp)
                                }
                                Text(
                                    if (rep.sensitivePermissions.isEmpty()) "Permissões sensíveis: nenhuma (${rep.permissions.size} total)"
                                    else "Permissões sensíveis (${rep.sensitivePermissions.size}/${rep.permissions.size}): ${rep.sensitivePermissions.joinToString(", ") { it.substringAfterLast('.') }}",
                                    color = if (rep.sensitivePermissions.isEmpty()) p.primary else p.text,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                    lastSha256?.let { hash ->
                        var copiedSha by remember(hash) { mutableStateOf(false) }
                        Surface(shape = RoundedCornerShape(12.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("SHA-256", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    TextButton(
                                        onClick = {
                                            WzySounds.tap()
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", hash))
                                            copiedSha = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    ) {
                                        Text(if (copiedSha) "Copiado!" else "Copiar", fontSize = 11.sp, color = p.primary)
                                    }
                                }
                                Text(hash, color = p.muted, fontSize = 11.sp)
                                OutlinedButton(
                                    enabled = !vtChecking,
                                    onClick = {
                                        scope.launch {
                                            vtChecking = true
                                            vtStatus = "Consultando VirusTotal..."
                                            VirusTotalClient.lookupSha256(repo.client, vtApiKey, hash)
                                                .onSuccess { vtStatus = it.statusText }
                                                .onFailure { vtStatus = it.message ?: "Erro ao consultar." }
                                            vtChecking = false
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text(if (vtChecking) "Consultando..." else "Verificar no VirusTotal", fontSize = 12.sp)
                                }
                                vtStatus?.let { Text(it, color = p.primary, fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }

            if (app.screenshots.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(app.screenshots.take(8)) { idx, img ->
                            AsyncImage(
                                model = img,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(180.dp)
                                    .height(310.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(p.surfaceHigh)
                                    .clickable { fullscreenIndex = idx },
                            )
                        }
                    }
                }
            }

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
                                    .onFailure { err ->
                                        packStatus = "Falha ao importar: ${err.message}"
                                    }
                                importingPack = false
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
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

            item {
                Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sobre este app", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(translatedDesc.ifBlank { "Sem descrição cadastrada." }, color = p.muted, fontSize = 14.sp, lineHeight = 20.sp)
                        if (app.packageName.isNotBlank()) Text("Pacote: ${app.packageName}", color = p.muted, fontSize = 12.sp)
                    }
                }
            }

            if (resolved != null && resolved.notes.isNotBlank()) {
                item {
                    val cleanNotes = translatedNotes ?: remember(resolved.notes) { formatReleaseNotes(resolved.notes) }
                    Surface(shape = RoundedCornerShape(18.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("O que há de novo", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(cleanNotes, color = p.muted, fontSize = 13.sp, lineHeight = 19.sp)
                        }
                    }
                }
            }

            if (app.repoUrl.startsWith("http")) {
                item {
                    OutlinedButton(
                        onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app.repoUrl))) } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Abrir fonte oficial")
                    }
                }
            }

            if (relatedApps.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Aplicativos relacionados", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(relatedApps, key = { "rel_${it.id}_${it.name}" }) { relApp ->
                                CompactAppCard(app = relApp, onClick = { onOpenRelated(relApp) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailInfoTile(label: String, value: String, modifier: Modifier = Modifier) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, color = p.muted, fontSize = 11.sp)
        }
    }
}

internal fun formatReleaseNotes(raw: String): String {
    return raw
        .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), "")
        .replace(Regex("<[^>]+>"), "")
        .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
        .replace(Regex("(?m)^#{1,6}\\s*"), "")
        .replace("**", "")
        .replace("__", "")
        .replace("`", "")
        .replace(Regex("(?m)^[-*]\\s+"), "• ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
        .take(1000)
}
