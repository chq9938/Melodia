package com.lin0721.linmusic.core.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarManualNextTest {
    private fun queue(vararg ids: Long, index: Int = 0) = PlaybackQueue().apply {
        if (ids.isNotEmpty()) replaceAll(ids.map {
            QueueItem(songId = it, title = "Track $it", artist = "Artist", coverUrl = "")
        }, index)
    }

    @Test fun emptyAndSingleTrackHaveNoManualNext() {
        assertNull(queue().manualNextIndex())
        val single = queue(1)
        for (mode in PlayMode.entries) {
            single.setPlayMode(mode)
            assertNull(single.manualNextIndex())
            assertEquals(0, single.nextIndex()) // automatic loop remains intact
            assertEquals(0, single.currentIndex.value)
        }
    }

    @Test fun multipleTracksAdvanceAndWrapEvenInSingleLoopMode() {
        val first = queue(1, 2, 3)
        first.setPlayMode(PlayMode.SINGLE_LOOP)
        assertEquals(1, first.manualNextIndex())
        assertEquals(0, queue(1, 2, 3, index = 2).manualNextIndex())
    }
}
