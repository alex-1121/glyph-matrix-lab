package com.sajenko.glyphtoys.toys

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlyphFontTest {
    @Test
    fun `supports lowercase letters and expanded punctuation`() {
        val supported = "abcdefghijklmnopqrstuvwxyz@#$%&'\"()[]/\\_=+*<>^~;"

        supported.forEach { character ->
            assertTrue("Expected '$character' to be supported", GlyphFont.isSupported(character))
            GlyphFont.buildTextBitmap(character.toString())
        }
        assertFalse(GlyphFont.isSupported('€'))
    }

    @Test
    fun `lowercase letters have distinct glyphs`() {
        val uppercase = GlyphFont.buildTextBitmap("A")
        val lowercase = GlyphFont.buildTextBitmap("a")

        assertNotEquals(uppercase.map { it.toList() }, lowercase.map { it.toList() })
    }
}
