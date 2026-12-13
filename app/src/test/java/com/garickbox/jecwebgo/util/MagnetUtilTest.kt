package com.garickbox.jecwebgo.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MagnetUtilTest {

    @Test
    fun `hashOf extracts hex infohash and lowercases it`() {
        val magnet = "magnet:?xt=urn:btih:0123456789ABCDEF0123456789ABCDEF01234567&dn=Test"
        assertEquals("0123456789abcdef0123456789abcdef01234567", MagnetUtil.hashOf(magnet))
    }

    @Test
    fun `hashOf decodes base32 infohash`() {
        // Base32(hex 0123456789abcdef0123456789abcdef01234567) без padding
        val magnet = "magnet:?xt=urn:btih:AERUKZ4JVPG66AJDIVTYTK6N54ASGRLH"
        assertEquals("0123456789abcdef0123456789abcdef01234567", MagnetUtil.hashOf(magnet))
    }

    @Test
    fun `hashOf returns empty for garbage`() {
        assertEquals("", MagnetUtil.hashOf("magnet:?xt=urn:btih:XYZ"))
        assertEquals("", MagnetUtil.hashOf(""))
        assertEquals("", MagnetUtil.hashOf("not a magnet"))
    }

    @Test
    fun `hashOf decodes all-zero base32 hash`() {
        val magnet = "magnet:?xt=urn:btih:" + "A".repeat(32)
        assertEquals("00".repeat(20), MagnetUtil.hashOf(magnet))
    }

    @Test
    fun `enrich returns blank unchanged`() {
        assertEquals("", MagnetUtil.enrich(""))
        assertEquals("   ", MagnetUtil.enrich("   "))
    }

    @Test
    fun `enrich adds trackers and does not duplicate existing ones`() {
        val base = "magnet:?xt=urn:btih:" + "a".repeat(40)
        val once = MagnetUtil.enrich(base)
        assertTrue(once.contains("&tr=udp://tracker.opentrackr.org:1337/announce"))
        // Повторный вызов не должен плодить дубли трекеров
        assertEquals(once, MagnetUtil.enrich(once))
    }
}
