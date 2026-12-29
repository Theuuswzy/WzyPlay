package com.wzyplay.store.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Lightweight entrance motion for meaningful screen sections and list rows.
 * Motion is disabled when the user enables Performance Mode.
 */
@Composable
fun WzyReveal(
    modifier: Modifier = Modifier,
    delayMillis: Int = 0,
    content: @Composable () -> Unit,
) {
    val reducedMotion = LocalWzyReducedMotion.current
    AnimatedVisibility(
        visible = true,
        modifier = modifier,
        enter = if (reducedMotion) {
            fadeIn(animationSpec = tween(1))
        } else {
            fadeIn(animationSpec = tween(260, delayMillis = delayMillis)) +
                slideInVertically(animationSpec = tween(320, delayMillis = delayMillis)) { it / 18 } +
                scaleIn(initialScale = 0.985f, animationSpec = tween(280, delayMillis = delayMillis))
        },
    ) {
        content()
    }
}

@Composable
fun WzySectionHeading(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = LocalWzyPalette.current.text, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = LocalWzyPalette.current.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun WzyInfoChip(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = LocalWzyPalette.current.primary,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun WzyEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalWzyPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(18.dp), color = palette.heroStart) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = palette.primary, modifier = Modifier.size(42.dp).padding(9.dp))
            }
            Text(title, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(message, color = palette.muted, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
        }
    }
}
