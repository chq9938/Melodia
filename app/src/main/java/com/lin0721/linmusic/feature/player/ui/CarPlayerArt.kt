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

private fun artMask(kind: CarArtwork, wide: Boolean): Modifier = when (kind) {
    CarArtwork.SQUARE -> Modifier
    CarArtwork.CIRCLE -> Modifier.clip(CircleShape)
    CarArtwork.IMMERSIVE -> Modifier.graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithCache {
        val down = Brush.verticalGradient(0f to Color.Black, .54f to Color.Black,
            .82f to Color.Black.copy(alpha=.5f), 1f to Color.Transparent)
        val side = Brush.horizontalGradient(.55f to Color.Black, 1f to Color.Transparent)
        onDrawWithContent {
            drawContent()
            drawRect(down, blendMode = BlendMode.DstIn)
            if (wide) drawRect(side, blendMode = BlendMode.DstIn)
        }
    }
}

@Composable
internal fun StyledPlayerCover(
    wide: Boolean, coverUrl: String, previousCoverUrl: String?, nextCoverUrl: String?,
    onConfirmPrevious: () -> Unit, onConfirmNext: () -> Unit, currentKey: Any,
    previousKey: Any?, nextKey: Any?, contentScale: ContentScale, shape: Shape, elevation: Dp,
    modifier: Modifier, onCancelPending: () -> Boolean, queueTarget: SwipeQueueTarget?,
    onLongClick: ((CoverPreviewBounds?) -> Unit)?, contentPadding: Dp = 0.dp,
    gesturesEnabled: Boolean = true, primaryOverlay: (@Composable () -> Unit)? = null
) {
    val preferences = koinInject<SettingsPreferences>()
    val options by preferences.carCoverOptions.collectAsState(CarCoverOptions())
    val kind = options.artwork
    val mask = remember(kind,wide,contentPadding) {
        val expand = if (kind == CarArtwork.IMMERSIVE && contentPadding > 0.dp) Modifier.graphicsLayer {
            if (size.width > 0f) {
                val zoom = 1f + 2f * contentPadding.toPx()/size.width
                scaleX = zoom
                scaleY = zoom.coerceAtMost(1.45f)
                transformOrigin = TransformOrigin(.5f,1f)
            }
        } else Modifier
        expand.then(artMask(kind,wide))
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
        gesturesEnabled = gesturesEnabled, artworkModifier = mask, primaryOverlay = primaryOverlay)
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
                    if (!full) AsyncImage(url,null,Modifier.size(86.dp).clip(RoundedCornerShape(7.dp))
                        .then(artMask(value.artwork,false)),contentScale = ContentScale.Crop)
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
