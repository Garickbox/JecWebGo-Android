package com.garickbox.jecwebgo.ui.player

/**
 * Политика автопрятания панели управления плеером.
 * Панель НЕ должна зависать ни в одном состоянии: во время воспроизведения
 * прячется через 4–5 с, на паузе/буферизации — через 10 с (дать прочитать,
 * но не висеть вечно сверху), при открытых шитах таймер на паузе.
 * Таймер перезапускается любым взаимодействием (keyActivityNonce).
 */
object PlayerOverlayPolicy {
    fun autoHideTimeoutMs(isTv: Boolean, isPlaying: Boolean): Long = when {
        isPlaying && isTv -> 5_000L
        isPlaying -> 4_000L
        else -> 10_000L
    }

    fun shouldAutoHide(controlsVisible: Boolean, anySheetOpen: Boolean): Boolean =
        controlsVisible && !anySheetOpen
}
