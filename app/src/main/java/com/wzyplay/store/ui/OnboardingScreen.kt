package com.wzyplay.store.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wzyplay.store.data.ThemeMode
import com.wzyplay.store.platform.WzySounds
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    themeMode: ThemeMode,
    onChangeTheme: (ThemeMode) -> Unit,
    onFinish: () -> Unit,
) {
    val p = LocalWzyPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })
    var notifGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) }
    var installGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.packageManager.canRequestPackageInstalls() else true
        )
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> notifGranted = granted }

    Scaffold(
        containerColor = p.bg,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { idx ->
                        val active = pagerState.currentPage == idx
                        val w by animateDpAsState(
                            targetValue = if (active) 28.dp else 8.dp,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "onbDot",
                        )
                        val c by animateColorAsState(if (active) p.primary else p.border, label = "onbColor")
                        Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(c))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (pagerState.currentPage < 2) {
                        TextButton(
                            onClick = {
                                WzySounds.tap()
                                onFinish()
                            },
                            modifier = Modifier.weight(1f).height(52.dp),
                        ) {
                            Text("Pular", color = p.muted, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                WzySounds.tap()
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            },
                            modifier = Modifier.weight(1.6f).height(52.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text("Continuar", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = {
                                WzySounds.success()
                                onFinish()
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text("Começar a usar o WzyPlay", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        }
                    }
                }
            }
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) { page ->
            when (page) {
                0 -> Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(color = p.heroStart, shape = RoundedCornerShape(28.dp)) {
                        Icon(Icons.Filled.PlayArrow, null, tint = p.primary, modifier = Modifier.padding(24.dp).size(54.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                    Text("Bem-vindo ao WzyPlay", color = p.text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Sua loja Android independente com mais de 1.467 aplicativos verificados, SHA-256, WzyPlay IA e auto-atualização.",
                        color = p.muted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp,
                    )
                    Spacer(Modifier.height(28.dp))
                    Text("Escolha o seu tema inicial", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ThemeMode.DARK, ThemeMode.OLED, ThemeMode.TWILIGHT, ThemeMode.LIGHT).forEach { mode ->
                            val selected = themeMode == mode
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) p.primary else p.surface,
                                border = BorderStroke(1.dp, if (selected) p.primary else p.border),
                                modifier = Modifier.clickable {
                                    WzySounds.tap()
                                    onChangeTheme(mode)
                                },
                            ) {
                                Text(
                                    mode.label,
                                    color = if (selected) p.onPrimary else p.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }

                1 -> Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(color = p.heroStart, shape = RoundedCornerShape(28.dp)) {
                        Icon(Icons.Filled.VerifiedUser, null, tint = p.primary, modifier = Modifier.padding(24.dp).size(54.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                    Text("Permissões rápidas", color = p.text, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Ative para instalar aplicativos diretamente e receber avisos quando saírem novas versões.",
                        color = p.muted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, if (installGranted) p.primary else p.border),
                        modifier = Modifier.fillMaxWidth().clickable {
                            WzySounds.tap()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                                    )
                                }
                                installGranted = context.packageManager.canRequestPackageInstalls()
                            }
                        },
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.InstallMobile, null, tint = p.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Instalar aplicativos", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(if (installGranted) "Autorizado" else "Toque para permitir instalar APKs", color = p.muted, fontSize = 12.sp)
                            }
                            Icon(if (installGranted) Icons.Filled.CheckCircle else Icons.Filled.ChevronRight, null, tint = p.primary)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, if (notifGranted) p.primary else p.border),
                        modifier = Modifier.fillMaxWidth().clickable {
                            WzySounds.tap()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.NotificationsActive, null, tint = p.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Notificações de atualização", color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(if (notifGranted) "Ativadas" else "Avisa quando houver nova versão do WzyPlay", color = p.muted, fontSize = 12.sp)
                            }
                            Icon(if (notifGranted) Icons.Filled.CheckCircle else Icons.Filled.ChevronRight, null, tint = p.primary)
                        }
                    }
                }

                else -> Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Surface(color = p.heroStart, shape = RoundedCornerShape(28.dp)) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = p.primary, modifier = Modifier.padding(24.dp).size(54.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                    Text("Tudo pronto!", color = p.text, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "• Deslize um app para a direita para favoritar ou para a esquerda para baixar rápido.\n• Use a Estrela da IA para achar apps por descrição.\n• Personalize cores, 6 ícones e acompanhe sua retrospectiva no WzyPlay Wrapped.",
                        color = p.muted,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                    )
                }
            }
        }
    }
}
