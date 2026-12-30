package com.lin0721.linmusic.feature.home.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lin0721.linmusic.core.ui.theme.*
import kotlinx.coroutines.delay

// Ignore short cache hits. Only a visible skeleton arms the one-shot reveal.
@Composable
internal fun rememberFeedReveal(loading: Boolean, ready: Boolean, list: LazyListState): Pair<Modifier, Modifier> {
    val progress = remember { Animatable(1f) }
    var active by remember { mutableStateOf(false) }
    val scrolling = list.isScrollInProgress
    LaunchedEffect(loading, ready, scrolling) {
        if (loading && !scrolling) {
            delay(100)
            progress.snapTo(0f)
            active = true
        } else {
            if (active && ready && !scrolling) progress.animateTo(1f, tween(250))
            active = false
            progress.snapTo(1f)
        }
    }
    if (!active || !ready || scrolling) return Modifier to Modifier
    // Only the short recent row gets a blur. Do not rasterize the whole feed.
    val quick = Modifier.graphicsLayer {
        val fraction = progress.value
        alpha = .35f + .65f * fraction
        if (Build.VERSION.SDK_INT >= 31) {
            val radius = (1f - fraction) * 5.dp.toPx()
            renderEffect = if (radius >= 1f) BlurEffect(radius, radius, TileMode.Clamp) else null
        }
    }
    val cards = Modifier.graphicsLayer {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = .35f + .65f * progress.value
    }
    return quick to cards
}

@Composable
internal fun CarHomeSkeleton(list: LazyListState, quick: Boolean, highlights: Boolean) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(100)
        visible = true
    }
    if (!visible) return
    val phase = remember { Animatable(0f) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, list.isScrollInProgress) {
        if (list.isScrollInProgress) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                phase.snapTo(0f)
                phase.animateTo(1f, tween(1600, easing = LinearEasing))
                // Yield even if system animation scale is zero.
                delay(100)
            }
        }
    }
    val expanded = LocalMelodiaWindowSizeClass.current == MelodiaWindowSizeClass.Expanded
    val landscape = LocalMelodiaOrientationClass.current == MelodiaOrientationClass.Landscape
    val compact = LocalMelodiaWindowSizeClass.current == MelodiaWindowSizeClass.Compact
    val cols = if (!expanded) 2 else if (landscape) 4 else 3
    val rows = if (!quick) 0 else 6 - cols
    val h = if (compact) 48.dp else 56.dp
    val gap = if (compact) 8.dp else 9.dp
    val top = if (quick) MelodiaSpacing.sm else 0.dp
    val grid = top + h * rows + gap * (rows - 1).coerceAtLeast(0)
    val ink = MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = HomeEdgePadding)) {
        val card = if (highlights) ((maxWidth - HomeCardGap * 4) / 5).coerceAtLeast(76.dp)
            else rememberHomeCardWidth(maxWidth + HomeEdgePadding * 2)
        val titleY = grid + HomeSectionSpacing
        val cardsY = titleY + 38.dp
        Canvas(Modifier.fillMaxWidth().height(cardsY + card)) {
            val w = size.width
            if (w <= 0f) return@Canvas
            val x = (phase.value * 1.7f - .35f) * w
            val base = ink.copy(alpha = .105f)
            val brush = Brush.linearGradient(
                listOf(base, ink.copy(alpha = .22f), base),
                Offset(x - w * .2f, 0f), Offset(x + w * .2f, size.height * .12f)
            )
            fun block(left: Float, y: Float, width: Float, height: Float) {
                if (width > 0f) drawRoundRect(brush, Offset(left, y), Size(width, height), CornerRadius(6.dp.toPx()))
            }
            val cell = (w - gap.toPx() * (cols - 1)) / cols
            val side = h.toPx()
            repeat(rows * cols) { i ->
                val left = (i % cols) * (cell + gap.toPx())
                val y = top.toPx() + (i / cols) * (side + gap.toPx())
                block(left, y, side, side)
                block(left + side + 8.dp.toPx(), y + side * .4f, (cell - side) * .72f, side * .2f)
            }
            block(0f, titleY.toPx(), 92.dp.toPx(), 18.dp.toPx())
            val step = card.toPx() + HomeCardGap.toPx()
            repeat((w / step).toInt() + 1) { i ->
                block(i * step, cardsY.toPx(), minOf(card.toPx(), w - i * step), card.toPx())
            }
        }
    }
}
