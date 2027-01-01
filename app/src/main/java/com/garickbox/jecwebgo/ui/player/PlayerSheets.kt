package com.garickbox.jecwebgo.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.data.store.SUB_PREF_OFF
import com.garickbox.jecwebgo.domain.TorrentFile
import com.garickbox.jecwebgo.ui.common.tvFocusable
import kotlinx.coroutines.delay
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

private val SheetAccent = Color(0xFF7C5CFF)
private val SheetRowBg = Color(0xFF141824)
private val SheetRowSelBg = Color(0xFF28204D)
private val SheetRowShape = RoundedCornerShape(10.dp)

@Composable
private fun SheetOptionRow(
    selected: Boolean,
    label: String,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 10.dp, borderWidth = 2.5.dp)
            .clip(SheetRowShape)
            .background(if (selected) SheetRowSelBg else SheetRowBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = SheetAccent,
                unselectedColor = Color(0xFF9EA6B8)
            )
        )
        Text(
            text = label,
            color = Color.White,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

@Composable
internal fun AudioTrackSheet(
    audioTracks: List<Pair<Int, String>>,
    mediaPlayer: MediaPlayer,
    onSelected: (trackName: String) -> Unit,
    onAudioDelayChange: (Long) -> Unit = {},
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val curAudio = remember { runCatching { mediaPlayer.audioTrack }.getOrDefault(-1) }
    var audioDelayMs by remember { mutableLongStateOf(runCatching { mediaPlayer.getAudioDelay() / 1000L }.getOrDefault(0L)) }
    val targetIdx = remember(audioTracks, curAudio) {
        val found = audioTracks.indexOfFirst { it.first == curAudio }
        if (found >= 0) found else 0
    }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }
    PlayerSheet(title = "Аудиодорожка", onDismiss = onDismiss) {
        if (audioTracks.isEmpty()) {
            Text("Аудиодорожки не найдены", color = Color(0xFF9EA6B8), fontSize = 13.sp)
        } else {
            audioTracks.forEachIndexed { idx, (id, name) ->
                SheetOptionRow(
                    selected = curAudio == id,
                    label = name,
                    focusRequester = if (idx == targetIdx) firstFocus else null,
                    onClick = {
                        mediaPlayer.audioTrack = id
                        onSelected(name)
                        onDismiss()
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Color(0xFF2B3242))
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Синхронизация: ${if (audioDelayMs > 0) "+$audioDelayMs" else "$audioDelayMs"} мс",
                fontSize = 12.sp,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    audioDelayMs = (audioDelayMs - 100L).coerceIn(-5000L, 5000L)
                    runCatching { mediaPlayer.setAudioDelay(audioDelayMs * 1000L) }
                    onAudioDelayChange(audioDelayMs)
                },
                modifier = Modifier.height(34.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) { Text("−100мс", color = Color.White, fontSize = 11.sp) }
            OutlinedButton(
                onClick = {
                    audioDelayMs = 0L
                    runCatching { mediaPlayer.setAudioDelay(0L) }
                    onAudioDelayChange(0L)
                },
                modifier = Modifier.height(34.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) { Text("0", color = SheetAccent, fontSize = 11.sp) }
            OutlinedButton(
                onClick = {
                    audioDelayMs = (audioDelayMs + 100L).coerceIn(-5000L, 5000L)
                    runCatching { mediaPlayer.setAudioDelay(audioDelayMs * 1000L) }
                    onAudioDelayChange(audioDelayMs)
                },
                modifier = Modifier.height(34.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) { Text("+100мс", color = Color.White, fontSize = 11.sp) }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (audioTracks.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier)
                .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
        ) { Text("Закрыть", color = Color.White) }
    }
}

@Composable
internal fun SubtitleTrackSheet(
    subTracks: List<Pair<Int, String>>,
    spuTextScale: Float,
    mediaPlayer: MediaPlayer,
    onSelected: (String) -> Unit,
    onScaleChange: (Float) -> Unit,
    onScaleCommitted: () -> Unit,
    onSpuDelayChange: (Long) -> Unit = {},
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val curSpu = remember { runCatching { mediaPlayer.spuTrack }.getOrDefault(-1) }
    var spuDelayMs by remember { mutableLongStateOf(runCatching { mediaPlayer.getSpuDelay() / 1000L }.getOrDefault(0L)) }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }
    PlayerSheet(title = "Субтитры", onDismiss = onDismiss) {
        SheetOptionRow(
            selected = curSpu == -1,
            label = "Выключены",
            focusRequester = if (curSpu == -1 || subTracks.none { it.first == curSpu }) firstFocus else null,
            onClick = {
                mediaPlayer.spuTrack = -1
                onSelected(SUB_PREF_OFF)
                onDismiss()
            }
        )
        subTracks.forEach { (id, name) ->
            SheetOptionRow(
                selected = curSpu == id,
                label = name,
                focusRequester = if (curSpu == id) firstFocus else null,
                onClick = {
                    mediaPlayer.spuTrack = id
                    onSelected(name)
                    onDismiss()
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = Color(0xFF2B3242))
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Размер: ${(spuTextScale * 100).toInt()}%",
                fontSize = 13.sp,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    val next = (spuTextScale - 0.15f).coerceIn(0.5f, 2.0f)
                    onScaleChange(next)
                    onScaleCommitted()
                },
                modifier = Modifier.height(36.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text("−", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    val next = (spuTextScale + 0.15f).coerceIn(0.5f, 2.0f)
                    onScaleChange(next)
                    onScaleCommitted()
                },
                modifier = Modifier.height(36.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
        Slider(
            value = spuTextScale,
            onValueChange = onScaleChange,
            onValueChangeFinished = onScaleCommitted,
            valueRange = 0.5f..2.0f,
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false }
        )
        Row(
            Modifier.fillMaxWidth().focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "Сдвиг: ${if (spuDelayMs > 0) "+$spuDelayMs" else "$spuDelayMs"} мс",
                fontSize = 12.sp,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    spuDelayMs = (spuDelayMs - 100L).coerceIn(-10000L, 10000L)
                    runCatching { mediaPlayer.setSpuDelay(spuDelayMs * 1000L) }
                    onSpuDelayChange(spuDelayMs)
                },
                modifier = Modifier.height(34.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) { Text("−100мс", color = Color.White, fontSize = 11.sp) }
            OutlinedButton(
                onClick = {
                    spuDelayMs = 0L
                    runCatching { mediaPlayer.setSpuDelay(0L) }
                    onSpuDelayChange(0L)
                },
                modifier = Modifier.height(34.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) { Text("0", color = SheetAccent, fontSize = 11.sp) }
            OutlinedButton(
                onClick = {
                    spuDelayMs = (spuDelayMs + 100L).coerceIn(-10000L, 10000L)
                    runCatching { mediaPlayer.setSpuDelay(spuDelayMs * 1000L) }
                    onSpuDelayChange(spuDelayMs)
                },
                modifier = Modifier.height(34.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) { Text("+100мс", color = Color.White, fontSize = 11.sp) }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
        ) { Text("Закрыть", color = Color.White) }
    }
}

@Composable
internal fun SleepTimerSheet(
    duration: Long,
    position: Long,
    sleepTimerMinutes: Int,
    stopAtFileEnd: Boolean,
    onStartSleepTimer: (minutes: Int, toEnd: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val okFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { okFocus.requestFocus() }
    }
    PlayerSheet(title = "🌙 Таймер сна", onDismiss = onDismiss) {
        val canEnd = duration > position && duration > 0L
        var minutes by remember {
            mutableIntStateOf(if (sleepTimerMinutes > 0) sleepTimerMinutes else 30)
        }
        var toEnd by remember { mutableStateOf(stopAtFileEnd && canEnd) }
        fun fmtMin(m: Int): String = when {
            m <= 0 -> "Выкл"
            m >= 60 -> {
                val h = m / 60; val r = m % 60
                if (r == 0) "${h}ч" else "${h}ч ${r}м"
            }
            else -> "${m}м"
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp).focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (toEnd) "До конца (${formatTime(duration - position)})" else fmtMin(minutes),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { minutes = (minutes - 10).coerceIn(1, 180); toEnd = false },
                modifier = Modifier.height(38.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text("-10м", color = Color.White, fontSize = 13.sp) }
            OutlinedButton(
                onClick = { minutes = (minutes + 10).coerceIn(1, 180); toEnd = false },
                modifier = Modifier.height(38.dp).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) { Text("+10м", color = Color.White, fontSize = 13.sp) }
        }
        Slider(
            value = minutes.toFloat(),
            onValueChange = { minutes = it.toInt(); toEnd = false },
            valueRange = 1f..180f,
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false }
        )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0, 15, 30, 45, 60).forEach { preset ->
                val sel = !toEnd && ((preset == 0 && minutes == 0) || (preset > 0 && minutes == preset))
                OutlinedButton(
                    onClick = { minutes = preset; toEnd = false },
                    modifier = Modifier.weight(1f).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (sel) SheetRowSelBg else SheetRowBg,
                        contentColor = if (sel) SheetAccent else Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                ) { Text(if (preset == 0) "Выкл" else "${preset}м", fontSize = 11.sp, maxLines = 1) }
            }
        }
        if (canEnd) {
            SheetOptionRow(
                selected = toEnd,
                label = "До конца серии",
                onClick = { toEnd = !toEnd }
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().focusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sleepTimerMinutes != 0) {
                OutlinedButton(
                    onClick = { onStartSleepTimer(0, false); onDismiss() },
                    modifier = Modifier.weight(1f).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
                ) { Text("Выкл", color = Color.White) }
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f).tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
            ) { Text("Отмена", color = Color.White) }
            Button(
                onClick = {
                    if (toEnd) onStartSleepTimer(-1, true) else onStartSleepTimer(minutes, false)
                    onDismiss()
                },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(okFocus)
                    .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
            ) { Text("Готово") }
        }
    }
}

@Composable
internal fun SpeedMenuSheet(
    playbackRate: Float,
    mediaPlayer: MediaPlayer,
    onRateSelected: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val rates = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }
    val firstFocus = remember { FocusRequester() }
    val targetIdx = remember(playbackRate) {
        val found = rates.indexOfFirst { it == playbackRate }
        if (found >= 0) found else 2
    }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }
    PlayerSheet(title = "Скорость", onDismiss = onDismiss) {
        rates.forEachIndexed { idx, r ->
            SheetOptionRow(
                selected = playbackRate == r,
                label = "${r}x",
                focusRequester = if (idx == targetIdx) firstFocus else null,
                onClick = {
                    onRateSelected(r)
                    runCatching { mediaPlayer.rate = r }
                    onDismiss()
                    android.util.Log.d("JecWeb", "VLC rate menu -> ${r}x")
                }
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
        ) { Text("Закрыть", color = Color.White) }
    }
}

@Composable
internal fun AspectMenuSheet(
    aspectIndex: Int,
    mediaPlayer: MediaPlayer,
    vlcView: VLCVideoLayout,
    onAspectSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val labels = remember { listOf("Auto", "16:9", "4:3", "1:1", "21:9") }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }
    PlayerSheet(title = "Соотношение сторон", onDismiss = onDismiss) {
        labels.forEachIndexed { idx, label ->
            SheetOptionRow(
                selected = aspectIndex == idx,
                label = label,
                focusRequester = if (idx == aspectIndex.coerceIn(0, labels.lastIndex)) firstFocus else null,
                onClick = {
                    onAspectSelected(idx)
                    val newAspect = if (idx == 0) null else label
                    applyVlcAspectRatio(mediaPlayer, vlcView, newAspect)
                    android.util.Log.d("JecWeb", "VLC aspect menu -> $label")
                    onDismiss()
                }
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
        ) { Text("Закрыть", color = Color.White) }
    }
}

@Composable
internal fun SeriesPickerSheet(
    loadingSeries: Boolean,
    seriesList: List<TorrentFile>,
    currentIdx: Int,
    watchedIndices: Set<Int> = emptySet(),
    onSelectSeries: (TorrentFile) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val targetIdx = remember(seriesList, currentIdx) {
        val found = seriesList.indexOfFirst { it.id == currentIdx }
        if (found >= 0) found else 0
    }
    LaunchedEffect(loadingSeries, seriesList.size) {
        if (!loadingSeries) {
            delay(60)
            runCatching { firstFocus.requestFocus() }
        }
    }
    PlayerSheet(title = "Выбор серии", onDismiss = onDismiss, scrollable = false) {
        if (loadingSeries) {
            Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
                CircularProgressIndicator(color = SheetAccent)
            }
        } else if (seriesList.isEmpty()) {
            Text("Файлы не найдены", color = Color(0xFF9EA6B8))
        } else {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                itemsIndexed(seriesList, key = { idx, f -> "ser_${f.id}_$idx" }) { idx, f ->
                    val isCurrent = f.id == currentIdx
                    val isWatched = f.id in watchedIndices
                    val fName = f.path.substringAfterLast("/")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .then(if (idx == targetIdx) Modifier.focusRequester(firstFocus) else Modifier)
                            .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 10.dp, borderWidth = 2.5.dp)
                            .clip(SheetRowShape)
                            .background(if (isCurrent) SheetRowSelBg else SheetRowBg)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onDismiss()
                                if (!isCurrent) onSelectSeries(f)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when {
                            isCurrent -> Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = SheetAccent)
                            isWatched -> Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF7CFFB0))
                            else -> Spacer(Modifier.width(24.dp))
                        }
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text(
                                fName,
                                color = if (isWatched && !isCurrent) Color(0xFFB4BCD0) else Color.White,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val watchedSuffix = if (isWatched && !isCurrent) " · Просмотрено" else ""
                            Text(
                                "${(f.length / 1024 / 1024)} MB$watchedSuffix",
                                fontSize = 11.sp,
                                color = if (isWatched && !isCurrent) Color(0xFF7CFFB0) else Color(0xFF9EA6B8)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!loadingSeries && seriesList.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier)
                .tvFocusable(focusedBorderColor = SheetAccent, cornerRadius = 8.dp)
        ) { Text("Закрыть", color = Color.White) }
    }
}
