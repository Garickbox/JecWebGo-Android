package com.garickbox.jecwebgo.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.admin.TouchBlockerService
import com.garickbox.jecwebgo.domain.TorrentFile
import com.garickbox.jecwebgo.ui.common.tvFocusable
import kotlinx.coroutines.delay
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BoxScope.PlayerControlsOverlay(
    currentTitle: String,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    playbackRate: Float,
    aspectIndex: Int,
    sleepTimerEndMs: Long,
    sleepTimerRemaining: Long,
    audioTracksCount: Int,
    subTracksCount: Int,
    seriesList: List<TorrentFile>,
    currentIdx: Int,
    mediaPlayer: MediaPlayer,
    vlcView: VLCVideoLayout,
    isTv: Boolean = false,
    overscanPad: Dp = 0.dp,
    onBack: () -> Unit,
    onPlaybackRateChange: (Float) -> Unit,
    onOpenSpeedMenu: () -> Unit,
    onOpenSleepMenu: () -> Unit,
    onAspectIndexChange: (Int) -> Unit,
    onOpenAspectMenu: () -> Unit,
    onPrevSeries: () -> Unit,
    onNextSeries: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubs: () -> Unit,
    onOpenSeries: () -> Unit
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val playFocusRequester = remember { FocusRequester() }
    var clockNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val clockFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(isTv) {
        if (isTv) {
            runCatching { playFocusRequester.requestFocus() }
            while (true) {
                clockNowMs = System.currentTimeMillis()
                delay(15_000L)
            }
        }
    }

    Row(
        Modifier.fillMaxWidth().align(Alignment.TopCenter)
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(top = overscanPad, start = overscanPad, end = overscanPad)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .focusGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.05f)
        ) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
        }
        Text(
            currentTitle, color = Color.White, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp)
        )
        if (isTv) {
            val nowStr = clockFmt.format(Date(clockNowMs))
            val endsLabel = if (duration > position && duration > 0L) {
                val remMs = ((duration - position).coerceAtLeast(0L) / playbackRate.coerceAtLeast(0.5f)).toLong()
                " · до ${clockFmt.format(Date(clockNowMs + remMs))}"
            } else ""
            Text(
                "$nowStr$endsLabel",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
        Box(
            modifier = Modifier
                .tvFocusable(cornerRadius = 8.dp, borderWidth = 2.dp, scaleOnFocus = 1.04f)
                .combinedClickable(
                    onClick = {
                        val nextRate = when (playbackRate) {
                            1.0f -> 1.25f
                            1.25f -> 1.5f
                            1.5f -> 2.0f
                            2.0f -> 0.75f
                            else -> 1.0f
                        }
                        onPlaybackRateChange(nextRate)
                        mediaPlayer.rate = nextRate
                        android.util.Log.d("JecWeb", "VLC rate set=${nextRate}x get=${mediaPlayer.rate}")
                    },
                    onLongClick = { onOpenSpeedMenu() }
                )
                .padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Text("${playbackRate}x", color = Color.White, fontSize = 13.sp)
        }
        TextButton(
            onClick = onOpenSleepMenu,
            modifier = Modifier.tvFocusable(cornerRadius = 8.dp, borderWidth = 2.dp, scaleOnFocus = 1.04f),
            contentPadding = PaddingValues(horizontal = 6.dp)
        ) {
            val txt = if (sleepTimerEndMs > 0L) {
                val m = (sleepTimerRemaining / 60000).toInt()
                val s = ((sleepTimerRemaining / 1000) % 60).toInt()
                "🌙 %d:%02d".format(m, s)
            } else "🌙"
            Text(txt, color = Color.White, fontSize = 13.sp)
        }
        val aspectLabelsTop = listOf("Auto", "16:9", "4:3", "1:1", "21:9")
        Box(
            modifier = Modifier
                .tvFocusable(cornerRadius = 8.dp, borderWidth = 2.dp, scaleOnFocus = 1.04f)
                .combinedClickable(
                    onClick = {
                        val nextIdx = (aspectIndex + 1) % aspectLabelsTop.size
                        onAspectIndexChange(nextIdx)
                        val newAspect = if (nextIdx == 0) null else aspectLabelsTop[nextIdx]
                        applyVlcAspectRatio(mediaPlayer, vlcView, newAspect)
                    },
                    onLongClick = { onOpenAspectMenu() }
                )
                .padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Text(aspectLabelsTop[aspectIndex], color = Color.White, fontSize = 12.sp)
        }
    }

    IconButton(
        onClick = { if (isPlaying) mediaPlayer.pause() else mediaPlayer.play() },
        modifier = Modifier
            .align(Alignment.Center)
            .size(72.dp)
            .focusRequester(playFocusRequester)
            .tvFocusable(cornerRadius = 36.dp, borderWidth = 3.dp, scaleOnFocus = 1.06f)
            .background(Color.Black.copy(alpha = 0.5f), CircleShape)
    ) {
        Icon(
            if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = null, tint = Color.White,
            modifier = Modifier.size(48.dp)
        )
    }

    Column(
        Modifier.fillMaxWidth().align(Alignment.BottomCenter)
            .background(Color.Black.copy(alpha = 0.68f))
            .padding(bottom = overscanPad, start = overscanPad, end = overscanPad)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        val displayPosMs = if (isScrubbing && duration > 0) (scrubFraction * duration).toLong() else position
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(displayPosMs), color = Color.White, fontSize = 11.sp)
            Slider(
                value = if (isScrubbing) scrubFraction else if (duration > 0) position.toFloat() / duration.toFloat() else 0f,
                onValueChange = { v ->
                    isScrubbing = true
                    scrubFraction = v
                },
                onValueChangeFinished = {
                    if (duration > 0) mediaPlayer.time = (scrubFraction * duration).toLong()
                    isScrubbing = false
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .focusProperties { canFocus = !isTv },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                )
            )
            Text(formatTime(duration), color = Color.White, fontSize = 11.sp)
        }
        val curIdxInList = seriesList.indexOfFirst { it.id == currentIdx }
        val showPrev = seriesList.size > 1 && curIdxInList > 0
        val showNext = seriesList.size > 1 && curIdxInList >= 0 && curIdxInList < seriesList.size - 1
        val showIntroSkip = isTv && seriesList.size > 1 && position < 360_000L && duration > 120_000L
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp).focusGroup(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showPrev) {
                IconButton(onClick = onPrevSeries, modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.06f)) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Предыдущая", tint = Color.White)
                }
            }
            IconButton(onClick = { mediaPlayer.time = (mediaPlayer.time - 10000).coerceAtLeast(0) }, modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.06f)) {
                Icon(Icons.Filled.Replay10, contentDescription = "-10с", tint = Color.White)
            }
            if (showIntroSkip) {
                TextButton(
                    onClick = {
                        val target = (mediaPlayer.time + 85_000L).coerceAtMost(duration - 5000L)
                        mediaPlayer.time = target
                    },
                    modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.05f),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text("+85с Заставка", color = Color(0xFF00D4FF), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
            if (audioTracksCount > 1) {
                IconButton(onClick = onOpenAudio, modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.06f)) {
                    Icon(Icons.Filled.Audiotrack, contentDescription = "Аудио", tint = Color.White)
                }
            }
            if (subTracksCount > 0) {
                IconButton(onClick = onOpenSubs, modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.06f)) {
                    Icon(Icons.Filled.Subtitles, contentDescription = "Субтитры", tint = Color.White)
                }
            }
            IconButton(onClick = onOpenSeries, modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.06f)) {
                Icon(Icons.Filled.VideoLibrary, contentDescription = "Серии", tint = Color.White)
            }
            IconButton(onClick = { mediaPlayer.time = mediaPlayer.time + 10000 }, modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.06f)) {
                Icon(Icons.Filled.Forward10, contentDescription = "+10с", tint = Color.White)
            }
            if (showNext) {
                IconButton(onClick = onNextSeries, modifier = Modifier.tvFocusable(cornerRadius = 10.dp, borderWidth = 2.dp, scaleOnFocus = 1.06f)) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Следующая", tint = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun PlayerLockedOverlay(
    context: Context,
    activity: Activity?,
    lockIconPulse: Boolean,
    onLockPulseChange: (Boolean) -> Unit,
    onUnlock: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onLockPulseChange(true) },
                    onLongPress = {
                        onUnlock()
                        onLockPulseChange(false)
                        vibrateShort(context)
                        TouchBlockerService.stop(context)
                        try {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            android.util.Log.d("JecWeb", "orientation UNSPECIFIED")
                        } catch (_: Exception) {}
                        android.util.Log.d("JecWeb", "UI lock OFF")
                    }
                )
            }
    ) {
        if (lockIconPulse) {
            Text(
                "🔒",
                fontSize = 24.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 80.dp, start = 16.dp)
            )
            LaunchedEffect(lockIconPulse) {
                delay(1500)
                onLockPulseChange(false)
            }
        }
    }
}

@Composable
internal fun BoxScope.SleepTimerBadges(
    firstFrameReady: Boolean,
    sleepTimerEndMs: Long,
    sleepTimerRemaining: Long,
    controlsVisible: Boolean,
    lockIconPulse: Boolean
) {
    if (firstFrameReady && sleepTimerEndMs > 0L && sleepTimerRemaining in 1L..60000L) {
        val mm = (sleepTimerRemaining / 60000L).toInt()
        val ss = ((sleepTimerRemaining / 1000L) % 60L).toInt()
        Text(
            "🌙 %d:%02d".format(mm, ss),
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 80.dp)
                .background(Color.Black.copy(alpha = 0.85f))
                .padding(horizontal = 24.dp, vertical = 12.dp)
        )
    }
    if (firstFrameReady && sleepTimerEndMs > 0L && sleepTimerRemaining > 60000L && (controlsVisible || lockIconPulse)) {
        val mm = (sleepTimerRemaining / 60000L).toInt()
        val ss = ((sleepTimerRemaining / 1000L) % 60L).toInt()
        Text(
            "🌙 %d:%02d".format(mm, ss),
            color = Color.White.copy(alpha = 0.6f),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 120.dp, end = 16.dp)
                .background(Color.Black.copy(alpha = 0.4f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun RestrictedSettingsDialog(
    context: Context,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🔐 Разрешить Accessibility") },
        text = {
            Text(
                "На Android 13+ нужно разрешить ограниченные настройки:\n\n" +
                    "1. Открыть настройки приложения\n" +
                    "2. Меню ⋮ (справа сверху) → «Разрешить ограниченные настройки»\n" +
                    "3. Настройки → Специальные возможности → JecWeb Go → включить\n\n" +
                    "Без этого TouchBlocker не сможет блокировать системные свайпы."
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                try {
                    val i = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + context.packageName)
                    )
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(i)
                } catch (_: Exception) {}
            }) { Text("Настройки приложения") }
        },
        dismissButton = {
            TextButton(onClick = {
                onDismiss()
                try {
                    val i = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(i)
                } catch (_: Exception) {}
            }) { Text("Accessibility") }
        }
    )
}
