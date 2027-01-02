package com.lin0721.linmusic

import kotlin.math.roundToInt

internal const val CAR_STARTUP_WARM_TIMEOUT_MS = 2400L
internal const val CAR_HOME_WARM_TIMEOUT_MS = 1800L
internal const val CAR_ARTWORK_IDLE_MS = 350L

internal fun carStartupReady(homeReady: Boolean, panelReady: Boolean): Boolean =
    homeReady && panelReady

internal fun carPanelGapPixels(targetPixels: Float, progress: Float): Int =
    (targetPixels.coerceAtLeast(0f) * progress.coerceIn(0f, 1f)).roundToInt()

internal fun carArtworkCanStart(preparing: Boolean, panelMoving: Boolean, scrolling: Boolean, feedReady: Boolean): Boolean =
    !preparing && !panelMoving && !scrolling && feedReady

// Shimmer never competes with launch, a gesture, or the docking animation.
// Network fades need only an alpha layer and can still finish while scrolling.
internal fun carCoverSweepAllowed(preparing: Boolean, panelMoving: Boolean, scrolling: Boolean, motion: Boolean): Boolean =
    motion && !preparing && !panelMoving && !scrolling

internal fun carCoverFadeAllowed(preparing: Boolean, panelMoving: Boolean, motion: Boolean): Boolean =
    motion && !preparing && !panelMoving

internal fun carAutoUpdatePromptReady(pending: Boolean, enabled: Boolean, preparing: Boolean, homeAvailable: Boolean, interacting: Boolean): Boolean =
    pending && enabled && !preparing && homeAvailable && !interacting
