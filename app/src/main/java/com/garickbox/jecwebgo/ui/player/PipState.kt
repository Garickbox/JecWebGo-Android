package com.garickbox.jecwebgo.ui.player

import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.MutableStateFlow

object PipState {
    val isInPip = mutableStateOf(false)

    /** Команды из PiP-окошка (RemoteAction) и при его закрытии: "toggle" | "stop" | null */
    val command = MutableStateFlow<String?>(null)

    /**
     * Прямой стоп плеера из MainActivity.onStop при закрытии PiP.
     * Compose-эффект на [command] при остановленной активити может не выполниться —
     * звук продолжит играть в фоне. Выставляет PlayerScreen, чистит при уходе из композиции.
     */
    @Volatile var playerStopper: (() -> Unit)? = null
}
