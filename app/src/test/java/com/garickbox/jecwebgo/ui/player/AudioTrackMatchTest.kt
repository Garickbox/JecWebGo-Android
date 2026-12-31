package com.garickbox.jecwebgo.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioTrackMatchTest {

    private val tracks = listOf(
        1 to "Russian (LostFilm)",
        2 to "English [Original]",
        3 to "Russian (HDRezka)"
    )

    @Test
    fun `matches exact track name ignoring case`() {
        assertEquals(3 to "Russian (HDRezka)", matchAudioTrackByPref(tracks, "russian (hdrezka)"))
    }

    @Test
    fun `matches by significant token when exact name differs`() {
        assertEquals(1 to "Russian (LostFilm)", matchAudioTrackByPref(tracks, "LostFilm 5.1"))
    }

    @Test
    fun `returns null for blank preference or empty tracks`() {
        assertNull(matchAudioTrackByPref(tracks, "   "))
        assertNull(matchAudioTrackByPref(emptyList(), "Russian"))
    }
}
