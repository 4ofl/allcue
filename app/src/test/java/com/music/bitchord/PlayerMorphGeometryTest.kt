package com.music.bitchord

import com.music.bitchord.ui.player.morph.shouldOpenPlayerSheet
import com.music.bitchord.ui.player.morph.playerShellFrame
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMorphGeometryTest {
    @Test
    fun playerFrameMeetsTheMiniPillAndTheWindow() {
        val pill = Rect(32f, 710f, 360f, 760f)
        val window = Rect(0f, 0f, 400f, 800f)
        assertEquals(pill, playerShellFrame(pill, window, 0f))
        assertEquals(window, playerShellFrame(pill, window, 1f))
        val middle = playerShellFrame(pill, window, 0.5f)
        assertTrue(middle.top < pill.top && middle.bottom > pill.bottom)
    }

    @Test
    fun shortPullReturnsToMiniPlayer() {
        assertFalse(shouldOpenPlayerSheet(0.2f, velocity = 0f, heightPx = 800f))
        assertTrue(shouldOpenPlayerSheet(0.6f, velocity = 0f, heightPx = 800f))
    }

    @Test
    fun releaseSettlementRespondsToADirectionChange() {
        assertTrue(shouldOpenPlayerSheet(0.4f, velocity = -700f, heightPx = 800f))
        assertFalse(shouldOpenPlayerSheet(0.5f, velocity = 700f, heightPx = 800f))
    }
}
