package com.garickbox.jecwebgo.ui.player

/**
 * Политика автопрятания панели управления плеером.
 * Панель НЕ должна зависать ни в одном состоянии: во время воспроизведения
 * прячется через 4–5 с, на паузе — через 10 с (дать прочитать, но не висеть
 * вечно сверху), при буферизации — быстро (2.5 с), чтобы scrims не затеняли
 * кадр поверх чипа «Буферизация», при открытых шитах таймер на паузе.
 * Таймер перезапускается любым взаимодействием (keyActivityNonce).
 */
object PlayerOverlayPolicy {
    fun autoHideTimeoutMs(isTv: Boolean, isPlaying: Boolean, isBuffering: Boolean = false): Long = when {
        isBuffering -> 2_500L
        !isPlaying -> 10_000L
        isTv -> 5_000L
        else -> 4_000L
    }

    fun shouldAutoHide(controlsVisible: Boolean, anySheetOpen: Boolean): Boolean =
        controlsVisible && !anySheetOpen
}
