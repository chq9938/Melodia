package com.lin0721.linmusic.feature.player.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.*
import com.lin0721.linmusic.core.ui.theme.LocalMelodiaPlayerPanelAtStart
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.lin0721.linmusic.core.preferences.*
import com.lin0721.linmusic.core.ui.theme.LocalUiMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import kotlin.math.roundToInt

// Visual reference: CurrentMusicX PlayerBackdrop, 23fd0929. Work on a small opaque
// copy so resizing the player never invalidates the filter or mutates Coil's bitmap.
private fun filterArt(source: Bitmap, percent: Int): ImageBitmap {
    val scale = minOf(1f, 192f / maxOf(source.width, source.height))
    val w = (source.width * scale).roundToInt().coerceAtLeast(1)
    val h = (source.height * scale).roundToInt().coerceAtLeast(1)
    val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    Canvas(output).apply {
        drawColor(0xff42403f.toInt())
        drawBitmap(source, null, android.graphics.Rect(0,0,w,h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    }
    val radius = (percent.coerceIn(0,100) * .24f).roundToInt()
    if (radius == 0) return output.asImageBitmap()
    val a = IntArray(w*h)
    val b = IntArray(w*h)
    output.getPixels(a,0,w,0,0,w,h)
    // Transpose on write, so both sliding windows read contiguous pixels.
    fun pass(src: IntArray, dst: IntArray, width: Int, height: Int) {
        val count = 2*radius + 1
        for (row in 0 until height) {
            val base = row * width
            var red = 0
            var green = 0
            var blue = 0
            for (i in -radius until width + radius) {
                val pixel = src[base + i.coerceIn(0,width-1)]
                red += (pixel ushr 16) and 255
                green += (pixel ushr 8) and 255
                blue += pixel and 255
                if (i < radius) continue
                val x = i-radius
                dst[x*height + row] = -0x1000000 or ((red/count) shl 16) or
                    ((green/count) shl 8) or (blue/count)
                val old = src[base + (x-radius).coerceAtLeast(0)]
                red -= (old ushr 16) and 255
                green -= (old ushr 8) and 255
                blue -= old and 255
            }
        }
    }
    repeat(3) { pass(a,b,w,h); pass(b,a,h,w) }
    output.setPixels(a,0,w,0,0,w,h)
    return output.asImageBitmap()
}

@Composable
internal fun SavedFrostedCover(url: String, modifier: Modifier) {
    val preferences = koinInject<SettingsPreferences>()
    val options by preferences.carCoverOptions.collectAsState(CarCoverOptions())
    CarFrostedCover(url, options.blur, modifier)
}

@Composable
internal fun CarFrostedCover(url: String, percent: Int, modifier: Modifier, preview: Boolean = false) {
    val context = LocalContext.current
    val source by produceState<Bitmap?>(null, context, url) {
        value = if (url.isBlank()) null else withContext(Dispatchers.Default) {
            loadCoverBitmap(context, url.substringBefore("?param="), 192)
        }
    }
    val picture by produceState<ImageBitmap?>(null, source, percent) {
        val input = source
        value = if (input == null) null else withContext(Dispatchers.Default) { filterArt(input,percent) }
    }
    val shade = remember { Brush.verticalGradient(listOf(Color.Black.copy(alpha=.56f),
        Color.Black.copy(alpha=.62f), Color.Black.copy(alpha=.58f))) }
    Box(modifier.background(Color(0xff42403f))) {
        if (preview) {
            picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        } else {
            Crossfade(targetState = picture, modifier = Modifier.fillMaxSize(),
                animationSpec = LocalUiMotion.current.tween(600), label = "carFrost") { frame ->
                if (frame != null) WindowArtwork(frame, Modifier.fillMaxSize())
            }
        }
        Box(Modifier.matchParentSize().background(Color(0x14b5b1a8)).background(shade))
    }
}

internal class CoverWindow(val dock: Dp, val progress: () -> Float)
internal val LocalCoverWindow = compositionLocalOf<CoverWindow?> { null }

// Keep the crop centered in the revealed area without measuring the screen each frame.
@Composable
internal fun WindowArtwork(image: ImageBitmap, modifier: Modifier) {
    val window = LocalCoverWindow.current
    val atStart = LocalMelodiaPlayerPanelAtStart.current
    androidx.compose.foundation.Canvas(modifier) {
        val dock = window?.dock?.toPx()?.coerceIn(0f,size.width) ?: size.width
        val width = dock + (size.width-dock)*(window?.progress?.invoke()?.coerceIn(0f,1f) ?: 1f)
        val centerX = if (atStart == (layoutDirection == LayoutDirection.Ltr)) width/2 else size.width-width/2
        val scale = maxOf(width/image.width, size.height/image.height)
        val w = (image.width*scale).roundToInt().coerceAtLeast(1)
        val h = (image.height*scale).roundToInt().coerceAtLeast(1)
        drawImage(image, dstOffset=IntOffset((centerX-w/2f).roundToInt(),(size.height/2-h/2f).roundToInt()),
            dstSize=IntSize(w,h), filterQuality=FilterQuality.Low)
    }
}
