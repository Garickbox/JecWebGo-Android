package com.garickbox.jecwebgo.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRepositoryTest {

    @Test
    fun `parseJacred accepts v4 sid as string and seeders field`() {
        val body = """[{"title":"Матрица / The Matrix (1999) BDRip 1080p","sid":"12345678","tracker":"rutracker","magnet":"magnet:?xt=urn:btih:abc","size":"1099511627776","seeders":50,"peers":10,"year":1999},{"title":"Без sid","magnet":"magnet:?xt=urn:btih:def"}]"""
        val items = SearchRepository.parseJacred(body)
        assertEquals(1, items.size)
        assertEquals(12345678, items[0].sid)
        assertEquals(50, items[0].pir)
        assertEquals(1099511627776L, items[0].size)
        assertEquals("1999", items[0].relased)
    }

    @Test
    fun `parseJacred old format with int sid and pir still works`() {
        val body = """[{"title":"Фильм","sid":42,"magnet":"magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567","pir":7,"sizeName":"1.4 GB"}]"""
        val items = SearchRepository.parseJacred(body)
        assertEquals(1, items.size)
        assertEquals(42, items[0].sid)
        assertEquals(7, items[0].pir)
        assertEquals("1.4 GB", items[0].sizeName)
    }

    @Test
    fun `parseJacred sorts by seeders pir descending rather than topic id sid`() {
        val body = """[
            {"title":"Old high seeds","sid":10,"magnet":"magnet:?xt=urn:btih:1111111111111111111111111111111111111111","pir":120,"sizeName":"1 GB"},
            {"title":"New low seeds","sid":999999,"magnet":"magnet:?xt=urn:btih:2222222222222222222222222222222222222222","pir":3,"sizeName":"2 GB"}
        ]"""
        val items = SearchRepository.parseJacred(body)
        assertEquals(2, items.size)
        assertEquals("Old high seeds", items[0].title)
        assertEquals("New low seeds", items[1].title)
    }

    @Test
    fun `parseJacred throws on non-json body`() {
        var threw = false
        try { SearchRepository.parseJacred("404 page not found") } catch (e: Exception) { threw = true }
        assertTrue(threw)
    }

    @Test
    fun `parseApibay builds magnet from info_hash and formats size`() {
        val body = """[{"id":"7349687","name":"The Matrix (1999) 1080p YIFY","info_hash":"D7A46713EAEE18C746B3254B7D1492A50FD9D6CE","seeders":"944","size":"1992277407","imdb":"tt0133093"},{"id":"1","name":"Битая раздача без хэша"}]"""
        val items = SearchRepository.parseApibay(body)
        assertEquals(1, items.size)
        assertTrue(items[0].magnet.startsWith("magnet:?xt=urn:btih:d7a46713eaee18c746b3254b7d1492a50fd9d6ce"))
        assertTrue(items[0].magnet.contains("&dn=The+Matrix+%281999%29+1080p+YIFY"))
        assertTrue(items[0].magnet.contains("&tr=udp://tracker.opentrackr.org:1337/announce"))
        assertEquals(944, items[0].pir)
        assertEquals(7349687, items[0].sid)
        assertEquals("1.9 GB", items[0].sizeName)
    }

    @Test
    fun `parseJackettV2 reads Results with magnet, seeders and info quality`() {
        val body = """{"Results":[{"Tracker":"rutracker","Details":"https://rutracker.org/forum/viewtopic.php?t=6306464","Title":"Матрица / The Matrix (1999) WEB-DL 2160p","Size":19810536652,"PublishDate":"2026-07-17T00:56:00","Seeders":427,"Peers":48,"MagnetUri":"magnet:?xt=urn:btih:61065ea115b7cc3e8db9fb5ab1f6f327f08bd1c9","info":{"quality":2160,"videotype":"hdr","sizeName":"18.45 GB"}},{"Tracker":"rutracker","Title":"Без магнита","Seeders":5}]}"""
        val items = SearchRepository.parseJackettV2(body)
        assertEquals(1, items.size)
        assertEquals(6306464, items[0].sid)
        assertEquals(427, items[0].pir)
        assertEquals(2160, items[0].quality)
        assertEquals("hdr", items[0].videotype)
        assertEquals("2026", items[0].relased)
        assertEquals("18.45 GB", items[0].sizeName)
        assertTrue(items[0].magnet.startsWith("magnet:?xt=urn:btih:61065ea1"))
    }

    @Test
    fun `formatSize handles units`() {
        assertEquals("512 B", SearchRepository.formatSize(512))
        assertEquals("1.5 KB", SearchRepository.formatSize(1536))
        assertEquals("2.0 MB", SearchRepository.formatSize(2L * 1024 * 1024))
    }
}
