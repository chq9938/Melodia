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

// Dock content is measured once at its final size and slides within the safe viewport.
internal fun carDockTravelPixels(height: Float, miniHeight: Float, progress: Float, miniBottomInset: Float = 0f): Float =
    (height - miniHeight - miniBottomInset.coerceAtLeast(0f)).coerceAtLeast(0f) * (1f - progress.coerceIn(0f, 1f))

internal fun carDockPanelAlpha(progress: Float): Float =
    (progress.coerceIn(0f, 1f) / .42f).coerceAtMost(1f)

internal fun carDockMiniAlpha(progress: Float): Float = 1f - carDockPanelAlpha(progress)

// Switch to the other non-overlapping grid at the low point of a short fade.
internal fun carRecentGridAtEnd(progress: Float): Boolean = progress >= .5f
internal fun carRecentGridAlpha(progress: Float): Float =
    (kotlin.math.abs(progress.coerceIn(0f, 1f) - .5f) / .12f).coerceAtMost(1f)

// Immersive layout never hides the visible OEM bars. Full-screen lyrics remains independent.
internal fun carSystemBarsHidden(lyricsFullscreen: Boolean, dock: Boolean, lyricsControlsVisible: Boolean): Boolean =
    lyricsFullscreen && (dock || !lyricsControlsVisible)

// In immersive layout only the gap between cards remains; the outer edge is flush.
internal fun carDockOuterGap(immersive: Boolean, normalGap: Float): Float =
    if (immersive) 0f else normalGap.coerceAtLeast(0f)

// Use actual header height and individually rounded inset/spacer pixels, as laid out.
internal fun carArtworkTopExtensionPixels(statusInset: Int, headerHeight: Int, minimumHeaderHeight: Int, spacerHeight: Int): Int =
    statusInset.coerceAtLeast(0) + maxOf(headerHeight, minimumHeaderHeight, 0) + spacerHeight.coerceAtLeast(0)

// One 48dp dock action plus the existing 32dp actions and their 4dp gaps.
internal fun carSourceHeaderSideWidthDp(hasLyrics: Boolean, hasMore: Boolean): Int =
    48 + (if (hasLyrics) 36 else 0) + (if (hasMore) 36 else 0)
