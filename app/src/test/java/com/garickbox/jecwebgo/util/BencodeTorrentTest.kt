package com.garickbox.jecwebgo.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BencodeTorrentTest {

    // Минимальный .torrent: announce + info{length, name, piece length, pieces}
    private fun torrentBytes(name: String = "Test123"): ByteArray {
        val info = "d6:lengthi1024e4:name${name.length}:$name" +
            "12:piece lengthi16384e6:pieces20:" + "a".repeat(20) + "e"
        val torrent = "d8:announce32:https://tracker.example/announce4:info${info}e"
        return torrent.toByteArray(Charsets.UTF_8)
    }

    @Test
    fun `toMagnet extracts name and sha1 of raw info dict`() {
        val info = torrentBytes()
        val result = BencodeTorrent.toMagnet(info)
        assertNotNull(result)
        result!!
        assertEquals("Test123", result.name)
        // SHA1 от сырого info-словаря (python: hashlib.sha1(info_bytes))
        assertEquals("1e178fa146f78db000e1ffb10603bb6f6b074ee3", result.infoHash)
        assertTrue(result.magnet.startsWith("magnet:?xt=urn:btih:1e178fa146f78db000e1ffb10603bb6f6b074ee3"))
        assertTrue(result.magnet.contains("&dn=Test123"))
    }

    @Test
    fun `toMagnet url-encodes name with spaces`() {
        val result = BencodeTorrent.toMagnet(torrentBytes("My Movie"))
        assertNotNull(result)
        assertEquals("My Movie", result!!.name)
        assertTrue(result.magnet.contains("&dn=My+Movie"))
    }

    @Test
    fun `toMagnet returns null for garbage and truncated input`() {
        assertNull(BencodeTorrent.toMagnet("not a torrent".toByteArray()))
        assertNull(BencodeTorrent.toMagnet(ByteArray(0)))
        val truncated = torrentBytes().copyOfRange(0, 20)
        assertNull(BencodeTorrent.toMagnet(truncated))
    }
}
