package com.lin0721.linmusic.feature.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.lin0721.linmusic.core.plugin.LayoutBackdrop
import com.lin0721.linmusic.core.plugin.PlayerLayoutSpec
import com.lin0721.linmusic.core.preferences.PlayerCoverBackground

// Keep the built-in and plugin backdrop rendering out of FullPlayerScreenContent:
// its generated Compose method is already close to the JVM method-size limit.
@Composable
internal fun BoxScope.FullPlayerBackgroundLayer(
    background: PlayerCoverBackground,
    coverUrl: String,
    pluginFullLayout: PlayerLayoutSpec?,
    isPlaying: Boolean,
    isLyricsFullScreen: Boolean,
    isPlayerVisible: Boolean,
    trackId: String,
    durationMs: Long,
    palette: List<Color>,
    base: Color,
    paletteBase: Color,
    positionProvider: () -> Long,
    translationYProvider: () -> Float,
    lightToDarkFractionProvider: (() -> Float)?,
    onCoverReadyChanged: (Boolean) -> Unit
) {
    if (background == PlayerCoverBackground.BLUR && coverUrl.isNotBlank()) {
        SavedFrostedCover(coverUrl, Modifier.matchParentSize())
        return
    }
    val fullCoverMode = background == PlayerCoverBackground.FULL_COVER && coverUrl.isNotBlank()
    val chosenBackdrop = remember(background, coverUrl.isNotBlank()) {
        if (coverUrl.isBlank()) null else when (background) {
            PlayerCoverBackground.DEFAULT -> null
            PlayerCoverBackground.FULL_COVER -> LayoutBackdrop(blur = 0f, scale = 1f, saturation = 1f,
                dimLight = 0.48f, dimDark = 0.22f, drift = false)
            PlayerCoverBackground.BLUR -> null
            PlayerCoverBackground.DYNAMIC_BLUR -> LayoutBackdrop(blur = 42f, scale = 1.35f, saturation = 1.2f,
                dimLight = 0.68f, dimDark = 0.48f, drift = true)
        }
    }

    val canvasScript = if (chosenBackdrop == null) pluginFullLayout?.canvasScript else null
    val coverBackdrop = if (chosenBackdrop == null) pluginFullLayout?.frame?.backdrop else null
    if (chosenBackdrop != null) {
        key(background) {
            CoverBlurBackdrop(
                coverUrl = coverUrl,
                style = chosenBackdrop,
                playing = isPlaying && !isLyricsFullScreen && isPlayerVisible,
                modifier = Modifier.matchParentSize(),
                decodeEdge = if (fullCoverMode) 1024 else 256,
                explicitDrift = background == PlayerCoverBackground.DYNAMIC_BLUR,
                onCoverReadyChanged = onCoverReadyChanged
            )
        }
        if (fullCoverMode) {
            val scrim = MaterialTheme.colorScheme.background
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to scrim.copy(alpha = 0.35f),
                0.35f to scrim.copy(alpha = 0.04f),
                0.62f to scrim.copy(alpha = 0.32f),
                1f to scrim.copy(alpha = 0.96f)
            )))
        }
    } else if (coverBackdrop != null) {
        CoverBlurBackdrop(
            coverUrl = coverUrl,
            style = coverBackdrop,
            playing = isPlaying && !isLyricsFullScreen,
            modifier = Modifier.matchParentSize()
        )
    }
    if (canvasScript != null && pluginFullLayout != null) {
        val canvasInfo = rememberPluginCanvasInfo(
            trackId = trackId,
            durationMs = durationMs,
            coverUrl = coverUrl,
            palette = palette,
            isPlaying = isPlaying,
            positionProvider = positionProvider
        )
        CompositionLocalProvider(LocalPluginCanvasInfo provides canvasInfo) {
            PluginCanvasBackdrop(
                script = canvasScript,
                base = if (pluginFullLayout.frame.canvasColors.isEmpty()) base else paletteBase,
                playing = isPlaying && !isLyricsFullScreen,
                modifier = Modifier.matchParentSize(),
                colors = pluginFullLayout.frame.canvasColors,
                extended = pluginFullLayout.extendedApi,
                wantsCover = pluginFullLayout.frame.canvasCover,
                transparent = coverBackdrop != null
            )
        }
    } else if (coverBackdrop == null && chosenBackdrop == null) PlayerBackdrop(
        base = base,
        mode = BackdropMode.Collapsed,
        translationYProvider = translationYProvider,
        lightToDarkFractionProvider = lightToDarkFractionProvider
    )


}
