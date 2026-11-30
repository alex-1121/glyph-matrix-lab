package com.sajenko.glyphtoys.toys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextScrollerTest {
    private val text = "HI"
    private val bitmap = GlyphFont.buildTextBitmap(text)
    private val width = bitmap[0].size
    private val rowOffset = TextScroller.BASELINE_ROW - GlyphFont.BASELINE_ROW + 1

    @Test
    fun `first frame is blank`() {
        assertTrue(TextScroller(text).nextFrame().isBlank())
    }

    @Test
    fun `text enters from the right edge`() {
        val scroller = TextScroller(text)
        scroller.nextFrame()
        val second = scroller.nextFrame()

        for (row in 0 until GlyphFont.CHAR_HEIGHT) {
            assertEquals("row $row", bitmap[row][0], second.get(12, row + rowOffset - 1))
        }
        for (col in 0 until 12) {
            for (row in 0 until 13) assertFalse("col $col row $row", second.get(col, row))
        }
    }

    @Test
    fun `one cycle is display width plus text width plus one blank frame`() {
        val scroller = TextScroller(text)
        var frames = 0
        var last = PixelGrid()
        while (!scroller.hasFinishedCycle) {
            last = scroller.nextFrame()
            frames++
            check(frames < 1000)
        }

        assertEquals(13 + width + 1, frames)
        assertTrue("last frame of the cycle is fully exited", last.isBlank())
    }

    @Test
    fun `reset clears finished flag and restarts blank`() {
        val scroller = TextScroller(text)
        repeat(13 + width + 1) { scroller.nextFrame() }
        assertTrue(scroller.hasFinishedCycle)

        scroller.reset()

        assertFalse(scroller.hasFinishedCycle)
        assertTrue(scroller.currentFrame().isBlank())
    }

    @Test
    fun `centered frame holds short text in the middle`() {
        val centered = TextScroller("I").centeredFrame()!!

        assertTrue(centered.get(6, rowOffset))
        assertTrue((0 until 13).filter { it != 6 }.none { centered.get(it, rowOffset) })
    }

    @Test
    fun `centered frame is unavailable when text is wider than the matrix`() {
        assertEquals(null, TextScroller("TOO LONG").centeredFrame())
    }

    @Test
    fun `lowercase descenders and punctuation share a baseline without clipping`() {
        listOf("y", "g", "j").forEach { value ->
            val frame = TextScroller(value).centeredFrame()!!
            val litRows = (0 until frame.size).filter { row ->
                (0 until frame.size).any { col -> frame.get(col, row) }
            }

            assertTrue("$value should have visible pixels", litRows.isNotEmpty())
            assertEquals("$value should share the lowercase baseline", TextScroller.BASELINE_ROW, litRows.last() - 1)
            assertTrue("$value descender should remain below the baseline", litRows.last() > TextScroller.BASELINE_ROW)
            assertTrue("$value should remain within the display", litRows.last() < frame.size)
        }

        val commaFrame = TextScroller("y,g").centeredFrame()!!
        assertTrue("comma descender should be visible", (TextScroller.BASELINE_ROW + 1 until commaFrame.size).any { row ->
            (0 until commaFrame.size).any { col -> commaFrame.get(col, row) }
        })
    }

    @Test
    fun `uppercase and lowercase non-descenders share the same baseline`() {
        fun lastLitRow(text: String): Int {
            val frame = TextScroller(text).centeredFrame()!!
            return (0 until frame.size).last { row ->
                (0 until frame.size).any { col -> frame.get(col, row) }
            }
        }

        assertEquals(TextScroller.BASELINE_ROW, lastLitRow("A"))
        assertEquals(TextScroller.BASELINE_ROW, lastLitRow("a"))
        assertEquals(TextScroller.BASELINE_ROW + 1, lastLitRow("y"))
    }

    @Test
    fun `compact glyph pixels use one full brightness level`() {
        val frame = TextScroller("gy,").centeredFrame()!!
        val litBrightness = (0 until frame.size).flatMap { y ->
            (0 until frame.size).mapNotNull { x ->
                frame.brightness(x, y).takeIf { it > 0 }
            }
        }

        assertTrue(litBrightness.isNotEmpty())
        assertTrue(litBrightness.all { it == PixelGrid.MAX_BRIGHTNESS })
    }

    @Test
    fun `rightward text enters from the left edge`() {
        val scroller = TextScroller("HI", ScrollDirection.RIGHT)

        scroller.nextFrame()
        val entering = scroller.nextFrame()

        assertTrue((0 until 13).any { row -> entering.get(0, row) })
        assertTrue((1 until 13).all { col ->
            (0 until 13).none { row -> entering.get(col, row) }
        })
    }

    private fun PixelGrid.isBlank(): Boolean =
        (0 until size).all { x -> (0 until size).none { y -> get(x, y) } }
}
