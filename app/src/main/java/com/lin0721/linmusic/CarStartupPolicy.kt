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

// Bottom-anchored reveal, measured at the settled player size. The artwork itself
// never translates vertically or scales during an open/close transition.
internal fun carDockRevealBottom(height: Float, miniBottomInset: Float, progress: Float): Float =
    (height.coerceAtLeast(0f) - miniBottomInset.coerceIn(0f, height.coerceAtLeast(0f)) *
        (1f - progress.coerceIn(0f, 1f))).coerceAtLeast(0f)

internal fun carDockRevealTop(height: Float, miniHeight: Float, progress: Float, miniBottomInset: Float = 0f): Float =
    (height - miniHeight.coerceAtLeast(0f) - miniBottomInset.coerceAtLeast(0f))
        .coerceAtLeast(0f) * (1f - progress.coerceIn(0f, 1f))

internal fun carSmoothStep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun carDockPanelAlpha(progress: Float): Float =
    carSmoothStep((progress - .06f) / .52f)

// Start and finish a soft artwork blend with zero slope; no visible hard knee.
internal fun carArtworkSharpAlpha(fraction: Float): Float =
    1f - carSmoothStep((fraction - .40f) / .58f)

// A small layout bucket avoids re-measuring shelf text on sub-dp width changes.
internal fun carHomeCardWidthDp(width: Float, moving: Boolean): Float =
    if (moving) (width / 2f).roundToInt() * 2f else width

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
