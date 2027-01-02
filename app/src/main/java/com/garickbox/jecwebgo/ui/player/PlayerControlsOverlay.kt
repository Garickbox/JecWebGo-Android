package com.garickbox.jecwebgo.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.admin.TouchBlockerService
import com.garickbox.jecwebgo.domain.TorrentFile
import com.garickbox.jecwebgo.ui.common.TvCinema
import com.garickbox.jecwebgo.ui.common.tvClickable
import com.garickbox.jecwebgo.ui.common.tvFocusable
import kotlinx.coroutines.delay
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// Poster-wall: scrims облегчены — контент важнее затемнения, виньетка только у краёв
private val TopOsdScrim = Brush.verticalGradient(
    0.0f to Color(0xA607080D),
    0.55f to Color(0x4707080D),
    1.0f to Color.Transparent
)
private val BottomOsdScrim = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.4f to Color(0x4007080D),
    1.0f to Color(0xA607080D)
)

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
    stopAtFileEnd: Boolean = false,
    audioTracksCount: Int,
    subTracksCount: Int,
    seriesList: List<TorrentFile>,
    currentIdx: Int,
    mediaPlayer: MediaPlayer,
    vlcView: VLCVideoLayout,
    isTv: Boolean = false,
    overscanPad: Dp = 0.dp,
    showSeriesButton: Boolean = true,
    onScrubActivity: () -> Unit = {},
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
    var seekFocused by remember { mutableStateOf(false) }
    var pendingSeekMs by remember { mutableStateOf<Long?>(null) }
    var lastScrubKeyMs by remember { mutableLongStateOf(0L) }
    var scrubStreak by remember { mutableIntStateOf(0) }
    var scrubDir by remember { mutableIntStateOf(0) }
    val playFocusRequester = remember { FocusRequester() }
    var clockNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val clockFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(seekFocused) {
        if (!seekFocused) {
            pendingSeekMs = null
            scrubStreak = 0
            scrubDir = 0
        }
    }

    BackHandler(enabled = isTv && pendingSeekMs != null) {
        pendingSeekMs = null
        scrubStreak = 0
        scrubDir = 0
        onScrubActivity()
    }

    LaunchedEffect(isTv) {
        if (isTv) {
            for (attempt in 0 until 4) {
                delay(if (attempt == 0) 50L else 50L)
                if (runCatching { playFocusRequester.requestFocus(); true }.getOrDefault(false)) break
            }
            while (true) {
                clockNowMs = System.currentTimeMillis()
                delay(15_000L)
            }
        }
    }

    // Единая колонка на весь экран: шапка сверху, капсула перемотки снизу.
    // (align внутри AnimatedVisibility ненадёжен — раскладка только через Column+weight)
    Column(Modifier.fillMaxSize()) {
    // Мягкий верхний scrim + минималистичная шапка
    Box(
        Modifier
            .fillMaxWidth()
            .background(TopOsdScrim)
            .padding(top = overscanPad, start = overscanPad, end = overscanPad)
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 19.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.06f)
                    .clip(CircleShape)
                    .background(Color(0xB8121520))
                    .tvClickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White, modifier = Modifier.size(18.dp))
            }

            Column(Modifier.weight(1f)) {
                Text(
                    text = currentTitle,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isTv) {
                    val nowStr = clockFmt.format(Date(clockNowMs))
                    val endsLabel = if (duration > position && duration > 0L) {
                        val remMs = ((duration - position).coerceAtLeast(0L) / playbackRate.coerceAtLeast(0.5f)).toLong()
                        " · закончится в ${clockFmt.format(Date(clockNowMs + remMs))}"
                    } else ""
                    Text(
                        text = "$nowStr$endsLabel",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Быстрые пилюли справа: Скорость, Таймер сна, Соотношение сторон
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 17.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.04f)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Color(0xB8121520))
                    .combinedClickable(
                        onClick = {
                            onScrubActivity()
                            val nextRate = when (playbackRate) {
                                1.0f -> 1.25f
                                1.25f -> 1.5f
                                1.5f -> 2.0f
                                2.0f -> 0.75f
                                else -> 1.0f
                            }
                            onPlaybackRateChange(nextRate)
                            mediaPlayer.rate = nextRate
                        },
                        onLongClick = { onOpenSpeedMenu() }
                    )
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("${playbackRate}x", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            SleepTimerPill(
                sleepTimerEndMs = sleepTimerEndMs,
                stopAtFileEnd = stopAtFileEnd,
                onClick = onOpenSleepMenu
            )

            val aspectLabelsTop = listOf("Auto", "16:9", "4:3", "1:1", "21:9")
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 17.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.04f)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Color(0xB8121520))
                    .combinedClickable(
                        onClick = {
                            onScrubActivity()
                            val nextIdx = (aspectIndex + 1) % aspectLabelsTop.size
                            onAspectIndexChange(nextIdx)
                            val newAspect = if (nextIdx == 0) null else aspectLabelsTop[nextIdx]
                            applyVlcAspectRatio(mediaPlayer, vlcView, newAspect)
                        },
                        onLongClick = { onOpenAspectMenu() }
                    )
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(aspectLabelsTop[aspectIndex], color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    // Чистый кадр в центре: лёгкий индикатор только при паузе
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
    if (!isPlaying) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xA60E111B)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "Пауза", tint = Color.White, modifier = Modifier.size(38.dp))
        }
    }
    }

    // Мягкий нижний scrim + парящая стеклянная капсула ALPAC (.panel)
    Column(
        Modifier
            .fillMaxWidth()
            .background(BottomOsdScrim)
            .padding(
                bottom = overscanPad + 14.dp,
                start = overscanPad + if (isTv) 24.dp else 10.dp,
                end = overscanPad + if (isTv) 24.dp else 10.dp,
                top = 20.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val activePreviewMs = pendingSeekMs
        if (isTv && activePreviewMs != null) {
            val deltaMs = activePreviewMs - position
            val sign = if (deltaMs >= 0L) "+" else "-"
            val deltaStr = "$sign${formatTime(abs(deltaMs))}"
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xEB141826),
                border = BorderStroke(1.dp, TvCinema.Gold.copy(alpha = 0.7f))
            ) {
                Text(
                    text = "Перемотка: ${formatTime(activePreviewMs)} ($deltaStr) · OK — перейти · Назад — отмена",
                    color = TvCinema.Gold,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = TvCinema.PanelGlass,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.11f))
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isTv) 20.dp else 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val displayPosMs = when {
                    isScrubbing && duration > 0L -> (scrubFraction * duration).toLong()
                    activePreviewMs != null -> activePreviewMs
                    else -> position
                }
                val realFrac = if (duration > 0L) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
                val progressFrac = when {
                    isScrubbing -> scrubFraction.coerceIn(0f, 1f)
                    activePreviewMs != null && duration > 0L -> (activePreviewMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    else -> realFrac
                }

                // Строка таймлайна
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = formatTime(displayPosMs),
                        color = if (activePreviewMs != null) TvCinema.Gold else Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (isTv) {
                        val barHeight by animateDpAsState(
                            targetValue = if (seekFocused) 9.dp else 5.dp,
                            animationSpec = tween(120),
                            label = "seekHeight"
                        )
                        val knobSize by animateDpAsState(
                            targetValue = if (seekFocused) 18.dp else 12.dp,
                            animationSpec = tween(120),
                            label = "knobSize"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .onFocusChanged { st -> seekFocused = st.hasFocus }
                                .tvFocusable(
                                    focusedBorderColor = if (activePreviewMs != null) TvCinema.Gold else Color.White,
                                    cornerRadius = 16.dp,
                                    borderWidth = 2.5.dp,
                                    scaleOnFocus = 1.0f
                                )
                                .padding(horizontal = 10.dp)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type != KeyEventType.KeyDown || duration <= 0L) return@onPreviewKeyEvent false
                                    when (ev.key) {
                                        Key.DirectionLeft, Key.DirectionRight -> {
                                            val dir = if (ev.key == Key.DirectionLeft) -1 else 1
                                            val now = System.currentTimeMillis()
                                            if (dir != scrubDir || now - lastScrubKeyMs > 650L) {
                                                scrubDir = dir
                                                scrubStreak = 1
                                            } else {
                                                scrubStreak++
                                            }
                                            lastScrubKeyMs = now
                                            val stepMs = when {
                                                scrubStreak >= 10 -> maxOf(120_000L, duration / 35L)
                                                scrubStreak >= 6 -> 60_000L
                                                scrubStreak >= 3 -> 30_000L
                                                else -> 15_000L
                                            }
                                            val base = pendingSeekMs ?: position.coerceAtLeast(0L)
                                            val maxTarget = (duration - 2_000L).coerceAtLeast(0L)
                                            pendingSeekMs = (base + dir * stepMs).coerceIn(0L, maxTarget)
                                            onScrubActivity()
                                            true
                                        }
                                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                            val target = pendingSeekMs
                                            if (target != null) {
                                                pendingSeekMs = null
                                                scrubStreak = 0
                                                scrubDir = 0
                                                mediaPlayer.time = target
                                                onScrubActivity()
                                            } else {
                                                if (isPlaying) mediaPlayer.pause() else mediaPlayer.play()
                                                onScrubActivity()
                                            }
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .focusable(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color.White.copy(alpha = 0.20f))
                            ) {
                                if (activePreviewMs != null && realFrac > 0.002f) {
                                    Box(
                                        Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(realFrac)
                                            .background(Color.White.copy(alpha = 0.42f))
                                    )
                                }
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(progressFrac)
                                        .background(
                                            if (activePreviewMs != null) {
                                                Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.Gold))
                                            } else {
                                                Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose))
                                            }
                                        )
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (progressFrac > 0.01f) {
                                    Spacer(Modifier.weight(progressFrac.coerceIn(0.01f, 0.99f)))
                                }
                                Box(
                                    Modifier
                                        .size(knobSize)
                                        .clip(CircleShape)
                                        .background(if (activePreviewMs != null) TvCinema.Gold else Color.White)
                                )
                                if (progressFrac < 0.99f) {
                                    Spacer(Modifier.weight((1f - progressFrac).coerceIn(0.01f, 0.99f)))
                                }
                            }
                        }
                    } else {
                        Slider(
                            value = progressFrac,
                            onValueChange = { v ->
                                isScrubbing = true
                                scrubFraction = v
                                onScrubActivity()
                            },
                            onValueChangeFinished = {
                                onScrubActivity()
                                if (duration > 0) mediaPlayer.time = (scrubFraction * duration).toLong()
                                isScrubbing = false
                            },
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = TvCinema.Accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                            )
                        )
                    }

                    val remText = if (duration > displayPosMs && duration > 0L) {
                        "-${formatTime(duration - displayPosMs)}"
                    } else formatTime(duration)
                    Text(
                        text = remText,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Ряд кнопок управления
                val curIdxInList = seriesList.indexOfFirst { it.id == currentIdx }
                val showPrev = seriesList.size > 1 && curIdxInList > 0
                val showNext = seriesList.size > 1 && curIdxInList >= 0 && curIdxInList < seriesList.size - 1

                Row(
                    modifier = Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Левый блок: навигация + Play/Pause
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showPrev) {
                            OsdCircleButton(
                                icon = Icons.Filled.SkipPrevious,
                                desc = "Предыдущая серия",
                                onClick = onPrevSeries
                            )
                        }
                        OsdCircleButton(
                            icon = Icons.Filled.Replay10,
                            desc = "-10с",
                            onClick = {
                                onScrubActivity()
                                mediaPlayer.time = (mediaPlayer.time - 10_000L).coerceAtLeast(0L)
                            }
                        )
                        // Главная кнопка Play/Pause прямо в капсуле
                        Box(
                            modifier = Modifier
                                .height(42.dp)
                                .focusRequester(playFocusRequester)
                                .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 21.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.06f)
                                .clip(RoundedCornerShape(21.dp))
                                .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                                .tvClickable {
                                    onScrubActivity()
                                    if (isPlaying) mediaPlayer.pause() else mediaPlayer.play()
                                }
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Пауза" else "Играть",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        OsdCircleButton(
                            icon = Icons.Filled.Forward10,
                            desc = "+10с",
                            onClick = {
                                onScrubActivity()
                                val maxT = if (duration > 0L) (duration - 1500L).coerceAtLeast(0L) else Long.MAX_VALUE
                                mediaPlayer.time = (mediaPlayer.time + 10_000L).coerceAtMost(maxT)
                            }
                        )
                        if (showNext) {
                            OsdCircleButton(
                                icon = Icons.Filled.SkipNext,
                                desc = "Следующая серия",
                                onClick = onNextSeries
                            )
                        }
                    }

                    // Правый блок: Дорожки и Серии
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (audioTracksCount > 1) {
                            OsdPillButton(icon = Icons.Filled.Audiotrack, label = "Звук", iconOnly = true, onClick = onOpenAudio)
                        }
                        if (subTracksCount > 0) {
                            OsdPillButton(icon = Icons.Filled.Subtitles, label = "Субтитры", iconOnly = true, onClick = onOpenSubs)
                        }
                        if (showSeriesButton) {
                            OsdPillButton(icon = Icons.Filled.VideoLibrary, label = "Серии", iconOnly = true, onClick = onOpenSeries)
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun OsdCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 19.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.06f)
            .clip(CircleShape)
            .background(Color(0x1CFFFFFF))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun OsdPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    iconOnly: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .height(36.dp)
            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 18.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.04f)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x1CFFFFFF))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
        if (!iconOnly) {
            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                        } catch (_: Exception) {}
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
private fun SleepTimerPill(
    sleepTimerEndMs: Long,
    stopAtFileEnd: Boolean,
    onClick: () -> Unit
) {
    var remMs by remember(sleepTimerEndMs) {
        mutableLongStateOf(if (sleepTimerEndMs > 0L) (sleepTimerEndMs - System.currentTimeMillis()).coerceAtLeast(0L) else 0L)
    }
    LaunchedEffect(sleepTimerEndMs) {
        if (sleepTimerEndMs <= 0L) {
            remMs = 0L
            return@LaunchedEffect
        }
        while (true) {
            val left = (sleepTimerEndMs - System.currentTimeMillis()).coerceAtLeast(0L)
            remMs = left
            if (left <= 0L) break
            delay(if (left <= 60_000L) 1_000L else 10_000L)
        }
    }
    val active = sleepTimerEndMs > 0L || stopAtFileEnd
    Box(
        modifier = Modifier
            .height(34.dp)
            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 17.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.04f)
            .clip(RoundedCornerShape(17.dp))
            .background(if (active) TvCinema.AccentSoft else Color(0xB8121520))
            .tvClickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val txt = when {
            sleepTimerEndMs > 0L -> formatSleepRemaining(remMs)
            stopAtFileEnd -> "🌙 конец"
            else -> "🌙"
        }
        Text(txt, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatSleepRemaining(remMs: Long): String {
    val totalSec = (remMs / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return if (totalSec <= 60L) "🌙 %d:%02d".format(m, s) else "🌙 ${m}м"
}

@Composable
internal fun BoxScope.SleepTimerBadges(
    firstFrameReady: Boolean,
    sleepTimerEndMs: Long,
    stopAtFileEnd: Boolean = false,
    controlsVisible: Boolean,
    lockIconPulse: Boolean
) {
    if (!firstFrameReady || (sleepTimerEndMs <= 0L && !stopAtFileEnd)) return
    var remMs by remember(sleepTimerEndMs) {
        mutableLongStateOf(if (sleepTimerEndMs > 0L) (sleepTimerEndMs - System.currentTimeMillis()).coerceAtLeast(0L) else 0L)
    }
    LaunchedEffect(sleepTimerEndMs) {
        if (sleepTimerEndMs <= 0L) {
            remMs = 0L
            return@LaunchedEffect
        }
        while (true) {
            val left = (sleepTimerEndMs - System.currentTimeMillis()).coerceAtLeast(0L)
            remMs = left
            if (left <= 0L) break
            delay(if (left <= 60_000L) 1_000L else 10_000L)
        }
    }
    if (sleepTimerEndMs > 0L && remMs in 1L..60_000L) {
        Text(
            formatSleepRemaining(remMs),
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 72.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(TvCinema.PanelGlass)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        )
    } else if (controlsVisible || lockIconPulse) {
        val label = if (sleepTimerEndMs > 0L) formatSleepRemaining(remMs) else "🌙 конец"
        Text(
            label,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 92.dp, end = 24.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(TvCinema.PanelGlass)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun BoxScope.BufferingChipOverlay(
    visible: Boolean,
    bufferingPct: Int,
    controlsVisible: Boolean,
    overscanPad: Dp
) {
    AnimatedVisibility(
        modifier = Modifier.fillMaxSize(),
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160))
    ) {
        val chipTop by animateDpAsState(
            targetValue = overscanPad + (if (controlsVisible) 66.dp else 18.dp),
            animationSpec = tween(220), label = "bufferChipTop"
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = chipTop,
                    end = overscanPad + 22.dp
                )
                .clip(RoundedCornerShape(12.dp))
                .background(TvCinema.PanelGlass)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = "⏳ Буферизация $bufferingPct%",
                color = TvCinema.Gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun BoxScope.NextUpEpisodeCard(
    visible: Boolean,
    nextEpisode: TorrentFile?,
    duration: Long,
    position: Long,
    controlsVisible: Boolean,
    overscanPad: Dp,
    focusRequester: FocusRequester,
    onWatchNow: (TorrentFile) -> Unit,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(
        modifier = Modifier.fillMaxSize(),
        visible = visible && nextEpisode != null,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(160))
    ) {
        val ep = nextEpisode ?: return@AnimatedVisibility
        val remSec = ((duration - position) / 1000L).coerceAtLeast(1L)
        val nextName = ep.path.substringAfterLast("/")
        val nextUpBottom by animateDpAsState(
            targetValue = (if (controlsVisible) 144.dp else 24.dp) + overscanPad,
            animationSpec = tween(230), label = "nextUpBottom"
        )
        Card(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 18.dp + overscanPad,
                    bottom = nextUpBottom
                )
                .widthIn(max = 370.dp),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, Color(0xFF7C5CFF)),
            colors = CardDefaults.cardColors(containerColor = Color(0xE410131C), contentColor = Color.White)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "Следующая серия через ${remSec}с",
                    color = Color(0xFFF6C453),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    nextName,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onWatchNow(ep) },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .focusRequester(focusRequester)
                            .tvFocusable(cornerRadius = 8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) { Text("▶ Смотреть", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .height(38.dp)
                            .tvFocusable(cornerRadius = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) { Text("Скрыть", fontSize = 12.sp) }
                }
            }
        }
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
                    "3. Настройки → Специальные возможности → JecWeb Go → включить"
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
