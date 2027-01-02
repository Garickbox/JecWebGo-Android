package com.garickbox.jecwebgo.ui.player

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type

internal fun remoteSeekStepSec(streakCount: Int): Int = when {
    streakCount >= 8 -> 60
    streakCount >= 4 -> 30
    else -> 10
}

internal fun handlePlayerKeyEvent(
    ev: KeyEvent,
    isInPip: Boolean,
    firstFrameReady: Boolean,
    uiLocked: Boolean,
    isPlaying: Boolean,
    controlsVisible: Boolean,
    showNextUp: Boolean,
    onActivity: () -> Unit,
    onPause: () -> Unit,
    onPlay: () -> Unit,
    onExit: () -> Unit,
    onSeek: (dir: Int) -> Unit,
    onNextSeries: () -> Unit,
    onPrevSeries: () -> Unit,
    onOpenSubSheet: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onControlsVisibleChange: (Boolean) -> Unit,
    onShowOsd: (String) -> Unit
): Boolean {
    if (ev.type != KeyEventType.KeyDown || isInPip || !firstFrameReady || uiLocked) {
        return false
    }
    onActivity()
    return when (ev.nativeKeyEvent.keyCode) {
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        AndroidKeyEvent.KEYCODE_SPACE -> {
            if (isPlaying) {
                onPause()
                onShowOsd("⏸ Пауза")
            } else {
                onPlay()
                onShowOsd("▶ Играет")
            }
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
            if (!isPlaying) onPlay()
            onShowOsd("▶ Играет")
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
            if (isPlaying) onPause()
            onShowOsd("⏸ Пауза")
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_STOP -> {
            onExit()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
            onSeek(-1)
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
            onSeek(1)
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_NEXT,
        AndroidKeyEvent.KEYCODE_CHANNEL_UP -> {
            onNextSeries()
            onShowOsd("⏭ Следующая серия")
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS,
        AndroidKeyEvent.KEYCODE_CHANNEL_DOWN -> {
            onPrevSeries()
            onShowOsd("⏮ Предыдущая серия")
            true
        }
        AndroidKeyEvent.KEYCODE_CAPTIONS -> {
            onOpenSubSheet()
            true
        }
        AndroidKeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> {
            onOpenAudioSheet()
            true
        }
        AndroidKeyEvent.KEYCODE_MENU,
        AndroidKeyEvent.KEYCODE_INFO -> {
            onControlsVisibleChange(!controlsVisible)
            true
        }
        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
            if (!controlsVisible && !showNextUp) {
                onSeek(-1)
                true
            } else false
        }
        AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
            if (!controlsVisible && !showNextUp) {
                onSeek(1)
                true
            } else false
        }
        AndroidKeyEvent.KEYCODE_DPAD_CENTER,
        AndroidKeyEvent.KEYCODE_ENTER,
        AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
        AndroidKeyEvent.KEYCODE_DPAD_UP,
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
            if (!controlsVisible && !showNextUp) {
                onControlsVisibleChange(true)
                true
            } else false
        }
        else -> false
    }
}
