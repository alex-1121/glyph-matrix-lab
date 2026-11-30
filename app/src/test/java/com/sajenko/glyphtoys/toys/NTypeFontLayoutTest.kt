package com.sajenko.glyphtoys.toys

import org.junit.Assert.assertEquals
import org.junit.Test

class NTypeFontLayoutTest {
    @Test
    fun `font size shrinks to fit ascent and descent within available height`() {
        assertEquals(
            16f * 11f / 19f,
            NTypeFontLayout.fitSizeToHeight(
                requestedSize = 16f,
                ascent = -15f,
                descent = 4f,
                maxHeight = 11,
            ),
            0.001f,
        )
    }

    @Test
    fun `font size stays unchanged when its metrics already fit`() {
        assertEquals(
            12f,
            NTypeFontLayout.fitSizeToHeight(
                requestedSize = 12f,
                ascent = -7f,
                descent = 2f,
                maxHeight = 11,
            ),
            0f,
        )
    }

    @Test
    fun `font baseline offset centers complete font metrics`() {
        assertEquals(-1, NTypeFontLayout.centeredYOffset(viewHeight = 13, ascent = -7f, descent = 2f))
    }
}
