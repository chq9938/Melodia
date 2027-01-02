package com.lin0721.linmusic.feature.home.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.decode.DataSource
import com.lin0721.linmusic.carCoverSweepAllowed
import com.lin0721.linmusic.carCoverFadeAllowed
import com.lin0721.linmusic.core.ui.theme.LocalUiMotion
import kotlinx.coroutines.delay

internal enum class HomeCoverStage { Loading, Cached, Fresh, Error }

internal fun homeCoverStage(source: DataSource): HomeCoverStage =
    if (source == DataSource.NETWORK) HomeCoverStage.Fresh else HomeCoverStage.Cached

// A single clock per car home feed. Loading covers register only while composed;
// loaded, missing and failed covers never keep the clock running.
@Stable
internal class HomeCoverSweepClock {
    val pending = mutableStateMapOf<Any, Unit>()
    val phase = Animatable(0f)
}

internal data class HomeCoverPresentation(
    val clock: HomeCoverSweepClock,
    val sweepEnabled: Boolean,
    val fadeEnabled: Boolean
)

internal val LocalHomeCoverPresentation = compositionLocalOf<HomeCoverPresentation?> { null }

@Composable
internal fun rememberHomeCoverPresentation(
    preparing: Boolean, panelMoving: Boolean, scrolling: Boolean
): HomeCoverPresentation {
    val clock = remember { HomeCoverSweepClock() }
    val owner = LocalLifecycleOwner.current
    val motion = LocalUiMotion.current.enabled
    val sweepEnabled = carCoverSweepAllowed(preparing, panelMoving, scrolling, motion)
    val fadeEnabled = carCoverFadeAllowed(preparing, panelMoving, motion)
    val hasPending by remember(clock) { derivedStateOf { clock.pending.isNotEmpty() } }
    LaunchedEffect(clock, owner, hasPending, sweepEnabled) {
        if (!sweepEnabled || !hasPending) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Fast memory hits do not start a scan; no artificial image delay.
            delay(120)
            while (true) {
                clock.phase.animateTo(1f, tween(1600, easing = LinearEasing))
                clock.phase.snapTo(0f)
                delay(100)
            }
        }
    }
    return remember(clock, sweepEnabled, fadeEnabled) {
        HomeCoverPresentation(clock, sweepEnabled, fadeEnabled)
    }
}

@Composable
internal fun RegisterHomeCoverLoading(waiting: Boolean) {
    val clock = LocalHomeCoverPresentation.current?.clock ?: return
    val key = remember(clock) { Any() }
    DisposableEffect(clock, key, waiting) {
        if (waiting) clock.pending[key] = Unit
        onDispose { clock.pending.remove(key) }
    }
}

@Composable
internal fun rememberHomeCoverReveal(stage: HomeCoverStage): State<Float> {
    val effects = LocalHomeCoverPresentation.current
    val ready = stage == HomeCoverStage.Cached || stage == HomeCoverStage.Fresh
    // Only new network results fade. Cache hits, startup and dock motion snap.
    return animateFloatAsState(
        targetValue = if (ready) 1f else 0f,
        animationSpec = if (stage == HomeCoverStage.Fresh && effects?.fadeEnabled == true)
            tween(150) else snap(),
        label = "car_home_cover_reveal"
    )
}

// Fixed-size lightweight placeholder. Cache the brush and only move its band in
// draw phase; no blur, scale, image loading, or per-card animation coroutine.
@Composable
internal fun HomeCoverSkeleton(modifier: Modifier, waiting: Boolean = true) {
    val effects = LocalHomeCoverPresentation.current
    RegisterHomeCoverLoading(waiting)
    val ink = MaterialTheme.colorScheme.onSurface
    Spacer(modifier.drawWithCache {
        val band = (size.width * .65f).coerceAtLeast(1f)
        val base = ink.copy(alpha = .12f)
        val brush = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, ink.copy(alpha = .22f), Color.Transparent),
            startX = 0f, endX = band
        )
        onDrawBehind {
            drawRect(base)
            if (waiting && effects?.sweepEnabled == true) {
                val x = (size.width + band) * effects.clock.phase.value - band
                clipRect {
                    translate(left = x) {
                        drawRect(brush, size = Size(band, size.height))
                    }
                }
            }
        }
    })
}
