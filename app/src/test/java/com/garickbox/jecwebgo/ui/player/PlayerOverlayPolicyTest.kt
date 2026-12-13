package com.garickbox.jecwebgo.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerOverlayPolicyTest {

    @Test
    fun `hides when playing, no sheets open`() {
        assertTrue(PlayerOverlayPolicy.shouldAutoHide(true, false, true))
    }

    @Test
    fun `does not hide while paused`() {
        assertFalse(PlayerOverlayPolicy.shouldAutoHide(true, false, false))
    }

    @Test
    fun `does not hide while a sheet is open`() {
        assertFalse(PlayerOverlayPolicy.shouldAutoHide(true, true, true))
        assertFalse(PlayerOverlayPolicy.shouldAutoHide(true, true, false))
    }

    @Test
    fun `already hidden stays hidden`() {
        assertFalse(PlayerOverlayPolicy.shouldAutoHide(false, false, true))
    }

    @Test
    fun `timeouts differ for tv and touch`() {
        assertEquals(5_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = true))
        assertEquals(4_000L, PlayerOverlayPolicy.autoHideTimeoutMs(isTv = false))
    }
}
