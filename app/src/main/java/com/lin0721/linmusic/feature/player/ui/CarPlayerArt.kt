package com.lin0721.linmusic.feature.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lin0721.linmusic.core.preferences.*
import com.lin0721.linmusic.core.ui.components.CoverPreviewBounds
import com.lin0721.linmusic.core.ui.components.SwipeQueueTarget
import com.lin0721.linmusic.core.ui.components.SwipeToSkipCover
import com.lin0721.linmusic.core.ui.theme.carCenteredDialogModifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Composable
internal fun useImmersiveCarArt(enabled: Boolean): Boolean {
    if (!enabled) return false
    val preferences = koinInject<SettingsPreferences>()
    val options by preferences.carCoverOptions.collectAsState(CarCoverOptions())
    return options.artwork == CarArtwork.IMMERSIVE
}

// Feather the fitted image at its own edges, including portrait and panoramic art.
// The outer player viewport is not the same shape as the source image.
private fun Modifier.featherArtwork(wide: Boolean, backdrop: Boolean = false) =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val down = Brush.verticalGradient(
            0f to (if (backdrop) Color.Black else Color.Transparent),
            .08f to Color.Black, .80f to Color.Black, 1f to Color.Transparent)
        val side = Brush.horizontalGradient(
            0f to (if (backdrop) Color.Black else Color.Transparent),
            .07f to Color.Black, (if (wide) .85f else .93f) to Color.Black, 1f to Color.Transparent)
        onDrawWithContent {
            drawContent()
            drawRect(down, blendMode = BlendMode.DstIn)
            drawRect(side, blendMode = BlendMode.DstIn)
        }
    }

@Composable
private fun BoxScope.LayeredArt(
    url: String, ratio: Float, wide: Boolean, header: Dp,
    mode: PlayerCoverBackground, blur: Int, foreground: @Composable () -> Unit
) {
    // Static and moving blur already draw the same cover under the entire player.
    // Only the gradient theme needs its own soft fill behind the fitted original.
    if (mode == PlayerCoverBackground.DEFAULT && url.isNotBlank()) {
        CarFrostedCover(url, blur, Modifier.matchParentSize().featherArtwork(wide, backdrop = true), true)
    }
    Box(Modifier.fillMaxSize().padding(top = header), contentAlignment = Alignment.Center) {
        Box(Modifier.aspectRatio(ratio.takeIf { it.isFinite() && it > 0f } ?: 1f)
            .featherArtwork(wide)) {
            foreground()
        }
    }
    if (header > 0.dp) {
        val tint = remember { Brush.verticalGradient(0f to Color.Black.copy(alpha=.20f), .24f to Color.Transparent) }
        Box(Modifier.matchParentSize().background(tint))
    }
}

@Composable
internal fun StyledPlayerCover(
    wide: Boolean, topExtension: Dp = 0.dp, coverUrl: String, previousCoverUrl: String?, nextCoverUrl: String?,
    onConfirmPrevious: () -> Unit, onConfirmNext: () -> Unit, currentKey: Any,
    previousKey: Any?, nextKey: Any?, contentScale: ContentScale, shape: Shape, elevation: Dp,
    modifier: Modifier, onCancelPending: () -> Boolean, queueTarget: SwipeQueueTarget?,
    onLongClick: ((CoverPreviewBounds?) -> Unit)?, contentPadding: Dp = 0.dp,
    gesturesEnabled: Boolean = true, primaryOverlay: (@Composable () -> Unit)? = null
) {
    val preferences = koinInject<SettingsPreferences>()
    val options by preferences.carCoverOptions.collectAsState(CarCoverOptions())
    val kind = options.artwork
    val mode by preferences.playerCoverBackground.collectAsState(PlayerCoverBackground.DEFAULT)
    val mask = remember(kind,contentPadding,topExtension) {
        // Expand the bitmap's crop, not the gesture slot. Preserve its lower edge
        // and the measured height of every control below it.
        val expand = if (kind == CarArtwork.IMMERSIVE && topExtension > 0.dp) {
            Modifier.layout { measurable, constraints ->
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val side = contentPadding.roundToPx()
                val extra = topExtension.roundToPx() + 2
                val child = measurable.measure(Constraints.fixed(w + 2*side, h + extra))
                layout(w,h) { child.place(-side,-extra) }
            }
        } else Modifier
        if (kind == CarArtwork.CIRCLE) Modifier.clip(CircleShape) else expand
    }
    SwipeToSkipCover(coverUrl,previousCoverUrl,nextCoverUrl,onConfirmPrevious,onConfirmNext,currentKey,
        modifier = modifier, previousKey = previousKey, nextKey = nextKey, contentScale = contentScale,
        contentPadding = contentPadding, shape = when(kind) {
            CarArtwork.CIRCLE -> CircleShape
            CarArtwork.IMMERSIVE -> RectangleShape
            CarArtwork.SQUARE -> shape
        },
        elevation = if (kind == CarArtwork.IMMERSIVE) 0.dp else elevation,
        onCancelPending = onCancelPending, queueTarget = queueTarget, onLongClick = onLongClick,
        gesturesEnabled = gesturesEnabled, artworkModifier = mask,
        artworkFrame = if (kind == CarArtwork.IMMERSIVE && mode != PlayerCoverBackground.FULL_COVER) {
            { url, ratio, foreground ->
                Box(Modifier.fillMaxSize()) {
                    LayeredArt(url, ratio, wide, topExtension, mode, options.blur, foreground)
                }
            }
        } else null,
        primaryOverlay = primaryOverlay)
}

@Composable
private fun RowScope.ArtChoice(label: String, active: Boolean, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    TextButton(onClick = select, modifier = Modifier.weight(1f),
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (active) colors.primary else colors.onSurface.copy(alpha=.08f),
            contentColor = if (active) colors.onPrimary else colors.onSurface),
        contentPadding = PaddingValues(horizontal=2.dp,vertical=6.dp)) { Text(label) }
}

@Composable
internal fun CarCoverDialog(url: String, initial: PlayerCoverBackground, dismiss: () -> Unit,
    onSaved: () -> Unit) {
    val preferences = koinInject<SettingsPreferences>()
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(initial) }
    var options by remember { mutableStateOf<CarCoverOptions?>(null) }
    LaunchedEffect(preferences) { options = preferences.carCoverOptions.first() }
    val value = options ?: return
    val full = mode == PlayerCoverBackground.FULL_COVER
    AlertDialog(modifier = carCenteredDialogModifier(), onDismissRequest = dismiss,
        title = { Text("播放器背景") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    when (mode) {
                        PlayerCoverBackground.BLUR -> CarFrostedCover(url,value.blur,Modifier.matchParentSize(),true)
                        PlayerCoverBackground.FULL_COVER -> AsyncImage(url,null,Modifier.matchParentSize(),contentScale = ContentScale.Crop)
                        PlayerCoverBackground.DEFAULT -> Box(Modifier.matchParentSize().background(
                            Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha=.28f), Color.Black))))
                        PlayerCoverBackground.DYNAMIC_BLUR -> CarFrostedCover(url,45,Modifier.matchParentSize(),true)
                    }
                    if (!full && value.artwork == CarArtwork.IMMERSIVE) {
                        var ratio by remember(url) { mutableFloatStateOf(1f) }
                        LayeredArt(url,ratio,false,8.dp,mode,value.blur) {
                            AsyncImage(model=url,contentDescription=null,modifier=Modifier.fillMaxSize(),
                                contentScale=ContentScale.Fit, onSuccess={ state ->
                                    val image = state.result.image
                                    if (image.height > 0) ratio = image.width.toFloat() / image.height
                                })
                        }
                    } else if (!full) {
                        val outline = if (value.artwork == CarArtwork.CIRCLE) CircleShape else RoundedCornerShape(7.dp)
                        AsyncImage(url,null,Modifier.size(86.dp).clip(outline),contentScale = ContentScale.Crop)
                    }
                }
                PlayerCoverBackground.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { item -> ArtChoice(item.displayName(),mode == item) { mode = item } }
                    }
                }
                if (mode == PlayerCoverBackground.BLUR) {
                    Text("模糊度  ${value.blur}%")
                    Slider(value=value.blur.toFloat(), onValueChange={ options=value.copy(blur=it.roundToInt()) },
                        valueRange=0f..100f)
                }
                if (!full) {
                    Text("播放封面")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(CarArtwork.CIRCLE to "圆形", CarArtwork.IMMERSIVE to "沉浸式",
                            CarArtwork.SQUARE to "正方形").forEach { (kind,name) ->
                            ArtChoice(name,value.artwork == kind) { options=value.copy(artwork=kind) }
                        }
                    }
                } else Text("全屏封面不显示独立封面")
            }
        },
        dismissButton = { TextButton(onClick=dismiss) { Text("取消") } },
        confirmButton = { TextButton(onClick={
            scope.launch {
                preferences.saveCarCoverOptions(value, mode)
                onSaved()
            }
        }) { Text("完成") } })
}
