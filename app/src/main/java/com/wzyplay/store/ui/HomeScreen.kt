package com.wzyplay.store.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.wzyplay.store.data.*
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.WzySounds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

private fun groupedCardShape(index: Int, count: Int): Shape {
    if (count <= 1) return RoundedCornerShape(22.dp)
    return when (index) {
        0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
        count - 1 -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
        else -> RoundedCornerShape(8.dp)
    }
}

enum class SortOption(val label: String) {
    RECENT("Adicionados recentemente"),
    STARS("Mais estrelados"),
    NAME("Nome (A-Z)"),
}

private val RichCardColorsDark = listOf(
    Color(0xFF2B3048),
    Color(0xFF285E1E),
    Color(0xFF6B1D1B),
    Color(0xFF1A575B),
    Color(0xFF3E2457),
    Color(0xFF5D4B1B),
)

private val HeroBannerColorsDark = listOf(
    Color(0xFF265C43),
    Color(0xFF1B3F72),
    Color(0xFF61521C),
    Color(0xFF472566),
    Color(0xFF1A5663),
)

private val PastelCardColorsLight = listOf(
    Color(0xFFE5ECFF),
    Color(0xFFFFE4E6),
    Color(0xFFDDF5E9),
    Color(0xFFFFF1DB),
    Color(0xFFEEE5FF),
)

@Composable
fun ExpressiveHomeScreen(
    apps: List<AppEntry>,
    discoverApps: List<AppEntry>,
    config: StoreConfig,
    storeUpdate: ResolvedApk?,
    updatingStore: Boolean,
    storeUpdateProgress: Float,
    storeUpdateMsg: String?,
    expandingIndex: Boolean,
    indexError: String?,
    favorites: Set<String>,
    hiddenApps: Set<String> = emptySet(),
    customPacks: List<CustomAppPack> = emptyList(),
    refreshMascot: MascotKind = MascotKind.CAT,
    installed: Map<String, InstalledAppInfo>,
    activeDownloads: List<ActiveDownload>,
    updatesCount: Int,
    firstUpdateApp: AppEntry? = null,
    searchHint: String = "Buscar aplicativos...",
    showOsFilters: Boolean = false,
    showPortFilters: Boolean = false,
    initialFavoritesOnly: Boolean = false,
    compactMode: Boolean,
    modernLayout: Boolean,
    performanceMode: Boolean,
    isLightTheme: Boolean,
    onInstallStoreUpdate: (ResolvedApk) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenUpdates: () -> Unit,
    onUpdateAll: () -> Unit = {},
    onOpenGuardian: () -> Unit = {},
    onOpenReleases: () -> Unit = {},
    onOpenWrapped: () -> Unit = {},
    onOpenPack: (AppPackView) -> Unit = {},
    onCreatePack: () -> Unit = {},
    onOpenDownloadsSheet: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSubmitApp: () -> Unit,
    onQuickDownload: (AppEntry) -> Unit,
    onToggleFavorite: (AppEntry) -> Unit,
    onOpenInstalledApp: (String) -> Unit,
    onOpenApp: (AppEntry) -> Unit,
    onRetryIndex: () -> Unit,
    onDockVisibleChange: (Boolean) -> Unit = {},
) {
    val p = LocalWzyPalette.current
    var selectedCategory by remember { mutableStateOf("Início") }
    var selectedOs by remember { mutableStateOf("Todos os sistemas") }
    var selectedPortPlatform by remember { mutableStateOf("Android") }
    var onlyFavorites by remember(initialFavoritesOnly) { mutableStateOf(initialFavoritesOnly) }
    var onlyInstalled by remember { mutableStateOf(false) }
    var sortOption by remember { mutableStateOf(SortOption.STARS) }
    var showSortMenu by remember { mutableStateOf(false) }
    var visibleLimit by remember(selectedCategory, selectedOs, selectedPortPlatform, onlyFavorites, onlyInstalled, sortOption) { mutableStateOf(40) }

    val visibleCatalog = remember(apps, hiddenApps, showPortFilters, selectedPortPlatform) {
        val visible = if (hiddenApps.isEmpty()) apps else apps.filterNot { hiddenApps.contains(it.id.ifBlank { it.name }) }
        if (!showPortFilters) visible else visible.filter {
            it.category.equals(if (selectedPortPlatform == "Android") "Ports Android" else "Ports PC", ignoreCase = true)
        }
    }

    LaunchedEffect(showPortFilters, selectedPortPlatform) {
        if (showPortFilters) selectedCategory = "Início"
    }

    val categories = remember(visibleCatalog, showPortFilters) {
        if (showPortFilters) listOf("Início") else {
            visibleCatalog.map { it.category.ifBlank { "Utilitários" } }.distinct()
                .filterNot { it.equals("Ports & Jogos", ignoreCase = true) }
                .sorted()
                .let { listOf("Início") + it }
        }
    }

    val sortedApps = remember(visibleCatalog, selectedCategory, selectedOs, onlyFavorites, onlyInstalled, sortOption, favorites, installed) {
        val base = visibleCatalog.filter { app ->
            val matchCat = selectedCategory == "Início" || app.category.equals(selectedCategory, ignoreCase = true)
            val matchFav = !onlyFavorites || favorites.contains(app.id.ifBlank { app.name })
            val matchInst = !onlyInstalled || installed.containsKey(app.packageName)
            val matchOs = if (!showOsFilters || selectedOs == "Todos os sistemas") {
                true
            } else {
                val hay = "${app.downloadUrl} ${app.name} ${app.description} ${app.platform}".lowercase()
                when (selectedOs) {
                    "Windows" -> hay.contains(".exe") || hay.contains(".msi") || hay.contains("win")
                    "macOS" -> hay.contains(".dmg") || hay.contains("mac") || hay.contains("darwin")
                    "Linux" -> hay.contains(".appimage") || hay.contains(".deb") || hay.contains("linux")
                    else -> true
                }
            }
            matchCat && matchFav && matchInst && matchOs
        }
        when (sortOption) {
            SortOption.RECENT -> base
            SortOption.STARS -> base.sortedByDescending { it.stars }
            SortOption.NAME -> base.sortedBy { it.name.lowercase() }
        }
    }

    val featured = remember(visibleCatalog) {
        visibleCatalog.filter { it.featured }
            .sortedByDescending { it.stars }
            .ifEmpty { visibleCatalog.take(5) }
            .take(5)
    }
    val recommended = remember(visibleCatalog, favorites, installed) {
        SmartRecommendationEngine.recommend(
            apps = visibleCatalog,
            favorites = favorites,
            installedPackages = installed.keys.map { it.lowercase() }.toSet(),
            limit = 14,
        )
    }
    val catCounts = remember(visibleCatalog) {
        visibleCatalog.groupingBy { it.category.ifBlank { "Utilitários" } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(10)
    }
    val topShelves = remember(visibleCatalog, catCounts) {
        catCounts.take(6).mapNotNull { entry ->
            val list = visibleCatalog.filter { it.category.equals(entry.key, ignoreCase = true) }
                .sortedByDescending { it.stars }
                .take(12)
            if (list.size >= 3) entry.key to list else null
        }
    }
    val mostPopular = remember(visibleCatalog) {
        visibleCatalog.filter { it.stars > 0 }.sortedByDescending { it.stars }.take(12)
    }
    val hiddenGems = remember(visibleCatalog) {
        visibleCatalog.filter { it.stars in 1..250 && it.downloadUrl.isNotBlank() }
            .sortedBy { it.stars }
            .take(9)
    }
    val cardTints = if (isLightTheme) PastelCardColorsLight else RichCardColorsDark
    val heroTints = if (isLightTheme) PastelCardColorsLight else HeroBannerColorsDark
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showScrollTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }

    // Auto-hide bottom dock on scroll down, show on scroll up or top
    var prevIndex by remember { mutableStateOf(0) }
    var prevOffset by remember { mutableStateOf(0) }
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        val curIdx = listState.firstVisibleItemIndex
        val curOff = listState.firstVisibleItemScrollOffset
        if (curIdx == 0 && curOff < 40) {
            onDockVisibleChange(true)
        } else if (curIdx > prevIndex || (curIdx == prevIndex && curOff > prevOffset + 24)) {
            onDockVisibleChange(false)
        } else if (curIdx < prevIndex || (curIdx == prevIndex && curOff < prevOffset - 24)) {
            onDockVisibleChange(true)
        }
        prevIndex = curIdx
        prevOffset = curOff
    }

    val packs = remember(visibleCatalog, customPacks) { buildRecommendedPacks(visibleCatalog, customPacks) }
    val pullState = rememberPullToRefreshState()

    Box(modifier = Modifier.fillMaxSize()) {
    PullToRefreshBox(
        state = pullState,
        isRefreshing = expandingIndex,
        onRefresh = onRetryIndex,
        indicator = {
            if (expandingIndex || pullState.distanceFraction > 0.08f) {
                Surface(
                    shape = CircleShape,
                    color = p.surface,
                    border = BorderStroke(1.5.dp, p.primary),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .size(54.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        PixelMascot(refreshMascot, size = 34.dp)
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Expressive Top Bar (Pill Search + Guardian Shield + Megaphone + Settings Badge + Profile)
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.weight(1f).height(46.dp).clickable {
                        WzySounds.tap()
                        onOpenSearch()
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 8.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Surface(color = p.primary, shape = CircleShape) {
                            Icon(Icons.Filled.PlayArrow, null, tint = p.onPrimary, modifier = Modifier.padding(6.dp).size(16.dp))
                        }
                        Text(
                            searchHint,
                            color = p.muted,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.Filled.GppGood,
                            contentDescription = "Guardian",
                            tint = Color(0xFFFF6B8B),
                            modifier = Modifier
                                .size(22.dp)
                                .clickable {
                                    WzySounds.tap()
                                    onOpenGuardian()
                                },
                        )
                    }
                }

                IconButton(
                    onClick = {
                        WzySounds.tap()
                        onOpenReleases()
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Filled.Campaign, contentDescription = "Novidades", tint = p.text, modifier = Modifier.size(22.dp))
                }

                IconButton(
                    onClick = {
                        WzySounds.tap()
                        onOpenSettings()
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    BadgedBox(badge = {
                        if (updatesCount > 0 || storeUpdate != null) {
                            Badge(containerColor = p.primary, contentColor = p.onPrimary) {
                                Text((updatesCount + if (storeUpdate != null) 1 else 0).toString())
                            }
                        }
                    }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Configurações", tint = p.text, modifier = Modifier.size(22.dp))
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = p.surfaceHigh,
                    border = BorderStroke(1.dp, p.border),
                    modifier = Modifier.size(36.dp).clickable {
                        WzySounds.tap()
                        onOpenWrapped()
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("W", color = p.primary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    }
                }
            }
        }

        if (showPortFilters) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Tipo de port", color = p.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        listOf("Android", "PC").forEach { platform ->
                            val selected = selectedPortPlatform == platform
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    WzySounds.tap()
                                    selectedPortPlatform = platform
                                },
                                label = { Text("Ports para $platform") },
                                leadingIcon = {
                                    Icon(
                                        if (platform == "Android") Icons.Filled.Android else Icons.Filled.Computer,
                                        contentDescription = null,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // 2. Sort Button + Heart Filter + Category Pills
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item {
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = p.surface,
                            border = BorderStroke(1.dp, p.border),
                            modifier = Modifier.size(38.dp).clickable { showSortMenu = true },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.SwapVert, contentDescription = "Ordenar", tint = p.text, modifier = Modifier.size(18.dp))
                            }
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            SortOption.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt.label, fontWeight = if (sortOption == opt) FontWeight.Bold else FontWeight.Normal) },
                                    leadingIcon = {
                                        RadioButton(selected = sortOption == opt, onClick = null)
                                    },
                                    onClick = {
                                        sortOption = opt
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }

                item {
                    val favBg by animateColorAsState(if (onlyFavorites) p.primary else p.surface, label = "favBg")
                    Surface(
                        shape = CircleShape,
                        color = favBg,
                        border = BorderStroke(1.dp, if (onlyFavorites) p.primary else p.border),
                        modifier = Modifier.size(38.dp).clickable {
                            WzySounds.tap()
                            onlyFavorites = !onlyFavorites
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (onlyFavorites) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Lista de desejos e favoritos",
                                tint = if (onlyFavorites) p.onPrimary else p.text,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                item {
                    val instBg by animateColorAsState(if (onlyInstalled) p.primary else p.surface, label = "instBg")
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = instBg,
                        border = BorderStroke(1.dp, if (onlyInstalled) p.primary else p.border),
                        modifier = Modifier.clickable {
                            WzySounds.tap()
                            onlyInstalled = !onlyInstalled
                        },
                    ) {
                        Text(
                            text = "Instalados",
                            color = if (onlyInstalled) p.onPrimary else p.text,
                            fontWeight = if (onlyInstalled) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                        )
                    }
                }

                items(categories) { cat ->
                    val selected = selectedCategory == cat
                    val chipBg by animateColorAsState(if (selected) p.primary else p.surface, label = "catBg")
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = chipBg,
                        border = BorderStroke(1.dp, if (selected) p.primary else p.border),
                        modifier = Modifier
                            .animateContentSize()
                            .clickable {
                                WzySounds.tap()
                                selectedCategory = cat
                            },
                    ) {
                        Text(
                            text = cat,
                            color = if (selected) p.onPrimary else p.text,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // 2b. PC OS Filter Pills (Todos os sistemas / Windows / macOS / Linux)
        if (showOsFilters) {
            item {
                val osOptions = listOf("Todos os sistemas", "Windows", "macOS", "Linux")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(osOptions) { os ->
                        val active = selectedOs == os
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) p.primary else p.surface,
                            border = BorderStroke(1.dp, if (active) p.primary else p.border),
                            modifier = Modifier.clickable {
                                WzySounds.tap()
                                selectedOs = os
                            },
                        ) {
                            Text(
                                os,
                                color = if (active) p.onPrimary else p.text,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }
        }

        // 3. App Count + "+ Enviar app"
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    when {
                        expandingIndex -> "${sortedApps.size} aplicativos • sincronizando..."
                        indexError != null -> "${sortedApps.size} apps • toque para tentar"
                        else -> "${sortedApps.size} aplicativos • ${sortOption.label}"
                    },
                    color = if (indexError != null) MaterialTheme.colorScheme.error else p.muted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f).clickable(enabled = indexError != null) { onRetryIndex() },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable(onClick = onOpenSubmitApp),
                ) {
                    Icon(Icons.Filled.AddCircleOutline, null, tint = p.primary, modifier = Modifier.size(16.dp))
                    Text("Enviar app", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Store self-update banner if available
        if (storeUpdate != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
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

        // Modern Home Mode vs Category List Mode
        if (selectedCategory == "Início" && !onlyFavorites && !onlyInstalled && modernLayout) {
            // 4. Hero Banner Carousel with Auto-Scroll, Scale Parallax & Animated Dot Indicators
            if (featured.isNotEmpty()) {
                item {
                    val pagerState = rememberPagerState(pageCount = { featured.size })
                    LaunchedEffect(pagerState, featured.size, performanceMode) {
                        if (featured.size > 1 && !performanceMode) {
                            while (true) {
                                delay(5000L)
                                if (!pagerState.isScrollInProgress) {
                                    val next = (pagerState.currentPage + 1) % featured.size
                                    pagerState.animateScrollToPage(next)
                                }
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            pageSpacing = 12.dp,
                        ) { page ->
                            val app = featured[page]
                            val heroColor = heroTints[page % heroTints.size]
                            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                            val scale = 1f - (pageOffset * 0.04f)
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = heroColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(178.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = 1f - (pageOffset * 0.25f)
                                    }
                                    .clickable { onOpenApp(app) },
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    // Soft organic accent shape on the right
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .offset(x = 26.dp, y = 24.dp)
                                            .size(160.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.08f)),
                                    )
                                    // Top-left app icon
                                    Box(modifier = Modifier.align(Alignment.TopStart).padding(18.dp)) {
                                        HomeAppIcon(app = app, size = 46)
                                    }
                                    // Tilted visual preview on right
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .padding(end = 18.dp, top = 12.dp)
                                            .graphicsLayer { rotationZ = -6f },
                                    ) {
                                        if (app.screenshots.isNotEmpty()) {
                                            AsyncImage(
                                                model = app.screenshots.first(),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .width(118.dp)
                                                    .height(126.dp)
                                                    .clip(RoundedCornerShape(18.dp)),
                                            )
                                        } else {
                                            HomeAppIcon(app = app, size = 92)
                                        }
                                    }
                                    // Bottom-left title + category/author
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth(0.58f)
                                            .padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(app.name, color = if (isLightTheme) p.text else Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${app.category} • ${app.author.ifBlank { app.source }}",
                                            color = if (isLightTheme) p.muted else Color.White.copy(alpha = 0.78f),
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        // Pager indicator dots (animated spring pill)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(featured.size) { idx ->
                                val active = pagerState.currentPage == idx
                                val dotWidth by animateDpAsState(
                                    targetValue = if (active) 22.dp else 6.dp,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                                    label = "dotW",
                                )
                                val dotColor by animateColorAsState(if (active) p.primary else p.border, label = "dotC")
                                Box(
                                    modifier = Modifier
                                        .height(6.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                            }
                        }
                    }
                }
            }

            // 5. Updates Strip ("1 atualização • Nome • Atualizar tudo")
            if (updatesCount > 0) {
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable(onClick = onOpenUpdates),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (firstUpdateApp != null) {
                                HomeAppIcon(app = firstUpdateApp, size = 42)
                            } else {
                                Surface(color = p.heroStart, shape = CircleShape) {
                                    Icon(Icons.Filled.SystemUpdate, null, tint = p.primary, modifier = Modifier.padding(10.dp).size(22.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (updatesCount == 1) "1 atualização" else "$updatesCount atualizações",
                                    color = p.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                )
                                Text(
                                    firstUpdateApp?.name ?: "Toque para revisar e atualizar",
                                    color = p.muted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Surface(
                                color = p.surfaceHigh,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.clickable {
                                    WzySounds.tap()
                                    onUpdateAll()
                                },
                            ) {
                                Text("Atualizar tudo", color = p.text, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                            }
                        }
                    }
                }
            }

            // 6. Rich Tall Colorful "Recomendados para Você" Cards with Centered Icon Halo
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WzySectionHeading(
                        title = "Recomendados para você",
                        subtitle = "Sugestões locais com base nos seus favoritos e apps ainda não instalados",
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(recommended.size, key = { "rec_${recommended[it].id}_$it" }) { idx ->
                            val app = recommended[idx]
                            val tint = cardTints[idx % cardTints.size]
                            val onCard = if (isLightTheme) p.text else Color.White
                            val onCardMuted = if (isLightTheme) p.muted else Color.White.copy(alpha = 0.72f)
                            WzyReveal(delayMillis = (idx % 7) * 24) {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = tint,
                                modifier = Modifier.width(156.dp).height(212.dp).clickable { onOpenApp(app) },
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(104.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = if (isLightTheme) 0.45f else 0.12f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            HomeAppIcon(app = app, size = 76)
                                        }
                                    }
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(app.name, color = onCard, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(app.category, color = onCardMuted, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }

            // 7. "Novos e atualizados" horizontal icon shelf
            if (sortedApps.isNotEmpty()) {
                item {
                    WzyReveal {
                        HorizontalAppIconShelf(
                            title = "Novos e atualizados",
                            apps = sortedApps.take(14),
                            installed = installed,
                            onSeeAll = onOpenSearch,
                            onOpenApp = onOpenApp,
                        )
                    }
                }
            }

            // 8. "Navegar por categoria" square category cards with counts
            if (catCounts.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            WzySectionHeading("Navegar por categoria", "Deslize os cartões e toque em um para filtrar")
                            Text("Deslize os cartões e toque em um para filtrar", color = p.muted, fontSize = 12.sp)
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(catCounts) { idx, entry ->
                                val (catIcon, catColor) = categoryVisual(entry.key, idx)
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = p.surface,
                                    border = BorderStroke(1.dp, p.border),
                                    modifier = Modifier.width(114.dp).clickable {
                                        WzySounds.tap()
                                        selectedCategory = entry.key
                                    },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Surface(color = catColor.copy(alpha = 0.22f), shape = RoundedCornerShape(18.dp)) {
                                            Icon(catIcon, null, tint = catColor, modifier = Modifier.padding(14.dp).size(26.dp))
                                        }
                                        Text(entry.key, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${entry.value} apps", color = p.muted, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 9. "Melhores em [Categoria]" horizontal shelves
            topShelves.forEach { (catName, shelfApps) ->
                item(key = "shelf_$catName") {
                    WzyReveal(delayMillis = (catName.length % 5) * 28) {
                        HorizontalAppIconShelf(
                            title = "Melhores em $catName",
                            apps = shelfApps,
                            installed = installed,
                            onSeeAll = {
                                WzySounds.tap()
                                selectedCategory = catName
                            },
                            onOpenApp = onOpenApp,
                        )
                    }
                }
            }

            // 9b. "Pacotes recomendados" + "+ Criar pacote"
            if (packs.isNotEmpty()) {
                item(key = "recommended_packs") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Pacotes recomendados", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                                Text("Coleções de apps prontos para instalar", color = p.muted, fontSize = 12.sp)
                            }
                            TextButton(onClick = { WzySounds.tap(); onCreatePack() }) {
                                Text("+ Criar", color = p.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(packs, key = { it.id }) { pack ->
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = pack.color,
                                    modifier = Modifier.width(172.dp).height(152.dp).clickable {
                                        WzySounds.tap()
                                        onOpenPack(pack)
                                    },
                                ) {
                                    Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                pack.apps.take(2).forEach { a -> HomeAppIcon(app = a, size = 36) }
                                            }
                                            Surface(color = Color.White.copy(alpha = 0.2f), shape = RoundedCornerShape(999.dp)) {
                                                Text(pack.badge, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                            }
                                        }
                                        Column {
                                            Text(pack.title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pack.apps.size} aplicativos", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 10. "Mais populares" numbered multi-column ranking (by GitHub stars)
            if (mostPopular.size >= 3) {
                item(key = "ranking_popular") {
                    WzyReveal {
                        NumberedRankingShelf(
                            title = "Mais populares",
                            subtitle = "Mais favoritados com estrela no GitHub",
                            apps = mostPopular,
                            onOpenApp = onOpenApp,
                        )
                    }
                }
            }

            // 11. "Joias escondidas" numbered multi-column ranking (fewer stars, verified APKs)
            if (hiddenGems.size >= 3) {
                item(key = "ranking_gems") {
                    WzyReveal(delayMillis = 90) {
                        NumberedRankingShelf(
                            title = "Joias escondidas",
                            subtitle = "Menos estrelas, mas valem muito a pena",
                            apps = hiddenGems,
                            onOpenApp = onOpenApp,
                        )
                    }
                }
            }
        } else {
            // Category / Classic / Favorites list with A-Z headers when sorted by Name
            val listVisible = sortedApps.take(visibleLimit)
            if (listVisible.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PixelMascot(MascotKind.BOT, size = 56.dp)
                        Text(if (onlyFavorites) "Sua lista de desejos está vazia. Toque no coração de um app para salvá-lo aqui." else "Nenhum aplicativo encontrado neste filtro.", color = p.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                    }
                }
            } else if (sortOption == SortOption.NAME) {
                val grouped = listVisible.groupBy { app ->
                    val ch = normalizeSearch(app.name).firstOrNull()?.uppercaseChar() ?: '#'
                    if (ch in 'A'..'Z') ch.toString() else "#"
                }
                grouped.forEach { (letter, groupApps) ->
                    item(key = "hdr_$letter") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(letter, color = p.primary, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            Text("${groupApps.size}", color = p.muted, fontSize = 12.sp)
                        }
                    }
                    itemsIndexed(groupApps, key = { _, it -> "az_${it.id}_${it.name}" }) { idx, app ->
                        val appKey = app.id.ifBlank { app.name }
                        val activeDl = activeDownloads.firstOrNull { it.appId == appKey }
                        SwipeableCategoryAppRow(
                            app = app,
                            compact = compactMode,
                            isInstalled = installed.containsKey(app.packageName),
                            isFavorite = favorites.contains(appKey),
                            downloadProgress = activeDl?.progress,
                            cardShape = groupedCardShape(idx, groupApps.size),
                            onQuickDownload = { onQuickDownload(app) },
                            onToggleFavorite = { onToggleFavorite(app) },
                            onOpenInstalled = { onOpenInstalledApp(app.packageName) },
                            onClick = { onOpenApp(app) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            } else {
                itemsIndexed(listVisible, key = { _, it -> "list_${it.id}_${it.name}" }) { idx, app ->
                    val appKey = app.id.ifBlank { app.name }
                    val activeDl = activeDownloads.firstOrNull { it.appId == appKey }
                    SwipeableCategoryAppRow(
                        app = app,
                        compact = compactMode,
                        isInstalled = installed.containsKey(app.packageName),
                        isFavorite = favorites.contains(appKey),
                        downloadProgress = activeDl?.progress,
                        cardShape = groupedCardShape(idx, listVisible.size),
                        onQuickDownload = { onQuickDownload(app) },
                        onToggleFavorite = { onToggleFavorite(app) },
                        onOpenInstalled = { onOpenInstalledApp(app.packageName) },
                        onClick = { onOpenApp(app) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        if (sortedApps.size > visibleLimit) {
            item {
                OutlinedButton(
                    onClick = { visibleLimit += 40 },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("Carregar mais (${sortedApps.size - visibleLimit} restantes)")
                }
            }
        }
    }
    }

    // Floating "Voltar ao topo" button
    AnimatedVisibility(
        visible = showScrollTop,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
        modifier = Modifier
            .align(Alignment.BottomStart)
            .navigationBarsPadding()
            .padding(start = 18.dp, bottom = 86.dp),
    ) {
        SmallFloatingActionButton(
            onClick = {
                WzySounds.tap()
                scope.launch { listState.animateScrollToItem(0) }
            },
            containerColor = p.surface,
            contentColor = p.primary,
            shape = CircleShape,
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Voltar ao topo")
        }
    }
    }
}

@Composable
private fun HomeSkeletonCards() {
    val p = LocalWzyPalette.current
    val pulse = rememberInfiniteTransition(label = "skel")
    val alpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "skelAlpha",
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(5) { idx ->
            Surface(
                shape = groupedCardShape(idx, 5),
                color = p.surface.copy(alpha = alpha),
                modifier = Modifier.fillMaxWidth().height(74.dp),
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(p.surfaceHigh))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.55f).height(12.dp).clip(CircleShape).background(p.surfaceHigh))
                        Box(Modifier.fillMaxWidth(0.35f).height(10.dp).clip(CircleShape).background(p.surfaceHigh))
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeableCategoryAppRow(
    app: AppEntry,
    compact: Boolean,
    isInstalled: Boolean,
    isFavorite: Boolean,
    downloadProgress: Float?,
    cardShape: Shape = RoundedCornerShape(22.dp),
    onQuickDownload: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenInstalled: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalWzyPalette.current
    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    WzySounds.pop()
                    onToggleFavorite()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    WzySounds.tap()
                    onQuickDownload()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
    )
    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier,
        backgroundContent = {
            val dir = swipeState.dismissDirection
            val bg = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> p.heroStart
                SwipeToDismissBoxValue.EndToStart -> p.primary.copy(alpha = 0.22f)
                else -> Color.Transparent
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(bg)
                    .padding(horizontal = 22.dp),
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) {
                    Row(modifier = Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (isFavorite) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite, null, tint = p.primary)
                        Text(if (isFavorite) "Remover favorito" else "Favoritar", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                    Row(modifier = Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Baixar rápido", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Icon(Icons.Filled.Download, null, tint = p.primary)
                    }
                }
            }
        },
    ) {
        CategoryAppRow(
            app = app,
            compact = compact,
            isInstalled = isInstalled,
            downloadProgress = downloadProgress,
            cardShape = cardShape,
            onQuickDownload = onQuickDownload,
            onOpenInstalled = onOpenInstalled,
            onClick = onClick,
        )
    }
}

@Composable
private fun CategoryAppRow(
    app: AppEntry,
    compact: Boolean,
    isInstalled: Boolean,
    downloadProgress: Float?,
    cardShape: Shape = RoundedCornerShape(22.dp),
    onQuickDownload: () -> Unit,
    onOpenInstalled: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalWzyPalette.current
    Surface(
        shape = cardShape,
        color = p.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HomeAppIcon(app = app, size = if (compact) 46 else 54)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(app.category, color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(app.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        append(app.author.ifBlank { app.source })
                        if (app.sizeBytes > 0L) append(" • ${ApkInstaller.formatBytes(app.sizeBytes)}")
                        if (isInstalled) append(" • Instalado")
                    },
                    color = p.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when {
                downloadProgress != null -> {
                    Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { downloadProgress.coerceIn(0.05f, 1f) },
                            color = p.primary,
                            trackColor = p.heroStart,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(38.dp),
                        )
                        Text("${(downloadProgress * 100).toInt()}%", color = p.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                isInstalled && app.packageName.isNotBlank() -> {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = p.heroStart,
                        modifier = Modifier.clickable(onClick = onOpenInstalled),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Abrir", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = p.primary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                else -> {
                    Surface(
                        shape = CircleShape,
                        color = p.heroStart,
                        modifier = Modifier.size(42.dp).clickable(onClick = onQuickDownload),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Download, contentDescription = "Baixar", tint = p.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeAppIcon(app: AppEntry, size: Int) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.28f).dp))
            .background(p.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (app.icon.startsWith("http")) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(app.icon).crossfade(true).build(),
                contentDescription = app.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                app.name.take(1).uppercase(),
                color = p.primary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size * 0.42f).sp,
            )
        }
    }
}

@Composable
private fun HorizontalAppIconShelf(
    title: String,
    apps: List<AppEntry>,
    installed: Map<String, InstalledAppInfo>,
    onSeeAll: () -> Unit,
    onOpenApp: (AppEntry) -> Unit,
) {
    val p = LocalWzyPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Surface(
                shape = CircleShape,
                color = p.surfaceHigh,
                modifier = Modifier.size(34.dp).clickable(onClick = onSeeAll),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Ver todos", tint = p.text, modifier = Modifier.size(18.dp))
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(apps, key = { "${title}_${it.id}_${it.name}" }) { app ->
                val isInst = installed.containsKey(app.packageName)
                Column(
                    modifier = Modifier.width(84.dp).clickable { onOpenApp(app) },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(modifier = Modifier.size(80.dp)) {
                        HomeAppIcon(app = app, size = 80)
                        if (isInst) {
                            Surface(
                                shape = CircleShape,
                                color = p.bg,
                                border = BorderStroke(1.5.dp, p.primary),
                                modifier = Modifier.align(Alignment.BottomEnd).size(22.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Check, null, tint = p.primary, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                    Text(app.name, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.category, color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun NumberedRankingShelf(
    title: String,
    subtitle: String,
    apps: List<AppEntry>,
    onOpenApp: (AppEntry) -> Unit,
) {
    val p = LocalWzyPalette.current
    val columns = remember(apps) { apps.chunked(3) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Text(subtitle, color = p.muted, fontSize = 12.sp)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(columns) { colIdx, colApps ->
                Column(
                    modifier = Modifier.width(276.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    colApps.forEachIndexed { rowIdx, app ->
                        val rank = colIdx * 3 + rowIdx + 1
                        val starTxt = when {
                            app.stars >= 1000 -> "%.1fk".format(app.stars / 1000.0).replace(".0k", "k")
                            else -> app.stars.toString()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenApp(app) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                rank.toString(),
                                color = p.muted,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp,
                                modifier = Modifier.width(24.dp),
                            )
                            HomeAppIcon(app = app, size = 48)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("★ $starTxt • ${app.category}", color = p.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun categoryVisual(category: String, idx: Int): Pair<androidx.compose.ui.graphics.vector.ImageVector, Color> {
    val lower = category.lowercase()
    val icon = when {
        "mídia" in lower || "vídeo" in lower -> Icons.Filled.Movie
        "músic" in lower || "áudio" in lower -> Icons.Filled.MusicNote
        "jogo" in lower || "game" in lower -> Icons.Filled.SportsEsports
        "privac" in lower || "segur" in lower -> Icons.Filled.Shield
        "leitura" in lower || "livro" in lower || "mang" in lower -> Icons.Filled.MenuBook
        "dev" in lower || "código" in lower -> Icons.Filled.Code
        "social" in lower || "chat" in lower -> Icons.Filled.Forum
        "internet" in lower || "naveg" in lower -> Icons.Filled.Public
        else -> Icons.Filled.Build
    }
    val palette = listOf(
        Color(0xFFD99B26),
        Color(0xFFE07A3F),
        Color(0xFFD9468F),
        Color(0xFF2FA4A9),
        Color(0xFF6366F1),
        Color(0xFF10B981),
    )
    return icon to palette[idx % palette.size]
}
