package com.lin0721.linmusic.feature.player.ui

import com.lin0721.linmusic.core.preferences.PlayerPanelSizing
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerPanelSizingTest {
    @Test fun mainScaleDoesNotChangePhysicalWidth() {
        val widthAt100 = PlayerPanelSizing.widthInHostDp(440f, 1280f, 100, 50)
        val widthAt250 = PlayerPanelSizing.widthInHostDp(440f, 512f, 250, 50)
        assertEquals(220f, widthAt100, 0.01f)
        assertEquals(widthAt100, widthAt250 * 2.5f, 0.01f)
    }

    @Test fun widthSliderChangesPanelNotDensity() {
        assertEquals(440f, PlayerPanelSizing.widthInHostDp(440f, 1280f, 100, 100), 0.01f)
        assertEquals(660f, PlayerPanelSizing.widthInHostDp(440f, 1280f, 100, 150), 0.01f)
    }

    @Test fun smallViewportReservesMainContent() {
        assertEquals(360f, PlayerPanelSizing.widthInHostDp(440f, 600f, 100, 150), 0.01f)
        assertEquals(50, PlayerPanelSizing.normalizePercent(0))
        assertEquals(150, PlayerPanelSizing.normalizePercent(250))
    }
}
