package com.sajenko.glyphtoys.toys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NTypeTextScrollerTest {
    @Test
    fun `gridFromViewPortData makes every nonzero SDK pixel fully bright`() {
        val data = IntArray(169)
        data[0] = 2047
        data[14] = 1152 // x=1, y=1, mid-level anti-aliased edge
        data[168] = 288

        val grid = NTypeTextScroller.gridFromViewPortData(data)

        assertEquals(PixelGrid.MAX_BRIGHTNESS, grid.brightness(0, 0))
        assertEquals(PixelGrid.MAX_BRIGHTNESS, grid.brightness(1, 1))
        assertEquals(PixelGrid.MAX_BRIGHTNESS, grid.brightness(12, 12))
        assertFalse(grid.get(1, 0))
        assertEquals(3, (0 until 13).sumOf { y -> (0 until 13).count { x -> grid.get(x, y) } })
    }

    @Test
    fun `gridFromViewPortData keeps faint pixels lit`() {
        val grid = NTypeTextScroller.gridFromViewPortData(intArrayOf(0, 1))

        assertTrue(grid.get(1, 0))
        assertEquals(PixelGrid.MAX_BRIGHTNESS, grid.brightness(1, 0))
        assertFalse(grid.get(0, 0))
    }
}
