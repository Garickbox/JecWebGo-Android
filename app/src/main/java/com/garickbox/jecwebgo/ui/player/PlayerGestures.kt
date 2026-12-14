package com.garickbox.jecwebgo.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.admin.TouchBlockerService
import com.garickbox.jecwebgo.data.store.SettingsStore
import com.garickbox.jecwebgo.ui.common.TvSupport
import com.garickbox.jecwebgo.util.toast
import org.videolan.libvlc.MediaPlayer
import kotlin.math.abs

@Composable
internal fun PlayerGestureLayer(
    context: Context,
    activity: Activity?,
    mediaPlayer: MediaPlayer,
    duration: Long,
    isPlaying: Boolean,
    controlsVisible: Boolean,
    onControlsVisibleChange: (Boolean) -> Unit,
    uiLocked: Boolean,
    onLockEnabled: () -> Unit,
    onShowRestrictedDialog: () -> Unit,
    onGestureHintChange: (visible: Boolean, hint: String) -> Unit
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val actForGest = remember(context) { context.findActivity() }

    var dragMode by remember { mutableIntStateOf(0) }
    var seekTarget by remember { mutableLongStateOf(0L) }
    var dragStartTimeMs by remember { mutableLongStateOf(0L) }
    var dragStartVolume by remember { mutableIntStateOf(0) }
    var dragStartBrightness by remember { mutableFloatStateOf(0.5f) }
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragStartY by remember { mutableFloatStateOf(0f) }

    val curIsPlaying by rememberUpdatedState(isPlaying)
    val curControlsVisible by rememberUpdatedState(controlsVisible)
    val curUiLocked by rememberUpdatedState(uiLocked)
    val curDuration by rememberUpdatedState(duration)
    val curScreenWidthPx by rememberUpdatedState(screenWidthPx)

    val isTv = remember(context) {
        val st = runCatching { SettingsStore.load(context) }.getOrNull()
        TvSupport.isTvUi(context, st)
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onControlsVisibleChange(!curControlsVisible) },
                    onDoubleTap = {
                        if (curIsPlaying) mediaPlayer.pause() else mediaPlayer.play()
                    },
                    onLongPress = {
                        if (!isTv && !curUiLocked) {
                            // UI-лок — всегда по долгому тапу. TouchBlocker (accessibility)
                            // лишь добавляет перехват системных жестов, когда выдан.
                            onLockEnabled()
                            vibrateShort(context)
                            try {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
                                android.util.Log.d("JecWeb", "orientation LOCKED")
                            } catch (_: Exception) {}
                            android.util.Log.d("JecWeb", "UI lock ON")
                            if (TouchBlockerService.isEnabled(context)) {
                                TouchBlockerService.start(context)
                                context.toast("🔒 Блокировка активна")
                                android.util.Log.d("JecWeb", "TouchBlocker started")
                            } else {
                                // Нет accessibility-разрешения: UI уже залочен, объясняем
                                // про «ограниченные настройки» (диалог один раз — см. PlayerScreen)
                                onShowRestrictedDialog()
                                android.util.Log.d("JecWeb", "TouchBlocker not enabled -> restricted dialog (UI locked anyway)")
                            }
                        }
                    }
                )
            }
            .then(
                if (isTv) Modifier
                else Modifier.pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            dragStartX = offset.x
                            dragStartY = offset.y
                            dragMode = 0
                            dragStartTimeMs = mediaPlayer.time
                            seekTarget = mediaPlayer.time
                            dragStartVolume = mediaPlayer.volume
                            dragStartBrightness = actForGest?.window?.attributes?.screenBrightness ?: -1f
                            if (dragStartBrightness < 0f) dragStartBrightness = 0.5f
                            onGestureHintChange(true, "")
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val totalDx = change.position.x - dragStartX
                            val totalDy = change.position.y - dragStartY
                            if (dragMode == 0) {
                                dragMode = if (abs(totalDx) > abs(totalDy)) 1
                                else if (dragStartX < curScreenWidthPx / 2) 3
                                else 2
                            }
                            when (dragMode) {
                                1 -> {
                                    val dur = curDuration
                                    val deltaMs = (totalDx / 200f * 10000f).toLong()
                                    seekTarget = (dragStartTimeMs + deltaMs).coerceIn(0, dur.coerceAtLeast(0L))
                                    onGestureHintChange(true, "${formatTime(seekTarget)} / ${formatTime(dur)}")
                                }
                                2 -> {
                                    val delta = (totalDy / 600f * 200).toInt()
                                    val newVol = (dragStartVolume - delta).coerceIn(0, 200)
                                    mediaPlayer.volume = newVol
                                    onGestureHintChange(true, "🔊 $newVol%")
                                }
                                3 -> {
                                    val delta = -totalDy / 800f
                                    val newBr = (dragStartBrightness + delta).coerceIn(0.05f, 1.0f)
                                    actForGest?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = newBr
                                        w.attributes = lp
                                    }
                                    onGestureHintChange(true, "☀ ${(newBr * 100).toInt()}%")
                                }
                            }
                        },
                        onDragEnd = {
                            if (dragMode == 1 && curDuration > 0) {
                                mediaPlayer.time = seekTarget
                                android.util.Log.d("JecWeb", "seek -> $seekTarget")
                            }
                            dragMode = 0
                            onGestureHintChange(false, "")
                        },
                        onDragCancel = {
                            dragMode = 0
                            onGestureHintChange(false, "")
                        }
                    )
                }
            )
    )
}

@Composable
internal fun GestureHintOverlay(visible: Boolean, hint: String) {
    if (visible && hint.isNotBlank()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                hint,
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(horizontal = 24.dp, vertical = 12.dp)
            )
        }
    }
}
