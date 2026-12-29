package com.lin0721.linmusic.core.ui.components

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Shared only by the home feed and its edge renderer; changes are read in draw, not app composition.
internal val LocalCarHomeScroll = staticCompositionLocalOf<MutableState<Boolean>?> { null }

/**
 * Gradually crossfade page content into a frosted bottom edge. Place this on the content layer,
 * not the floating navigation or the player's container, so controls and touch targets stay sharp.
 * Only the narrow strip is rasterized for blur; Android < 31 uses the same gradient scrim.
 */
@Composable
internal fun Modifier.navigationEdgeFrost(
    height: Dp,
    tint: Color,
    allowBlur: Boolean = true,
    maxTintAlpha: Float? = null,
    scrolling: State<Boolean>? = null
): Modifier {
    val source = rememberGraphicsLayer()
    val blur = rememberGraphicsLayer()
    val mask = rememberGraphicsLayer()
    return drawWithContent {
        val w = size.width.roundToInt()
        val h = size.height.roundToInt()
        val fadeHeight = height.roundToPx().coerceAtMost(h)
        if (w <= 0 || h <= 0 || fadeHeight <= 0) {
            drawContent()
            return@drawWithContent
        }
        val fadeTop = h - fadeHeight
        val supportsBlur = allowBlur && Build.VERSION.SDK_INT >= 31 && drawContext.canvas.nativeCanvas.isHardwareAccelerated
        // Avoid recording the entire moving page into three graphics layers while dragging/flinging.
        val canBlur = supportsBlur && scrolling?.value != true
        if (canBlur) {
            // Keep a little extra source above the visible strip to avoid blurring a clipped edge.
            val radius = 16.dp.toPx().coerceAtLeast(1f)
            val captureTop = (fadeTop - (radius * 2).roundToInt()).coerceAtLeast(0)
            val stripSize = IntSize(w, h - captureTop)
            source.record { this@drawWithContent.drawContent() }
            drawLayer(source)
            blur.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            blur.record(size = stripSize) {
                translate(top = -captureTop.toFloat()) { drawLayer(source) }
            }
            mask.compositingStrategy = CompositingStrategy.Offscreen
            mask.record(size = stripSize) {
                drawLayer(blur)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.38f to Color.Black.copy(alpha = 0.45f),
                        0.75f to Color.Black.copy(alpha = 0.93f),
                        1f to Color.Black,
                        startY = (fadeTop - captureTop).toFloat(),
                        endY = stripSize.height.toFloat()
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
            translate(top = captureTop.toFloat()) { drawLayer(mask) }
        } else {
            drawContent()
        }
        // Keep underlying media colors visible, but hide busy text beneath vehicle system controls.
        val bottomAlpha = maxTintAlpha ?: if (supportsBlur) 0.72f else 0.96f
        drawRect(
            brush = Brush.verticalGradient(
                0f to tint.copy(alpha = 0f),
                0.45f to tint.copy(alpha = bottomAlpha * 0.22f),
                0.78f to tint.copy(alpha = bottomAlpha * 0.72f),
                1f to tint.copy(alpha = bottomAlpha),
                startY = fadeTop.toFloat(),
                endY = h.toFloat()
            ),
            topLeft = Offset(0f, fadeTop.toFloat()),
            size = Size(size.width, fadeHeight.toFloat())
        )
    }
}
