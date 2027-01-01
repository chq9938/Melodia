package com.lin0721.linmusic

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private fun ease(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t*t*(3f-2f*t)
}

// The launch overlay owns a short, bounded preparation window. No network request
// may keep the user behind the logo indefinitely.
@Stable
internal class CarStartupPreparation(initiallyActive: Boolean) {
    var active by mutableStateOf(initiallyActive)
    var homeReady by mutableStateOf(!initiallyActive)
    var panelReady by mutableStateOf(!initiallyActive)
    val ready: Boolean get() = carStartupReady(homeReady, panelReady)
}

internal val LocalCarStartupPreparation = compositionLocalOf<CarStartupPreparation?> { null }
internal val LocalCarPanelMotionActive = compositionLocalOf { false }
internal data class CarPanelWidthMotion(val progress: () -> Float, val reservedWidthDp: Float)
internal val LocalCarPanelWidthMotion = compositionLocalOf<CarPanelWidthMotion?> { null }

// Based on the short edge, independent of the user's interface scale.
@Composable
internal fun CarLaunch(contentReady: Boolean, warmReady: Boolean, onIntroComplete: () -> Unit, onFinished: () -> Unit) {
    var visible by remember { mutableStateOf(true) }
    if (!visible) return
    val clock = remember { Animatable(0f) }
    val latestReady by rememberUpdatedState(contentReady)
    val latestWarmReady by rememberUpdatedState(warmReady)
    val latestFinished by rememberUpdatedState(onFinished)
    var skipRequested by remember { mutableStateOf(false) }
    val latestIntroComplete by rememberUpdatedState(onIntroComplete)
    LaunchedEffect(Unit) {
        // The mark and word have finished moving at 580 ms. Construct the main
        // composition behind the stationary mark, instead of during the intro.
        clock.animateTo(580f, tween(580, easing = LinearEasing))
        latestIntroComplete()
        delay(380)
        snapshotFlow { latestReady }.first { it }
        withTimeoutOrNull(CAR_STARTUP_WARM_TIMEOUT_MS) {
            snapshotFlow { latestWarmReady || skipRequested }.first { it }
        }
        clock.snapTo(960f)
        clock.animateTo(1200f, tween(240, easing = LinearEasing))
        visible = false
        latestFinished()
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().zIndex(20f)
            .graphicsLayer { alpha = 1f - ease((clock.value - 960f) / 240f) }
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, null) {
                latestIntroComplete()
                skipRequested = true
            },
        contentAlignment = Alignment.Center
    ) {
        val edge = minOf(maxWidth, maxHeight)
        val ink = Color(0xffff1738)
        val bars = remember { floatArrayOf(18f,32f,10f) }
        val glow = remember(ink) { Brush.radialGradient(listOf(ink.copy(alpha=.13f),Color.Transparent)) }
        Canvas(Modifier.size(edge * .42f).offset(y = edge * -.053125f)) {
            val t = clock.value
            val u = (1f - t/580f).coerceIn(0f,1f)
            val unit = size.width * (.2f/.42f) / 43f * (1f - .28f*u*u*u)
            drawCircle(glow,
                alpha = ease(t/300f))
            val stroke = unit * 7f
            bars.forEachIndexed { index, height ->
                val x = center.x + (index-1)*18f*unit
                val h = height*unit*(.38f+.62f*ease((t-index*40f)/360f))
                val start = Offset(x,center.y-h/2f)
                val end = Offset(x,center.y+h/2f)
                drawLine(ink, start, end, stroke, StrokeCap.Round, alpha=ease(t/190f))
            }
        }
        Image(painterResource(R.drawable.car_launch_word), "Melodia",
            Modifier.width(edge*.325f).aspectRatio(82f/20f)
                .graphicsLayer {
                    alpha = ease((clock.value-160f)/400f)
                    translationY = edge.toPx()*(.126f+.0125f*(1f-alpha))
                })
    }
}
