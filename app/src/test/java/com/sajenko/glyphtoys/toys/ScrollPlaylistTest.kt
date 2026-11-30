package com.sajenko.glyphtoys.toys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollPlaylistTest {
    @Test
    fun `playlist pauses between messages and finishes after configured rounds`() {
        val playlist = ScrollPlaylist(messageCount = 2, repeatCount = 2)

        playlist.finishCurrentMessage()
        assertEquals(1, playlist.messageIndex)
        assertTrue(playlist.isPaused)
        assertFalse(playlist.isActive)

        playlist.resumeAfterPause()
        playlist.finishCurrentMessage()
        assertEquals(0, playlist.messageIndex)
        assertEquals(1, playlist.completedRounds)
        assertTrue(playlist.isPaused)

        playlist.resumeAfterPause()
        playlist.finishCurrentMessage()
        playlist.resumeAfterPause()
        playlist.finishCurrentMessage()

        assertEquals(2, playlist.completedRounds)
        assertTrue(playlist.isFinished)
        assertFalse(playlist.isActive)
        assertFalse(playlist.isPaused)
    }

    @Test
    fun `zero repeats keeps cycling indefinitely`() {
        val playlist = ScrollPlaylist(messageCount = 1, repeatCount = 0)

        repeat(3) {
            playlist.finishCurrentMessage()
            assertTrue(playlist.isPaused)
            playlist.resumeAfterPause()
        }

        assertEquals(3, playlist.completedRounds)
        assertFalse(playlist.isFinished)
        assertTrue(playlist.isActive)
    }
}
