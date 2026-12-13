package com.garickbox.jecwebgo.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerOverlayPolicyTest {

    @Test
    fun `hides when no sheets open regardless of playing state`() {
        assertTrue(PlayerOverlayPolicy.shouldAutoHide(true, false))
    }

    @Test
    fun `does not hide while a sheet is open`() {
        assertFalse(PlayerOverlayPolicy.shouldAutoHide(true, true))
    }

    @Test
    fun `already hidden stays hidden`() {
        assertFalse(PlayerOverlayPolicy.shouldAutoHide(false, false))
    }

    @Test
    fun `timeouts playing vs paused and tv vs touch`() {
        assertEquals(5_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = true, isPlaying = true))
        assertEquals(4_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = false, isPlaying = true))
        assertEquals(10_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = true, isPlaying = false))
        assertEquals(10_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = false, isPlaying = false))
        // Буферизация при "играющем" плеере — тоже 10с, панель не должна прятаться посреди загрузки
        assertEquals(10_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = true, isPlaying = true, isBuffering = true))
        assertEquals(10_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = false, isPlaying = true, isBuffering = true))
    }
}
