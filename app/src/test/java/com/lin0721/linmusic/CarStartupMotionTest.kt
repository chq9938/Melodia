package com.lin0721.linmusic

import org.junit.Assert.*
import org.junit.Test

class CarStartupMotionTest {
    @Test fun startupNeedsBothReadySignals() {
        assertFalse(carStartupReady(false, false))
        assertFalse(carStartupReady(true, false))
        assertFalse(carStartupReady(false, true))
        assertTrue(carStartupReady(true, true))
        assertTrue(CAR_HOME_WARM_TIMEOUT_MS < CAR_STARTUP_WARM_TIMEOUT_MS)
        assertTrue(CAR_STARTUP_WARM_TIMEOUT_MS <= 3000L)
    }

    @Test fun dockGapSharesTheSameClampedAnimationProgress() {
        assertEquals(0, carPanelGapPixels(360f, -1f))
        assertEquals(0, carPanelGapPixels(360f, 0f))
        assertEquals(90, carPanelGapPixels(360f, 0.25f))
        assertEquals(180, carPanelGapPixels(360f, 0.5f))
        assertEquals(360, carPanelGapPixels(360f, 1f))
        assertEquals(360, carPanelGapPixels(360f, 2f))
        assertEquals(0, carPanelGapPixels(-1f, 1f))
    }

    @Test fun autoUpdateWaitsForHomeButRespectsExplicitDisableAndInteraction() {
        assertFalse(carAutoUpdatePromptReady(false, true, false, true, false))
        assertFalse(carAutoUpdatePromptReady(true, false, false, true, false))
        assertFalse(carAutoUpdatePromptReady(true, true, true, true, false))
        assertFalse(carAutoUpdatePromptReady(true, true, false, false, false))
        assertFalse(carAutoUpdatePromptReady(true, true, false, true, true))
        assertTrue(carAutoUpdatePromptReady(true, true, false, true, false))
    }

    @Test fun localSkeletonSweepAndCoverFadeRespectStartupAndGestures() {
        assertFalse(carCoverSweepAllowed(true, false, false, true))
        assertFalse(carCoverSweepAllowed(false, true, false, true))
        assertFalse(carCoverSweepAllowed(false, false, true, true))
        assertFalse(carCoverSweepAllowed(false, false, false, false))
        assertTrue(carCoverSweepAllowed(false, false, false, true))
        assertFalse(carCoverFadeAllowed(true, false, true))
        assertFalse(carCoverFadeAllowed(false, true, true))
        assertFalse(carCoverFadeAllowed(false, false, false))
        assertTrue(carCoverFadeAllowed(false, false, true))
    }

    @Test fun dockRevealAndMiniHandoffShareOneProgress() {
        assertEquals(520f, carDockRevealTop(600f, 80f, 0f), 0.001f)
        assertEquals(260f, carDockRevealTop(600f, 80f, .5f), 0.001f)
        assertEquals(0f, carDockRevealTop(600f, 80f, 1f), 0.001f)
        assertEquals(420f, carDockRevealTop(600f, 80f, 0f, 100f), 0.001f)
        assertEquals(500f, carDockRevealBottom(600f, 100f, 0f), 0.001f)
        assertEquals(550f, carDockRevealBottom(600f, 100f, .5f), 0.001f)
        assertEquals(600f, carDockRevealBottom(600f, 100f, 1f), 0.001f)
        assertEquals(0f, carDockRevealTop(20f, 80f, 0f), 0.001f)
        assertEquals(1f, carDockMiniAlpha(0f), 0.001f)
        assertEquals(0f, carDockMiniAlpha(1f), 0.001f)
        assertEquals(1f, carDockMiniAlpha(.2f) + carDockPanelAlpha(.2f), 0.001f)
        for (i in 0..100) {
            val progress = i / 100f
            assertTrue(carDockRevealBottom(600f, 100f, progress) >= carDockRevealTop(600f, 80f, progress, 100f))
            if (i > 0) assertTrue(carDockPanelAlpha(progress) >= carDockPanelAlpha((i-1)/100f))
        }
    }

    @Test fun artworkMaskIsSmoothAndHomeWidthSettlesExactly() {
        assertEquals(1f, carArtworkSharpAlpha(.40f), .001f)
        assertEquals(.5f, carArtworkSharpAlpha(.69f), .001f)
        assertEquals(0f, carArtworkSharpAlpha(.98f), .001f)
        for (i in 1..100) assertTrue(carArtworkSharpAlpha(i/100f) <= carArtworkSharpAlpha((i-1)/100f))
        assertEquals(126f, carHomeCardWidthDp(125.4f, true), .001f)
        assertEquals(125.4f, carHomeCardWidthDp(125.4f, false), .001f)
    }

    @Test fun immersiveDockEliminatesOuterGutter() {
        assertEquals(0f, carDockOuterGap(true, 8f), 0.001f)
        assertEquals(8f, carDockOuterGap(false, 8f), 0.001f)
        assertEquals(0f, carDockOuterGap(false, -8f), 0.001f)
        val reserved = 360f + 8f + 2f * carDockOuterGap(true, 8f)
        assertEquals(368, carPanelGapPixels(reserved, 1f))
    }

    @Test fun artworkTopExtensionFollowsMeasuredHeaderAndInset() {
        assertEquals(250, carArtworkTopExtensionPixels(96, 130, 112, 24))
        assertEquals(232, carArtworkTopExtensionPixels(96, 0, 112, 24))
        assertEquals(232, carArtworkTopExtensionPixels(96, 100, 112, 24))
        assertEquals(154, carArtworkTopExtensionPixels(0, 130, 112, 24))
        assertEquals(0, carArtworkTopExtensionPixels(-1, -1, -1, -1))
    }

    @Test fun carSourceHeaderReservesEqualSpaceForOptionalRightActions() {
        assertEquals(48, carSourceHeaderSideWidthDp(false, false))
        assertEquals(84, carSourceHeaderSideWidthDp(true, false))
        assertEquals(84, carSourceHeaderSideWidthDp(false, true))
        assertEquals(120, carSourceHeaderSideWidthDp(true, true))
    }

    @Test fun normalImmersiveLayoutKeepsSystemBarsVisible() {
        assertFalse(carSystemBarsHidden(false, true, true))
        assertFalse(carSystemBarsHidden(false, false, false))
        assertTrue(carSystemBarsHidden(true, true, true))
        assertTrue(carSystemBarsHidden(true, false, false))
        assertFalse(carSystemBarsHidden(true, false, true))
    }

    @Test fun recentGridSwitchesOnlyWhenInvisible() {
        assertFalse(carRecentGridAtEnd(.49f))
        assertTrue(carRecentGridAtEnd(.5f))
        assertEquals(0f, carRecentGridAlpha(.5f), 0.001f)
        assertEquals(1f, carRecentGridAlpha(0f), 0.001f)
        assertEquals(1f, carRecentGridAlpha(1f), 0.001f)
    }

    @Test fun artworkNeverStartsDuringLaunchDockMotionOrGestures() {
        assertFalse(carArtworkCanStart(true, false, false, true))
        assertFalse(carArtworkCanStart(false, true, false, true))
        assertFalse(carArtworkCanStart(false, false, true, true))
        assertFalse(carArtworkCanStart(false, false, false, false))
        assertTrue(carArtworkCanStart(false, false, false, true))
    }
}
