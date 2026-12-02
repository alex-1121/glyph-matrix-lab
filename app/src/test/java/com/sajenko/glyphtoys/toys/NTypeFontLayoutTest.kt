package com.sajenko.glyphtoys.toys

import org.junit.Assert.assertEquals
import org.junit.Test

class NTypeFontLayoutTest {
    @Test
    fun `font size shrinks to fit ascent and descent around shared baseline`() {
        assertEquals(
            16f * 8f / 15f,
            NTypeFontLayout.fitSizeToBaseline(
                requestedSize = 16f,
                ascent = -15f,
                descent = 4f,
                baseline = 9,
                viewHeight = 13,
            ),
            0.001f,
        )
    }

    @Test
    fun `font size stays unchanged when its metrics already fit`() {
        assertEquals(
            12f,
            NTypeFontLayout.fitSizeToBaseline(
                requestedSize = 12f,
                ascent = -7f,
                descent = 2f,
                baseline = 9,
                viewHeight = 13,
            ),
            0f,
        )
    }

    @Test
    fun `font baseline offset places the SDK baseline at the shared row`() {
        val offset = NTypeFontLayout.baselineYOffset(
            viewHeight = 13,
            baseline = 9,
            ascent = -7f,
            descent = 2f,
        )

        assertEquals(-1, offset)
        assertEquals(9f, (13f + 7f) / 2f + offset, 0f)
    }

    @Test
    fun `font size observes a smaller style height without moving its baseline`() {
        assertEquals(
            12f * 9f / 14f,
            NTypeFontLayout.fitSizeToBaseline(
                requestedSize = 12f,
                ascent = -11f,
                descent = 3f,
                baseline = 9,
                viewHeight = 13,
                maxTextHeight = 9,
            ),
            0.001f,
        )
    }
}
