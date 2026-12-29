package com.wzyplay.store.ui

import com.wzyplay.store.platform.SilentInstallBridge
import com.wzyplay.store.platform.SilentInstallMode
import com.wzyplay.store.platform.UpdateCheckWorker
import kotlinx.coroutines.launch

import android.content.Intent
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.BuildConfig
import com.wzyplay.store.data.*
import com.wzyplay.store.platform.ApkInstaller
import com.wzyplay.store.platform.AppIconManager
import com.wzyplay.store.platform.AppIconStyle
import com.wzyplay.store.platform.CacheSweep
import com.wzyplay.store.platform.UpdateScheduler
import com.wzyplay.store.platform.WzySounds
import rikka.shizuku.Shizuku

private enum class SettingsSubPage { MAIN, VISUAL, NAV_AI, SECURITY }

private fun getStorageStats(): Pair<Double, Double> = runCatching {
    val stat = StatFs(Environment.getDataDirectory().path)
    val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
    val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
    freeGb to (totalGb - freeGb).coerceAtLeast(0.0)
}.getOrDefault(0.0 to 0.0)

@Composable
fun BentoSettingsScreen(
    themeMode: ThemeMode,
    accentPreset: AccentPreset,
    customAccentArgb: Int,
    materialYou: Boolean,
    fullscreenMode: Boolean,
    glassBar: Boolean,
    fontStyle: FontStylePreset,
    fontScale: Float,
    barScale: Float,
    refreshMascot: MascotKind,
    hiddenAppsCount: Int,
    compactMode: Boolean,
    wifiOnly: Boolean,
    modernLayout: Boolean,
    performanceMode: Boolean,
    pillBarStyle: Boolean,
    aiStarEnabled: Boolean,
    showPcTab: Boolean,
    showShizukuTab: Boolean,
    showMagiskTab: Boolean,
    adsWatched: Int,
    vtApiKey: String,
    activeDownloadsCount: Int,
    downloadsCount: Int,
    updatesCount: Int,
    totalAppsCount: Int,
    installedCount: Int,
    favoritesCount: Int,
    config: StoreConfig,
    storeUpdate: ResolvedApk?,
    updatingStore: Boolean,
    onChangeTheme: (ThemeMode) -> Unit,
    onChangeAccent: (AccentPreset) -> Unit,
    onChangeCustomAccent: (Int) -> Unit,
    onToggleMaterialYou: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleGlassBar: () -> Unit,
    onChangeFontStyle: (FontStylePreset) -> Unit,
    onChangeFontScale: (Float) -> Unit,
    onChangeBarScale: (Float) -> Unit,
    onChangeRefreshMascot: (MascotKind) -> Unit,
    onRestoreHiddenApps: () -> Unit,
    onToggleCompact: () -> Unit,
    onToggleWifiOnly: () -> Unit,
    onToggleLayout: () -> Unit,
    onTogglePerformanceMode: () -> Unit,
    onTogglePillBar: () -> Unit,
    onToggleAiStar: () -> Unit,
    onToggleExtraTab: (String) -> Unit,
    onOpenAi: () -> Unit,
    onOpenGuardian: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenSweep: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenExtras: () -> Unit,
    onOpenReleases: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenGuide: () -> Unit = {},
    onBackupExport: () -> Unit = {},
    onBackupRestore: () -> Unit = {},
    onOpenTracker: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    onChangeMaxConcurrent: (Int) -> Unit,
    onPickLocalApk: () -> Unit,
    onOpenDownloadsSheet: () -> Unit,
    onSaveVtKey: (String) -> Unit,
    onInstallStoreUpdate: (ResolvedApk) -> Unit,
    onClearCache: () -> Unit,
    onSupportAd: ((String) -> Unit) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    var subPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
    var autoCheckEnabled by remember { mutableStateOf(UpdateScheduler.isEnabled(context)) }
    var sweepBytes by remember { mutableStateOf(CacheSweep.getDownloadsBytes(context)) }
    var sweepCount by remember { mutableStateOf(CacheSweep.getDownloadsCount(context)) }
    var sweepMsg by remember { mutableStateOf<String?>(null) }
    var adStatus by remember { mutableStateOf<String?>(null) }
    var vtDraft by remember { mutableStateOf(vtApiKey) }
    var vtSaved by remember { mutableStateOf(false) }
    var ghTokenDraft by remember { mutableStateOf(LocalPrefs(context).getGithubToken()) }
    var ghTokenSaved by remember { mutableStateOf(false) }
    var activeIcon by remember { mutableStateOf(AppIconManager.current(context)) }
    var soundsOn by remember { mutableStateOf(WzySounds.isEnabled(context)) }
    val (freeGb, usedGb) = remember { getStorageStats() }
    val usedRatio = (usedGb / (freeGb + usedGb).coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

    BackHandler(enabled = subPage != SettingsSubPage.MAIN) {
        WzySounds.tap()
        subPage = SettingsSubPage.MAIN
    }

    AnimatedContent(
        targetState = subPage,
        transitionSpec = {
            if (targetState != SettingsSubPage.MAIN) {
                (slideInHorizontally(animationSpec = tween(240)) { it / 4 } + fadeIn(tween(220)))
                    .togetherWith(slideOutHorizontally(animationSpec = tween(200)) { -it / 6 } + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(animationSpec = tween(240)) { -it / 4 } + fadeIn(tween(220)))
                    .togetherWith(slideOutHorizontally(animationSpec = tween(200)) { it / 4 } + fadeOut(tween(180)))
            }
        },
        label = "settingsSubPage",
    ) { currentSub ->
    when (currentSub) {
    SettingsSubPage.VISUAL -> {
        SettingsSubScaffold("Visual e estilo", "Tema, paleta, ícone, fonte e barra", onBack = { subPage = SettingsSubPage.MAIN }) {
            // 5 visual theme preview cards
            item {
                SettingsGroupCard("Tema") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(ThemeMode.entries) { mode ->
                            val selected = themeMode == mode
                            val previewBg = when (mode) {
                                ThemeMode.LIGHT -> Color(0xFFF5F7F9)
                                ThemeMode.TWILIGHT -> Color(0xFF161925)
                                ThemeMode.OLED -> Color(0xFF000000)
                                else -> Color(0xFF0D1117)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    WzySounds.tap()
                                    onChangeTheme(mode)
                                },
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = previewBg,
                                    border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) p.primary else p.border),
                                    modifier = Modifier.width(64.dp).height(84.dp),
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(p.primary))
                                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(p.primary.copy(alpha = 0.4f)))
                                        }
                                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(p.muted.copy(alpha = 0.35f)))
                                        Box(Modifier.fillMaxWidth(0.7f).height(6.dp).clip(CircleShape).background(p.muted.copy(alpha = 0.25f)))
                                        Spacer(Modifier.weight(1f))
                                        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(p.primary.copy(alpha = 0.7f)))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(mode.label, color = if (selected) p.primary else p.muted, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard("Paleta de cores (10 temas + Criador)") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(AccentPreset.entries) { preset ->
                            val swatch = when (preset) {
                                AccentPreset.EMERALD -> Color(0xFF4BE3A4)
                                AccentPreset.OCEAN -> Color(0xFF5FB0FF)
                                AccentPreset.AMBER -> Color(0xFFFFC15E)
                                AccentPreset.VIOLET -> Color(0xFFB794FF)
                                AccentPreset.RUBY -> Color(0xFFFF6B8B)
                                AccentPreset.CYAN -> Color(0xFF38E2F7)
                                AccentPreset.ROSE -> Color(0xFFF687B3)
                                AccentPreset.LIME -> Color(0xFFA3E635)
                                AccentPreset.INDIGO -> Color(0xFF818CF8)
                                AccentPreset.CUSTOM -> Color(customAccentArgb)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clickable {
                                    WzySounds.tap()
                                    onChangeAccent(preset)
                                },
                            ) {
                                Box(Modifier.size(46.dp).clip(CircleShape).background(swatch), contentAlignment = Alignment.Center) {
                                    if (accentPreset == preset) Icon(Icons.Filled.Check, null, tint = Color(0xFF061812))
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(preset.label, color = if (accentPreset == preset) p.primary else p.muted, fontSize = 11.sp)
                            }
                        }
                    }

                    // Criador de Paleta Própria (HSV)
                    Spacer(Modifier.height(10.dp))
                    val hsv = remember(customAccentArgb) {
                        FloatArray(3).also { android.graphics.Color.colorToHSV(customAccentArgb, it) }
                    }
                    var hue by remember(customAccentArgb) { mutableStateOf(hsv[0]) }
                    var sat by remember(customAccentArgb) { mutableStateOf(hsv[1].coerceIn(0.35f, 1f)) }
                    var bri by remember(customAccentArgb) { mutableStateOf(hsv[2].coerceIn(0.45f, 1f)) }
                    val hexText = "#%06X".format(0xFFFFFF and customAccentArgb)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Criador de cor própria", color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(hexText, color = p.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Text("Matiz (${hue.toInt()}°)", color = p.muted, fontSize = 11.sp)
                    Slider(
                        value = hue,
                        onValueChange = {
                            hue = it
                            onChangeCustomAccent(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, bri)))
                        },
                        valueRange = 0f..360f,
                    )
                    Text("Saturação (${(sat * 100).toInt()}%)", color = p.muted, fontSize = 11.sp)
                    Slider(
                        value = sat,
                        onValueChange = {
                            sat = it
                            onChangeCustomAccent(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, bri)))
                        },
                        valueRange = 0.35f..1f,
                    )
                }
            }

            item {
                SettingsGroupCard("Material You, Tela Cheia e Fonte") {
                    ExtraTabToggleRow(
                        "Material You (Android 12+)",
                        "Usa as cores automáticas do papel de parede do aparelho",
                        materialYou,
                        onToggleMaterialYou,
                    )
                    ExtraTabToggleRow(
                        "Tela cheia imersiva",
                        "Oculta a barra de status com o WzyPlay aberto",
                        fullscreenMode,
                        onToggleFullscreen,
                    )
                    ExtraTabToggleRow(
                        "Barra de vidro",
                        "Barra de navegação flutuante semitransparente",
                        glassBar,
                        onToggleGlassBar,
                    )
                    Text("Estilo de fonte", color = p.muted, fontSize = 11.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(FontStylePreset.entries) { st ->
                            FilterChip(
                                selected = fontStyle == st,
                                onClick = { WzySounds.tap(); onChangeFontStyle(st) },
                                label = { Text(st.label) },
                            )
                        }
                    }
                }
            }

            item {
                SettingsGroupCard("Desempenho e economia") {
                    ExtraTabToggleRow(
                        "Modo Desempenho",
                        "Reduz animações automáticas para celulares mais simples e economia de bateria",
                        performanceMode,
                        onTogglePerformanceMode,
                    )
                }
            }

            item {
                SettingsGroupCard("Ícone do aplicativo") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(AppIconStyle.entries) { style ->
                            val selected = activeIcon == style
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) p.heroStart else p.surfaceHigh,
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) p.primary else p.border),
                                modifier = Modifier.clickable {
                                    WzySounds.pop()
                                    activeIcon = style
                                    AppIconManager.apply(context, style)
                                },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(style.bgHex)), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.PlayArrow, null, tint = Color(style.fgHex), modifier = Modifier.size(24.dp))
                                    }
                                    Text(style.label, color = if (selected) p.primary else p.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsGroupCard("Layout, fonte e barra") {
                    Text("Layout da loja", color = p.muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = modernLayout, onClick = { if (!modernLayout) onToggleLayout() }, label = { Text("Moderno") })
                        FilterChip(selected = !modernLayout, onClick = { if (modernLayout) onToggleLayout() }, label = { Text("Clássico") })
                    }
                    Text("Tamanho da fonte (${(fontScale * 100).toInt()}%)", color = p.muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.9f to "Pequena", 1.0f to "Padrão", 1.15f to "Grande").forEach { (sc, lbl) ->
                            FilterChip(selected = kotlin.math.abs(fontScale - sc) < 0.03f, onClick = { onChangeFontScale(sc) }, label = { Text(lbl) })
                        }
                    }
                    Text("Barra de navegação (${(barScale * 100).toInt()}%)", color = p.muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = pillBarStyle, onClick = { if (!pillBarStyle) onTogglePillBar() }, label = { Text("Pílula flutuante") })
                        FilterChip(selected = !pillBarStyle, onClick = { if (pillBarStyle) onTogglePillBar() }, label = { Text("Clássica") })
                    }
                    Slider(value = barScale, onValueChange = onChangeBarScale, valueRange = 0.85f..1.15f, steps = 5)
                }
            }
        }
    }

    SettingsSubPage.NAV_AI -> {
        SettingsSubScaffold("Navegação, Sons e IA", "Abas visíveis, efeitos sonoros e WzyPlay IA", onBack = { subPage = SettingsSubPage.MAIN }) {
            item {
                SettingsGroupCard("Abas extras da barra") {
                    ExtraTabToggleRow("PC", "Programas de Windows, macOS e Linux", showPcTab) { onToggleExtraTab("pc") }
                    ExtraTabToggleRow("Relay (Shizuku)", "Catálogo de apps Shizuku", showShizukuTab) { onToggleExtraTab("shizuku") }
                    ExtraTabToggleRow("Magisk", "Catálogo de módulos Root/KernelSU", showMagiskTab) { onToggleExtraTab("magisk") }
                }
            }
            item {
                SettingsGroupCard("WzyPlay IA & Sons") {
                    ExtraTabToggleRow("Estrela da IA", "Botão flutuante para abrir a IA em qualquer tela", aiStarEnabled) { onToggleAiStar() }
                    ExtraTabToggleRow("Efeitos sonoros", "Toques sutis e vibração ao navegar e interagir", soundsOn) {
                        soundsOn = !soundsOn
                        WzySounds.setEnabled(context, soundsOn)
                        if (soundsOn) WzySounds.pop()
                    }
                    var vol by remember { mutableStateOf(WzySounds.getVolume(context)) }
                    Text("Volume dos efeitos (${(vol * 100).toInt()}%)", color = p.muted, fontSize = 11.sp)
                    Slider(
                        value = vol,
                        onValueChange = {
                            vol = it
                            WzySounds.setVolume(context, it)
                        },
                        valueRange = 0f..1f,
                    )
                    Button(onClick = onOpenAi, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir WzyPlay IA", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    SettingsSubPage.SECURITY -> {
        SettingsSubScaffold("Segurança e Instalador", "Guardian, VirusTotal e APK local", onBack = { subPage = SettingsSubPage.MAIN }) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = p.heroStart,
                        border = BorderStroke(1.dp, p.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.weight(1f).clickable(onClick = onOpenGuardian),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Shield, null, tint = p.primary, modifier = Modifier.size(26.dp))
                            Text("Guardian", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            Text("Permissões e exportar APK", color = p.muted, fontSize = 11.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.border),
                        modifier = Modifier.weight(1f).clickable(onClick = onPickLocalApk),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.InstallMobile, null, tint = p.primary, modifier = Modifier.size(26.dp))
                            Text("APK local", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            Text("Instalar arquivo do celular", color = p.muted, fontSize = 11.sp)
                        }
                    }
                }
            }
            item {
                val prefsLocal = remember { LocalPrefs(context) }
                var installerMethod by remember { mutableStateOf(prefsLocal.getInstallerMethod()) }
                val shizukuInstalled = remember {
                    runCatching { context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0) != null }.getOrDefault(false)
                }
                SettingsGroupCard("Método de instalação") {
                    InstallerMethod.entries.forEach { method ->
                        val selected = installerMethod == method
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) p.heroStart else p.surfaceHigh,
                            border = BorderStroke(1.dp, if (selected) p.primary else p.border),
                            modifier = Modifier.fillMaxWidth().clickable {
                                WzySounds.tap()
                                installerMethod = method
                                prefsLocal.setInstallerMethod(method)
                            },
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                RadioButton(selected = selected, onClick = null)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(method.label, color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(method.subtitle, color = p.muted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    if (installerMethod == InstallerMethod.SHIZUKU) {
                        Text(
                            if (shizukuInstalled) "Shizuku detectado neste aparelho." else "Shizuku não detectado — instale pela aba Relay ou use o instalador padrão.",
                            color = if (shizukuInstalled) p.primary else p.muted,
                            fontSize = 11.sp,
                        )
                    } else if (installerMethod == InstallerMethod.WIRELESS_ADB) {
                        OutlinedButton(
                            onClick = {
                                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Abrir Opções do Desenvolvedor", fontSize = 12.sp)
                        }
                    }
                }
            }
            item {
                val prefsLocal = remember { LocalPrefs(context) }
                var maxDl by remember { mutableStateOf(prefsLocal.getMaxConcurrentDownloads()) }
                SettingsGroupCard("Fila de downloads simultâneos") {
                    Text("Escolha quantos APKs baixam ao mesmo tempo; os extras aguardam na fila.", color = p.muted, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3).forEach { n ->
                            FilterChip(
                                selected = maxDl == n,
                                onClick = {
                                    WzySounds.tap()
                                    maxDl = n
                                    prefsLocal.setMaxConcurrentDownloads(n)
                                    onChangeMaxConcurrent(n)
                                },
                                label = { Text("$n por vez") },
                            )
                        }
                    }
                }
            }
            item {
                SettingsGroupCard("Notificações de atualização") {
                    ExtraTabToggleRow("Checagem automática (12h)", "Avisa no celular quando sair nova versão", autoCheckEnabled) {
                        autoCheckEnabled = !autoCheckEnabled
                        UpdateScheduler.setEnabled(context, autoCheckEnabled)
                    }
                }
            }
            item {
                SettingsGroupCard("Personagem ao puxar para atualizar") {
                    Text("Escolha o mascote Pixel Art que aparece no Pull-to-Refresh.", color = p.muted, fontSize = 12.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(MascotKind.entries) { kind ->
                            val selected = refreshMascot == kind
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (selected) p.heroStart else p.surfaceHigh,
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) p.primary else p.border),
                                modifier = Modifier.clickable {
                                    WzySounds.pop()
                                    onChangeRefreshMascot(kind)
                                },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    PixelMascot(kind, size = 34.dp)
                                    Text(kind.label, color = if (selected) p.primary else p.text, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
            item {
                val prefsLocal = remember { LocalPrefs(context) }
                var includePre by remember { mutableStateOf(prefsLocal.isIncludePrereleases()) }
                var bgCheck by remember { mutableStateOf(prefsLocal.isBgUpdateCheckEnabled()) }
                var silentInstall by remember { mutableStateOf(prefsLocal.isSilentInstallEnabled()) }
                var dualBar by remember { mutableStateOf(prefsLocal.isDualBarEnabled()) }
                var detectedMode by remember { mutableStateOf(SilentInstallMode.STANDARD) }
                var shizukuMessage by remember { mutableStateOf<String?>(null) }
                val modeScope = rememberCoroutineScope()
                LaunchedEffect(Unit) { detectedMode = SilentInstallBridge.detectModeAsync(context) }
                DisposableEffect(context) {
                    val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
                        if (requestCode == SilentInstallBridge.SHIZUKU_PERMISSION_REQUEST_CODE) {
                            modeScope.launch { detectedMode = SilentInstallBridge.detectModeAsync(context) }
                            shizukuMessage = if (grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                "WzyPlay autorizado no Shizuku."
                            } else {
                                "A autorização do Shizuku foi negada."
                            }
                        }
                    }
                    Shizuku.addRequestPermissionResultListener(permissionListener)
                    onDispose { Shizuku.removeRequestPermissionResultListener(permissionListener) }
                }
                var glDraft by remember { mutableStateOf(prefsLocal.getGitlabToken()) }
                var cbDraft by remember { mutableStateOf(prefsLocal.getCodebergToken()) }
                var multiSaved by remember { mutableStateOf(false) }
                SettingsGroupCard("Automação, Shizuku/Root e Barra Dupla") {
                    ExtraTabToggleRow(
                        "Checar atualizações em segundo plano",
                        "Usa WorkManager (a cada 12h) para avisar novas versões",
                        bgCheck,
                    ) {
                        bgCheck = !bgCheck
                        prefsLocal.setBgUpdateCheckEnabled(bgCheck)
                        UpdateCheckWorker.syncSchedule(context, bgCheck, wifiOnly)
                    }
                    ExtraTabToggleRow(
                        "Instalação silenciosa (${detectedMode.label})",
                        "Instala APKs em segundo plano com Root autorizado ou Shizuku autorizado. Sem privilégio, abre o instalador Android.",
                        silentInstall,
                    ) {
                        silentInstall = !silentInstall
                        prefsLocal.setSilentInstallEnabled(silentInstall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Integração Shizuku", color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(
                                shizukuMessage ?: when (detectedMode) {
                                    SilentInstallMode.SHIZUKU -> "Conectado e autorizado para instalar APKs."
                                    SilentInstallMode.SHIZUKU_PENDING -> "Abra o Shizuku, inicie o serviço e autorize o WzyPlay."
                                    SilentInstallMode.ROOT -> "Root autorizado. Shizuku é opcional."
                                    else -> "Instalação silenciosa disponível após configurar Root ou Shizuku."
                                },
                                color = p.muted,
                                fontSize = 11.sp,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                shizukuMessage = null
                                if (!SilentInstallBridge.isShizukuInstalled(context)) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://shizuku.rikka.app/")))
                                    }.onFailure { shizukuMessage = "Não foi possível abrir o site do Shizuku." }
                                } else {
                                    SilentInstallBridge.requestShizukuPermission()
                                        .onFailure { shizukuMessage = it.message }
                                    modeScope.launch { detectedMode = SilentInstallBridge.detectModeAsync(context) }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(if (SilentInstallBridge.isShizukuInstalled(context)) "Autorizar" else "Obter Shizuku")
                        }
                    }
                    ExtraTabToggleRow(
                        "Segunda barra na pílula (Barra dupla)",
                        "Adiciona botão de camadas na barra inferior para alternar Barra 1 / Barra 2",
                        dualBar,
                    ) {
                        dualBar = !dualBar
                        prefsLocal.setDualBarEnabled(dualBar)
                    }
                }
                SettingsGroupCard("Pré-lançamentos e Tokens (GitLab / Codeberg)") {
                    ExtraTabToggleRow(
                        "Incluir pré-lançamentos (Beta/Alpha)",
                        "Permite instalar versões de teste mais recentes nos repositórios",
                        includePre,
                    ) {
                        includePre = !includePre
                        prefsLocal.setIncludePrereleases(includePre)
                    }
                    OutlinedTextField(
                        value = glDraft,
                        onValueChange = { glDraft = it; multiSaved = false },
                        placeholder = { Text("Token do GitLab (read_api)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = cbDraft,
                        onValueChange = { cbDraft = it; multiSaved = false },
                        placeholder = { Text("Token do Codeberg (read:repository)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                prefsLocal.setGitlabToken(glDraft)
                                prefsLocal.setCodebergToken(cbDraft)
                                multiSaved = true
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Salvar tokens") }
                        if (hiddenAppsCount > 0) {
                            OutlinedButton(onClick = { WzySounds.tap(); onRestoreHiddenApps() }, shape = RoundedCornerShape(12.dp)) {
                                Text("Reexibir ocultos ($hiddenAppsCount)", fontSize = 11.sp)
                            }
                        }
                    }
                    if (multiSaved) Text("Tokens salvos localmente.", color = p.primary, fontSize = 12.sp)
                }
            }
            item {
                SettingsGroupCard("Tokens das fontes (GitHub)") {
                    Text(
                        "Opcional: aumenta o limite da busca ao vivo e releases do GitHub de 60 para 5.000 requisições/hora.",
                        color = p.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    OutlinedTextField(
                        value = ghTokenDraft,
                        onValueChange = { ghTokenDraft = it; ghTokenSaved = false },
                        placeholder = { Text("ghp_... ou github_pat_...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                LocalPrefs(context).setGithubToken(ghTokenDraft)
                                ghTokenSaved = true
                                WzySounds.pop()
                            },
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Salvar token") }
                        TextButton(onClick = { onOpenUrl("https://github.com/settings/tokens/new?description=WzyPlay&scopes=public_repo") }) {
                            Text("Criar token", color = p.primary)
                        }
                    }
                    if (ghTokenSaved) Text("Token salvo localmente no aparelho.", color = p.primary, fontSize = 12.sp)
                }
            }
            item {
                SettingsGroupCard("VirusTotal (verificação SHA-256)") {
                    Text(
                        "Consulte o hash dos APKs sem enviar arquivos:\n1. Crie conta grátis em virustotal.com\n2. Perfil → API key → cole abaixo.",
                        color = p.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                    OutlinedTextField(
                        value = vtDraft,
                        onValueChange = { vtDraft = it; vtSaved = false },
                        placeholder = { Text("Chave API do VirusTotal") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSaveVtKey(vtDraft); vtSaved = true }, shape = RoundedCornerShape(12.dp)) { Text("Salvar") }
                        TextButton(onClick = { onOpenUrl("https://www.virustotal.com/gui/join-us") }) { Text("Obter chave", color = p.primary) }
                    }
                    if (vtSaved) Text("Chave salva localmente.", color = p.primary, fontSize = 12.sp)
                }
            }
        }
    }

    SettingsSubPage.MAIN -> {
    // ASYMMETRIC COLORFUL BENTO HUB
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onBack != null) {
                    IconButton(onClick = { WzySounds.tap(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = p.text)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Configurações", color = p.text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                    Text("WzyPlay v${BuildConfig.VERSION_NAME} • $totalAppsCount apps • ${WzyConfig.DEVELOPER}", color = p.muted, fontSize = 12.sp)
                }
                IconButton(onClick = { WzySounds.tap(); onOpenReleases() }) {
                    Icon(Icons.Filled.Campaign, contentDescription = "Novidades", tint = p.text)
                }
            }
        }

        // Customizable 2x3 Quick Shortcuts + Editor Pencil
        item {
            val prefsLocal = remember { LocalPrefs(context) }
            var shortcutIds by remember { mutableStateOf(prefsLocal.getQuickShortcuts()) }
            var showShortcutEditor by remember { mutableStateOf(false) }

            val allShortcuts = listOf(
                Triple("theme", "Tema", themeMode.label),
                Triple("autoupdate", "Atualização", if (autoCheckEnabled) "Ligado" else "Desligado"),
                Triple("wifi", "Somente Wi-Fi", if (wifiOnly) "Ligado" else "Desligado"),
                Triple("materialyou", "Material You", if (materialYou) "Ligado" else "Desligado"),
                Triple("compact", "Compacto", if (compactMode) "Ligado" else "Desligado"),
                Triple("perf", "Desempenho", if (performanceMode) "Ligado" else "Desligado"),
                Triple("sounds", "Sons", if (soundsOn) "Ligado" else "Desligado"),
                Triple("fullscreen", "Tela cheia", if (fullscreenMode) "Ligado" else "Desligado"),
                Triple("glass", "Barra vidro", if (glassBar) "Ligado" else "Desligado"),
            )

            if (showShortcutEditor) {
                AlertDialog(
                    onDismissRequest = { showShortcutEditor = false },
                    title = { Text("Editar atalhos rápidos", fontWeight = FontWeight.ExtraBold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Escolha até 6 blocos para o topo das Configurações:", color = p.muted, fontSize = 12.sp)
                            allShortcuts.forEach { (id, title, _) ->
                                val picked = shortcutIds.contains(id)
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        WzySounds.tap()
                                        shortcutIds = if (picked) {
                                            if (shortcutIds.size > 2) shortcutIds - id else shortcutIds
                                        } else {
                                            (shortcutIds + id).take(6)
                                        }
                                        prefsLocal.setQuickShortcuts(shortcutIds)
                                    }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(title, color = p.text, fontSize = 14.sp, fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal)
                                    Checkbox(checked = picked, onCheckedChange = null)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = { showShortcutEditor = false }) { Text("Concluído") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            shortcutIds = listOf("theme", "autoupdate", "wifi", "materialyou", "compact", "sounds")
                            prefsLocal.setQuickShortcuts(shortcutIds)
                        }) { Text("Redefinir") }
                    },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Atalhos rápidos", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    IconButton(onClick = { WzySounds.tap(); showShortcutEditor = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "Editar atalhos", tint = p.primary, modifier = Modifier.size(18.dp))
                    }
                }
                shortcutIds.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { id ->
                            when (id) {
                                "theme" -> QuickTile("Tema", themeMode.label, Icons.Filled.DarkMode, themeMode != ThemeMode.LIGHT, Modifier.weight(1f)) {
                                    WzySounds.tap()
                                    val next = when (themeMode) {
                                        ThemeMode.SYSTEM -> ThemeMode.LIGHT
                                        ThemeMode.LIGHT -> ThemeMode.TWILIGHT
                                        ThemeMode.TWILIGHT -> ThemeMode.DARK
                                        ThemeMode.DARK -> ThemeMode.OLED
                                        ThemeMode.OLED -> ThemeMode.SYSTEM
                                    }
                                    onChangeTheme(next)
                                }
                                "autoupdate" -> QuickTile("Atualização", if (autoCheckEnabled) "Ligado" else "Desligado", Icons.Filled.Autorenew, autoCheckEnabled, Modifier.weight(1f)) {
                                    WzySounds.tap(); autoCheckEnabled = !autoCheckEnabled; UpdateScheduler.setEnabled(context, autoCheckEnabled)
                                }
                                "wifi" -> QuickTile("Somente Wi-Fi", if (wifiOnly) "Ligado" else "Desligado", Icons.Filled.Wifi, wifiOnly, Modifier.weight(1f)) {
                                    WzySounds.tap(); onToggleWifiOnly()
                                }
                                "materialyou" -> QuickTile("Material You", if (materialYou) "Ligado" else "Desligado", Icons.Filled.Wallpaper, materialYou, Modifier.weight(1f)) {
                                    WzySounds.tap(); onToggleMaterialYou()
                                }
                                "compact" -> QuickTile("Compacto", if (compactMode) "Ligado" else "Desligado", Icons.Filled.ViewAgenda, compactMode, Modifier.weight(1f)) {
                                    WzySounds.tap(); onToggleCompact()
                                }
                                "perf" -> QuickTile("Desempenho", if (performanceMode) "Ligado" else "Desligado", Icons.Filled.Speed, performanceMode, Modifier.weight(1f)) {
                                    WzySounds.tap(); onTogglePerformanceMode()
                                }
                                "sounds" -> QuickTile("Sons", if (soundsOn) "Ligado" else "Desligado", Icons.AutoMirrored.Filled.VolumeUp, soundsOn, Modifier.weight(1f)) {
                                    soundsOn = !soundsOn; WzySounds.setEnabled(context, soundsOn); if (soundsOn) WzySounds.pop()
                                }
                                "fullscreen" -> QuickTile("Tela cheia", if (fullscreenMode) "Ligado" else "Desligado", Icons.Filled.Fullscreen, fullscreenMode, Modifier.weight(1f)) {
                                    WzySounds.tap(); onToggleFullscreen()
                                }
                                else -> QuickTile("Barra vidro", if (glassBar) "Ligado" else "Desligado", Icons.Filled.BlurOn, glassBar, Modifier.weight(1f)) {
                                    WzySounds.tap(); onToggleGlassBar()
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // Todo o resto — Colorful Asymmetric Bento Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text("Todo o resto", color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("Toque em qualquer card para configurar", color = p.muted, fontSize = 12.sp)
            }
        }

        // Wide Downloads Card (Navy Blue)
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF1A3A68),
                modifier = Modifier.fillMaxWidth().clickable { WzySounds.tap(); onOpenDownloadsSheet() },
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 24.dp, y = 24.dp)
                            .size(130.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
                                Icon(Icons.Filled.Download, null, tint = Color.White, modifier = Modifier.padding(10.dp).size(22.dp))
                            }
                            Surface(color = Color.White.copy(alpha = 0.85f), shape = CircleShape) {
                                Text(
                                    (activeDownloadsCount + updatesCount).toString(),
                                    color = Color(0xFF102442),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                        Text("Downloads", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                        Text("Fila, instalações e atualizações pendentes", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
                        Text("$activeDownloadsCount ativos • $downloadsCount prontos • $updatesCount atualizações", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Asymmetric Row: Tall Purple "Visual e estilo" on left + Stacked "Rede" & "Armazenamento" on right
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(236.dp)) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xFF4D1A78),
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable { WzySounds.tap(); subPage = SettingsSubPage.VISUAL },
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
                            Icon(Icons.Filled.Palette, null, tint = Color.White, modifier = Modifier.padding(10.dp).size(22.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Visual e estilo", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                            Text("Tema, cores, ícone e barra", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                Box(Modifier.size(22.dp).clip(CircleShape).background(p.primary))
                                Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF93C5FD)))
                                Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFFDE68A)))
                            }
                            Text("${accentPreset.label} • ${themeMode.label}", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ColorfulBentoTile(
                        title = "Rede",
                        subtitle = if (wifiOnly) "Somente Wi-Fi" else "Wi-Fi e dados",
                        icon = Icons.Filled.Wifi,
                        bgColor = Color(0xFF185364),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) { WzySounds.tap(); subPage = SettingsSubPage.SECURITY }

                    ColorfulBentoTile(
                        title = "Armazenamento",
                        subtitle = ApkInstaller.formatBytes(sweepBytes),
                        icon = Icons.Filled.CleaningServices,
                        bgColor = Color(0xFF754319),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) { WzySounds.tap(); onOpenSweep() }
                }
            }
        }

        // Row: Rastreador (Teal) + Sons & IA (Magenta)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(126.dp)) {
                ColorfulBentoTile(
                    title = "Rastreador",
                    subtitle = "$installedCount instalados",
                    icon = Icons.Filled.Radar,
                    bgColor = Color(0xFF145D61),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) { WzySounds.tap(); onOpenTracker() }

                ColorfulBentoTile(
                    title = "Sons & IA",
                    subtitle = if (aiStarEnabled) "IA e sons ativos" else "Personalizar",
                    icon = Icons.Filled.MusicNote,
                    bgColor = Color(0xFF661D6E),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) { WzySounds.tap(); subPage = SettingsSubPage.NAV_AI }
            }
        }

        // Wide Forest Green Card: WzyPlay Segurança (Guardian, VirusTotal e instalador)
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF1E6334),
                modifier = Modifier.fillMaxWidth().clickable { WzySounds.tap(); subPage = SettingsSubPage.SECURITY },
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .offset(x = 22.dp)
                            .size(110.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
                            Icon(Icons.Filled.Shield, null, tint = Color.White, modifier = Modifier.padding(10.dp).size(22.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("WzyPlay Segurança", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                        Text("Guardian, VirusTotal, APK local e instalador", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    }
                }
            }
        }

        // Row: Wrapped (Burgundy) + Comunidade (Deep Teal)
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(126.dp)) {
                ColorfulBentoTile(
                    title = "Wrapped",
                    subtitle = "Sua retrospectiva",
                    icon = Icons.Filled.BarChart,
                    bgColor = Color(0xFF6D1D46),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) { WzySounds.tap(); onOpenWrapped() }

                ColorfulBentoTile(
                    title = "Comunidade",
                    subtitle = "Mini-game e links",
                    icon = Icons.Filled.SportsEsports,
                    bgColor = Color(0xFF175D59),
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) { WzySounds.tap(); onOpenExtras() }
            }
        }

        // Storage & Limpeza Bento Card (opens dedicated Sweep screen)
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = p.surface,
                border = BorderStroke(1.dp, p.border),
                modifier = Modifier.fillMaxWidth().clickable {
                    WzySounds.tap()
                    onOpenSweep()
                },
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.CleaningServices, null, tint = p.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Limpeza (Sweep)", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text("$sweepCount APK(s) • ${ApkInstaller.formatBytes(sweepBytes)} — abrir painel completo", color = p.muted, fontSize = 12.sp)
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = p.muted)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("%.1f GB livres".format(freeGb), color = p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("%.1f GB usados".format(usedGb), color = p.muted, fontSize = 12.sp)
                    }
                    LinearProgressIndicator(progress = { usedRatio }, color = p.primary, trackColor = p.surfaceHigh, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape))
                    OutlinedButton(
                        onClick = {
                            WzySounds.tap()
                            onClearCache()
                            sweepMsg = "Cache do catálogo limpo e recarregado."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Limpar cache do catálogo e recarregar", fontSize = 12.sp)
                    }
                }
            }
        }

        // Abasteça o WzyPlay (Unity Ads)
        item {
            val goal = 3
            val adProgress = (adsWatched.coerceAtMost(goal).toFloat() / goal.toFloat())
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = p.heroStart,
                border = BorderStroke(1.dp, p.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().clickable { onSupportAd { adStatus = it } },
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Filled.RocketLaunch, null, tint = p.primary, modifier = Modifier.size(24.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Abasteça o WzyPlay", color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            Text(adStatus ?: "$adsWatched assistido(s) • faltam ${(goal - adsWatched).coerceAtLeast(0)} para Apoiador", color = p.primary, fontSize = 12.sp)
                        }
                        Icon(Icons.Filled.PlayArrow, null, tint = p.primary)
                    }
                    LinearProgressIndicator(progress = { adProgress }, color = p.primary, trackColor = p.surface, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
                }
            }
        }

        if (storeUpdate != null) {
            item {
                Button(enabled = !updatingStore, onClick = { onInstallStoreUpdate(storeUpdate) }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                    Text("Atualizar WzyPlay para ${storeUpdate.versionName}", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            item {
                OutlinedButton(
                    onClick = {
                        WzySounds.tap()
                        onClearCache()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Filled.SystemUpdate, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Verificar atualizações do WzyPlay (v${BuildConfig.VERSION_NAME})", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { WzySounds.tap(); onBackupExport() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.CloudUpload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Backup (.wzy)", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { WzySounds.tap(); onBackupRestore() },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restaurar", fontSize = 12.sp)
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        WzySounds.tap()
                        onOpenGuide()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Guia prático", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = {
                        WzySounds.tap()
                        onOpenReleases()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Versões", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = {
                        WzySounds.tap()
                        onOpenOnboarding()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Guia inicial", color = p.muted, fontSize = 12.sp)
                }
            }
        }
    }
    }
    }
    }
}

@Composable
private fun SettingsSubScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val p = LocalWzyPalette.current
    Scaffold(
        containerColor = p.bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = p.bg),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = p.text) }
                },
                title = {
                    Column {
                        Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                        Text(subtitle, color = p.muted, fontSize = 12.sp)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsGroupCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalWzyPalette.current
    Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            content()
        }
    }
}

@Composable
private fun BentoCategoryCard(title: String, subtitle: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalWzyPalette.current
    Surface(shape = RoundedCornerShape(24.dp), color = p.surface, border = BorderStroke(1.dp, p.border), modifier = modifier.height(118.dp).clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Surface(color = p.heroStart, shape = CircleShape) {
                Icon(icon, null, tint = p.primary, modifier = Modifier.padding(8.dp).size(20.dp))
            }
            Column {
                Text(title, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ExtraTabToggleRow(title: String, subtitle: String, checked: Boolean, onToggle: () -> Unit) {
    val p = LocalWzyPalette.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = p.muted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun QuickTile(title: String, subtitle: String, icon: ImageVector, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalWzyPalette.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (active) p.primary else p.surface,
        border = BorderStroke(1.dp, if (active) p.primary else p.border),
        modifier = modifier.height(72.dp).clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = if (active) p.onPrimary else p.text, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = if (active) p.onPrimary else p.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = if (active) p.onPrimary.copy(alpha = 0.8f) else p.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ColorfulBentoTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    bgColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = bgColor,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 18.dp, y = 18.dp)
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(15.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(color = Color.White.copy(alpha = 0.14f), shape = CircleShape) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.padding(8.dp).size(18.dp))
                }
                Column {
                    Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
