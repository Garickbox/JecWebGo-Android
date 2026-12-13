package com.garickbox.jecwebgo.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseQualityTest {

    @Test
    fun `tiers from release names`() {
        assertEquals(4, ReleaseQuality.tier("Matrix 2160p WEB-DL HEVC"))
        assertEquals(4, ReleaseQuality.tier("Фильм 4K UHD BluRay"))
        assertEquals(3, ReleaseQuality.tier("Фильм 1440p"))
        assertEquals(2, ReleaseQuality.tier("Фильм 1080p BDRip"))
        assertEquals(1, ReleaseQuality.tier("Фильм 720p HDRip"))
        assertEquals(0, ReleaseQuality.tier("Фильм CAM"))
    }

    @Test
    fun `badges Alcopa style`() {
        assertEquals("4K", ReleaseQuality.badge(4))
        assertEquals("1440p", ReleaseQuality.badge(3))
        assertEquals("FHD", ReleaseQuality.badge(2))
        assertEquals("HD", ReleaseQuality.badge(1))
        assertEquals("", ReleaseQuality.badge(0))
    }

    @Test
    fun `hdr detection does not fire on HDRip source tag`() {
        assertTrue(ReleaseQuality.isHdr("Фильм 2160p HDR10 Dolby Vision"))
        assertTrue(ReleaseQuality.isHdr("Фильм HDR HEVC"))
        assertFalse(ReleaseQuality.isHdr("Фильм 720p HDRip"))
        assertFalse(ReleaseQuality.isHdr("Фильм 1080p BDRip"))
    }
}
