package com.garickbox.jecwebgo.data.store

import com.garickbox.jecwebgo.ui.player.matchSubtitleTrackByPref
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayLogMergeTest {

    @Test
    fun `merge preserves audio delays subs speed watched and episode positions`() {
        val old = PlayLogEntry(
            type = "phone",
            title = "Series",
            magnet = "magnet:?xt=urn:btih:abc123",
            hash = "abc123",
            time = 100L,
            position = 120_000L,
            duration = 600_000L,
            fileIndex = 1,
            fileName = "S01E01.mkv",
            audioPref = "LostFilm",
            subPref = "Russian Forced",
            playbackSpeed = 1.5f,
            audioDelayMs = 200L,
            spuDelayMs = -100L,
            watchedIndices = listOf(1),
            episodePositions = mapOf(1 to 120_000L)
        )
        val incoming = PlayLogEntry(
            type = "phone",
            title = "Series",
            magnet = "",
            hash = "abc123",
            time = 200L,
            position = 90_000L,
            duration = 600_000L,
            fileIndex = 2,
            fileName = "S01E02.mkv"
        )

        val merged = mergePlayLogEntry(old, incoming)

        assertEquals("magnet:?xt=urn:btih:abc123", merged.magnet)
        assertEquals("LostFilm", merged.audioPref)
        assertEquals("Russian Forced", merged.subPref)
        assertEquals(1.5f, merged.playbackSpeed, 0.001f)
        assertEquals(200L, merged.audioDelayMs)
        assertEquals(-100L, merged.spuDelayMs)
        assertEquals(listOf(1), merged.watchedIndices)
        assertEquals(mapOf(1 to 120_000L, 2 to 90_000L), merged.episodePositions)
    }

    @Test
    fun `merge keeps old prefs when saving new subPref and speed`() {
        val old = PlayLogEntry(
            type = "phone",
            title = "Show",
            magnet = "m1",
            hash = "h1",
            audioPref = "HDRezka",
            audioDelayMs = 150L,
            spuDelayMs = 50L
        )
        val incoming = PlayLogEntry(
            type = "phone",
            title = "Show",
            magnet = "m1",
            hash = "h1",
            subPref = SUB_PREF_OFF,
            playbackSpeed = 1.25f
        )

        val merged = mergePlayLogEntry(old, incoming)

        assertEquals("HDRezka", merged.audioPref)
        assertEquals(150L, merged.audioDelayMs)
        assertEquals(50L, merged.spuDelayMs)
        assertEquals(SUB_PREF_OFF, merged.subPref)
        assertEquals(1.25f, merged.playbackSpeed, 0.001f)
    }

    @Test
    fun `clampPlaybackSpeed constrains to 0_5 to 2_0 and guards NaN`() {
        assertEquals(0.5f, clampPlaybackSpeed(0.1f), 0.001f)
        assertEquals(2.0f, clampPlaybackSpeed(3.0f), 0.001f)
        assertEquals(1.25f, clampPlaybackSpeed(1.25f), 0.001f)
        assertEquals(1.0f, clampPlaybackSpeed(Float.NaN), 0.001f)
        assertEquals(1.0f, clampPlaybackSpeed(Float.POSITIVE_INFINITY), 0.001f)
    }

    @Test
    fun `json backward compatibility applies defaults for subPref and playbackSpeed`() {
        val legacyJson = """{"type":"phone","title":"Movie","hash":"h1"}"""
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString<PlayLogEntry>(legacyJson)
        assertEquals("", decoded.subPref)
        assertEquals(1.0f, decoded.playbackSpeed, 0.001f)
        val reencoded = Json { ignoreUnknownKeys = true }.encodeToString(decoded)
        assertEquals(decoded, Json { ignoreUnknownKeys = true }.decodeFromString<PlayLogEntry>(reencoded))
    }

    @Test
    fun `matchSubtitleTrackByPref matches exact token russian fallback and skips off`() {
        val tracks = listOf(
            10 to "English SDH",
            11 to "Русские (форсированные)",
            12 to "French"
        )
        assertEquals(10 to "English SDH", matchSubtitleTrackByPref(tracks, "english sdh"))
        assertEquals(11 to "Русские (форсированные)", matchSubtitleTrackByPref(tracks, "Russian Full"))
        assertNull(matchSubtitleTrackByPref(tracks, SUB_PREF_OFF))
        assertNull(matchSubtitleTrackByPref(tracks, ""))
        assertNull(matchSubtitleTrackByPref(emptyList(), "English"))
    }
}
