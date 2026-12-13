package com.garickbox.jecwebgo.ui.player

/**
 * Политика автопрятания панели управления плеером.
 * Раньше панель пряталась строго через N секунд после показа: папка
 * «заедавшего» поведения — панель исчезала на паузе и посреди нажатий.
 * Теперь: не прячем на паузе, не прячем при открытых шитах, таймер
 * перезапускается любым взаимодействием (keyActivityNonce).
 */
object PlayerOverlayPolicy {
    fun autoHideTimeoutMs(isTv: Boolean): Long = if (isTv) 5_000L else 4_000L

    fun shouldAutoHide(controlsVisible: Boolean, anySheetOpen: Boolean, isPlaying: Boolean): Boolean =
        controlsVisible && !anySheetOpen && isPlaying
}
