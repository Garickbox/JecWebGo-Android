package com.garickbox.jecwebgo.ui.home

import com.garickbox.jecwebgo.data.store.PlayLogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinueWatchingTest {

    @Test
    fun `filters short and finished movies while keeping unfinished and finished series`() {
        val items = listOf(
            PlayLogEntry(type = "phone", title = "Too Short", hash = "h1", time = 100, position = 10_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Finished Movie", hash = "h2", time = 200, position = 550_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Half Movie", hash = "h3", time = 300, position = 300_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Series Ep Done", hash = "h4", time = 400, position = 560_000, duration = 600_000, fileIndex = 2, fileName = "Show.S01E02.mkv")
        )

        val out = buildContinueWatching(items)

        assertEquals(listOf("h4", "h3"), out.map { it.entry.hash })
        assertEquals(50, out[1].progressPercent)
        assertEquals(5, out[1].remainingMinutes)
        assertEquals("осталось 5 мин", out[1].remainingLabel)
        assertTrue(out[0].episodeLabel.contains("Серия 2"))
    }

    @Test
    fun `deduplicates by hash keeping newest and sorts descending by time`() {
        val items = listOf(
            PlayLogEntry(type = "phone", title = "Old A", hash = "ABC", time = 10, position = 120_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "New A", hash = "abc", time = 50, position = 240_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Item B", magnet = "magnet:?xt=urn:btih:zzz", time = 30, position = 180_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Item C", magnet = "magnet:?xt=urn:btih:yyy", time = 70, position = 60_000, duration = 600_000)
        )

        val out = buildContinueWatching(items, limit = 10)

        assertEquals(listOf("Item C", "New A", "Item B"), out.map { it.entry.title })
        assertEquals(40, out[1].progressPercent)
    }

    @Test
    fun `formats remaining hours and minutes cleanly and respects limit`() {
        assertEquals("осталось 23 мин", formatRemainingLabel(23))
        assertEquals("осталось 1 ч", formatRemainingLabel(60))
        assertEquals("осталось 1 ч 15 мин", formatRemainingLabel(75))
        assertEquals("", formatRemainingLabel(0))

        val many = (1..15).map { idx ->
            PlayLogEntry(type = "phone", title = "Movie $idx", hash = "h$idx", time = idx.toLong(), position = 120_000, duration = 600_000)
        }
        assertEquals(10, buildContinueWatching(many, limit = 10).size)
    }
}
