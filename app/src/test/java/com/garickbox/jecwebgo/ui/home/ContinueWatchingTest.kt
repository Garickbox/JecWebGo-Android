package com.garickbox.jecwebgo.ui.home

import com.garickbox.jecwebgo.data.store.PlayLogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinueWatchingTest {

    @Test
    fun `filters short and finished movies while keeping unfinished and finished series`() {
        val items = listOf(
            PlayLogEntry(type = "phone", title = "Too Short", magnet = "magnet:?xt=urn:btih:h1", hash = "h1", time = 100, position = 10_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Finished Movie", magnet = "magnet:?xt=urn:btih:h2", hash = "h2", time = 200, position = 550_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Half Movie", magnet = "magnet:?xt=urn:btih:h3", hash = "h3", time = 300, position = 300_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Series Ep Done", magnet = "magnet:?xt=urn:btih:h4", hash = "h4", time = 400, position = 560_000, duration = 600_000, fileIndex = 2, fileName = "Show.S01E02.mkv")
        )

        val out = buildContinueWatching(items)

        assertEquals(listOf("h4", "h3"), out.map { it.entry.hash })
        assertEquals(50, out[1].progressPercent)
        assertEquals(5, out[1].remainingMinutes)
        assertEquals("осталось 5 мин", out[1].remainingLabel)
        assertTrue(out[0].episodeLabel.contains("Серия 2"))
    }

    @Test
    fun `filters entries without playable magnet unless hash is in catalog index`() {
        val items = listOf(
            PlayLogEntry(type = "phone", title = "No Magnet", hash = "orphan", time = 100, position = 120_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Bad Scheme", magnet = "http://example.com/file.mkv", hash = "bad", time = 200, position = 120_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Catalog Match", hash = "incat", time = 300, position = 120_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "Direct Magnet", magnet = "magnet:?xt=urn:btih:direct", time = 400, position = 120_000, duration = 600_000)
        )

        assertEquals(listOf("Direct Magnet"), buildContinueWatching(items).map { it.entry.title })
        assertEquals(
            listOf("Direct Magnet", "Catalog Match"),
            buildContinueWatching(items, playableHashes = setOf("incat")).map { it.entry.title }
        )
    }

    @Test
    fun `deduplicates by normalized hash or btih keeping newest and sorts descending by time`() {
        val items = listOf(
            PlayLogEntry(type = "phone", title = "Old A", magnet = "magnet:?xt=urn:btih:ABC", hash = "ABC", time = 10, position = 120_000, duration = 600_000),
            PlayLogEntry(type = "phone", title = "New A", magnet = "magnet:?xt=urn:btih:abc&dn=new", time = 50, position = 240_000, duration = 600_000),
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
            PlayLogEntry(type = "phone", title = "Movie $idx", magnet = "magnet:?xt=urn:btih:h$idx", hash = "h$idx", time = idx.toLong(), position = 120_000, duration = 600_000)
        }
        assertEquals(10, buildContinueWatching(many, limit = 10).size)
    }
}
