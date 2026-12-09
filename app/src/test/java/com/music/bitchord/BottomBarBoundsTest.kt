package com.music.bitchord

import androidx.compose.ui.unit.IntRect
import com.music.bitchord.ui.components.floatingtabbar.bottomBarBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomBarBoundsTest {
    @Test
    fun threePillsNeverIntersectOnTheWayBetweenLayouts() {
        for (width in listOf(240, 360, 480, 720, 1080)) {
            for (step in 0..1000) {
                val frame = bounds(step / 1000f, width)
                assertSeparated(frame.tabs, frame.player)
                assertSeparated(frame.tabs, frame.search)
                assertSeparated(frame.player, frame.search)
                for (pill in listOf(frame.tabs, frame.player, frame.search)) {
                    assertTrue(pill.left >= 0 && pill.right <= width)
                    assertTrue(pill.top >= 0 && pill.bottom <= frame.height)
                }
            }
        }
    }

    @Test
    fun compactPillsLineUpAndPlayerIsAboveTabsWhenExpanded() {
        val compact = bounds(0f)
        assertEquals(14, compact.player.left - compact.tabs.right)
        assertEquals(14, compact.search.left - compact.player.right)
        assertEquals(compact.tabs.top, compact.player.top)
        assertEquals(compact.tabs.top, compact.search.top)
        assertEquals(compact.tabs.height, compact.player.height)
        val expanded = bounds(1f)
        assertEquals(8, expanded.tabs.top - expanded.player.bottom)
        assertEquals(360, expanded.player.width)
        assertEquals(360, expanded.tabs.width)
        assertEquals(0, expanded.search.width)
    }

    @Test
    fun playerEdgesMoveInOneDirectionAndSettleWithoutOvershoot() {
        var previous = bounds(0f).player
        for (step in 1..1000) {
            val player = bounds(step / 1000f).player
            assertTrue(player.left <= previous.left)
            assertTrue(player.right >= previous.right)
            previous = player
        }
        assertEquals(bounds(0f), bounds(-0.25f))
        assertEquals(bounds(1f), bounds(1.25f))
        assertEquals(IntRect.Zero, bounds(0.6f, hasPlayer = false).player)
    }

    private fun bounds(progress: Float, width: Int = 360, hasPlayer: Boolean = true) =
        bottomBarBounds(width, progress, 48, 62, 10, 14, 7, 8, hasPlayer)

    private fun assertSeparated(first: IntRect, second: IntRect) {
        assertTrue(
            first.width == 0 || second.width == 0 ||
                first.right <= second.left || second.right <= first.left ||
                first.bottom <= second.top || second.bottom <= first.top,
        )
    }
}
