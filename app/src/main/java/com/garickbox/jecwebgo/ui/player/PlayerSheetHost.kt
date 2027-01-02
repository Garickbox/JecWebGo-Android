package com.garickbox.jecwebgo.ui.player

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import com.garickbox.jecwebgo.data.store.PlayLogStore
import com.garickbox.jecwebgo.data.store.clampPlaybackSpeed
import com.garickbox.jecwebgo.domain.TorrentFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

@Composable
internal fun PlayerSheetHost(
    context: Context,
    mediaPlayer: MediaPlayer,
    vlcView: VLCVideoLayout,
    logScope: CoroutineScope,
    localKey: String,
    hash: String,
    restrictedSettingsDialog: Boolean,
    audioSheet: Boolean,
    subSheet: Boolean,
    sleepSheet: Boolean,
    speedMenuSheet: Boolean,
    aspectMenuSheet: Boolean,
    seriesSheet: Boolean,
    audioTracks: List<Pair<Int, String>>,
    subTracks: List<Pair<Int, String>>,
    spuTextScale: Float,
    duration: Long,
    position: Long,
    sleepTimerMinutes: Int,
    stopAtFileEnd: Boolean,
    playbackRate: Float,
    aspectIndex: Int,
    loadingSeries: Boolean,
    seriesList: List<TorrentFile>,
    currentIdx: Int,
    watchedEpisodes: Set<Int>,
    onDismissRestricted: () -> Unit,
    onDismissAudio: () -> Unit,
    onAudioSelected: (String) -> Unit,
    onAudioDelayChange: (Long) -> Unit,
    onDismissSub: () -> Unit,
    onSubSelected: (String) -> Unit,
    onSubScaleChange: (Float) -> Unit,
    onSubScaleCommitted: () -> Unit,
    onSpuDelayChange: (Long) -> Unit,
    onStartSleepTimer: (minutes: Int, toEnd: Boolean) -> Unit,
    onDismissSleep: () -> Unit,
    onRateSelected: (Float) -> Unit,
    onDismissSpeed: () -> Unit,
    onAspectSelected: (Int) -> Unit,
    onDismissAspect: () -> Unit,
    onSelectSeries: (TorrentFile) -> Unit,
    onDismissSeries: () -> Unit
) {
    val appCtx = context.applicationContext

    if (restrictedSettingsDialog) {
        RestrictedSettingsDialog(
            context = context,
            onDismiss = onDismissRestricted
        )
    }

    AnimatedVisibility(
        visible = audioSheet,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        AudioTrackSheet(
            audioTracks = audioTracks,
            mediaPlayer = mediaPlayer,
            onSelected = { trackName ->
                onAudioSelected(trackName)
                val logMagnet = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                logScope.launch {
                    PlayLogStore.updateAudioPref(appCtx, logMagnet, hash, trackName)
                }
            },
            onAudioDelayChange = { ms ->
                onAudioDelayChange(ms)
                val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                logScope.launch { PlayLogStore.updateDelays(appCtx, lm, hash, audioDelayMs = ms) }
            },
            onDismiss = onDismissAudio
        )
    }

    AnimatedVisibility(
        visible = subSheet,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        SubtitleTrackSheet(
            subTracks = subTracks,
            spuTextScale = spuTextScale,
            mediaPlayer = mediaPlayer,
            onSelected = { subName ->
                onSubSelected(subName)
                val logMagnet = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                logScope.launch {
                    PlayLogStore.updateSubPref(appCtx, logMagnet, hash, subName)
                }
            },
            onScaleChange = onSubScaleChange,
            onScaleCommitted = onSubScaleCommitted,
            onSpuDelayChange = { ms ->
                onSpuDelayChange(ms)
                val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                logScope.launch { PlayLogStore.updateDelays(appCtx, lm, hash, spuDelayMs = ms) }
            },
            onDismiss = onDismissSub
        )
    }

    AnimatedVisibility(
        visible = sleepSheet,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        SleepTimerSheet(
            duration = duration,
            position = position,
            sleepTimerMinutes = sleepTimerMinutes,
            stopAtFileEnd = stopAtFileEnd,
            onStartSleepTimer = onStartSleepTimer,
            onDismiss = onDismissSleep
        )
    }

    AnimatedVisibility(
        visible = speedMenuSheet,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        SpeedMenuSheet(
            playbackRate = playbackRate,
            mediaPlayer = mediaPlayer,
            onRateSelected = { rate ->
                val clamped = clampPlaybackSpeed(rate)
                onRateSelected(clamped)
                val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                logScope.launch {
                    PlayLogStore.updatePlaybackSpeed(appCtx, lm, hash, clamped)
                }
            },
            onDismiss = onDismissSpeed
        )
    }

    AnimatedVisibility(
        visible = aspectMenuSheet,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        AspectMenuSheet(
            aspectIndex = aspectIndex,
            mediaPlayer = mediaPlayer,
            vlcView = vlcView,
            onAspectSelected = onAspectSelected,
            onDismiss = onDismissAspect
        )
    }

    AnimatedVisibility(
        visible = seriesSheet,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        SeriesPickerSheet(
            loadingSeries = loadingSeries,
            seriesList = seriesList,
            currentIdx = currentIdx,
            watchedIndices = watchedEpisodes,
            onSelectSeries = onSelectSeries,
            onDismiss = onDismissSeries
        )
    }
}
