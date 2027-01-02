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

    @Test fun artworkNeverStartsDuringLaunchDockMotionOrGestures() {
        assertFalse(carArtworkCanStart(true, false, false, true))
        assertFalse(carArtworkCanStart(false, true, false, true))
        assertFalse(carArtworkCanStart(false, false, true, true))
        assertFalse(carArtworkCanStart(false, false, false, false))
        assertTrue(carArtworkCanStart(false, false, false, true))
    }
}
