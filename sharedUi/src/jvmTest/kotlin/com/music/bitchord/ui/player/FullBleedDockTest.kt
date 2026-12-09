package com.music.bitchord.ui.player

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FullBleedDockTest {
    private val mini = Rect(24f, 750f, 64f, 790f)

    @Test
    fun pictureKeepsItsAspectAtTheStartOfTheDrag() {
        val expanded = Rect(0f, 0f, 400f, 540f)
        val dragged = fullBleedDockRect(expanded, mini, 0.8f)
        assertEquals(expanded.width / expanded.height, dragged.width / dragged.height, 0.001f)
        assertTrue(dragged.width < expanded.width)
        assertTrue(dragged.center.y > expanded.center.y)
    }

    @Test
    fun bannerDocksToExactEndpointsWithAnIntermediateCrop() {
        for (expanded in listOf(Rect(0f, 0f, 400f, 540f), Rect(0f, 0f, 400f, 250f))) {
            assertEquals(expanded, fullBleedDockRect(expanded, mini, 1f))
            assertEquals(mini, fullBleedDockRect(expanded, mini, 0f))
            val halfway = fullBleedDockRect(expanded, mini, 0.3f)
            val originalAspect = expanded.width / expanded.height
            val halfwayAspect = halfway.width / halfway.height
            assertTrue(halfwayAspect in minOf(1f, originalAspect)..maxOf(1f, originalAspect))
            val nearlyDocked = fullBleedDockRect(expanded, mini, 0.001f)
            assertEquals(1f, nearlyDocked.width / nearlyDocked.height, 0.001f)
        }
    }
}
