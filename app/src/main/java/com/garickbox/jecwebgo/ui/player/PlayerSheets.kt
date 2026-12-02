package com.garickbox.jecwebgo.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.domain.TorrentFile
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

@Composable
internal fun AudioTrackSheet(
    audioTracks: List<Pair<Int, String>>,
    mediaPlayer: MediaPlayer,
    onSelected: () -> Unit,
    onDismiss: () -> Unit
) {
    PlayerSheet(title = "Аудиодорожка", onDismiss = onDismiss) {
        audioTracks.forEach { (id, name) ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    mediaPlayer.audioTrack = id
                    onSelected()
                    onDismiss()
                }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = mediaPlayer.audioTrack == id,
                    onClick = { mediaPlayer.audioTrack = id; onSelected(); onDismiss() }
                )
                Text(name, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
internal fun SubtitleTrackSheet(
    subTracks: List<Pair<Int, String>>,
    spuTextScale: Float,
    mediaPlayer: MediaPlayer,
    onSelected: () -> Unit,
    onScaleChange: (Float) -> Unit,
    onScaleCommitted: () -> Unit,
    onDismiss: () -> Unit
) {
    PlayerSheet(title = "Субтитры", onDismiss = onDismiss) {
        Row(
            Modifier.fillMaxWidth().clickable {
                mediaPlayer.spuTrack = -1
                onSelected()
                onDismiss()
            }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = mediaPlayer.spuTrack == -1,
                onClick = { mediaPlayer.spuTrack = -1; onSelected(); onDismiss() }
            )
            Text("Выключены", modifier = Modifier.padding(start = 8.dp))
        }
        subTracks.forEach { (id, name) ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    mediaPlayer.spuTrack = id
                    onSelected()
                    onDismiss()
                }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = mediaPlayer.spuTrack == id,
                    onClick = { mediaPlayer.spuTrack = id; onSelected(); onDismiss() }
                )
                Text(name, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Text(
            "Размер субтитров: ${(spuTextScale * 100).toInt()}%",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = spuTextScale,
            onValueChange = onScaleChange,
            onValueChangeFinished = onScaleCommitted,
            valueRange = 0.5f..2.0f,
            modifier = Modifier.fillMaxWidth()
        )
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
    PlayerSheet(title = "🌙 Таймер сна", onDismiss = onDismiss) {
        val canEnd = duration > position && duration > 0L
        var minutes by remember {
            mutableIntStateOf(if (sleepTimerMinutes > 0) sleepTimerMinutes else 30)
        }
        var toEnd by remember { mutableStateOf(stopAtFileEnd && canEnd) }
        fun fmtMin(m: Int): String = if (m >= 60) {
            val h = m / 60; val r = m % 60
            if (r == 0) "${h}ч" else "${h}ч ${r}м"
        } else "${m}м"
        Text(
            if (toEnd) "До конца (${formatTime(duration - position)})" else fmtMin(minutes),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        Spacer(Modifier.height(8.dp))
        Slider(
            value = minutes.toFloat(),
            onValueChange = { minutes = it.toInt().coerceIn(1, 180); toEnd = false },
            valueRange = 1f..180f,
            enabled = !toEnd,
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(1, 30, 60, 90, 120, 180).forEach { m ->
                Text(fmtMin(m), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (canEnd) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clickable { toEnd = !toEnd }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = toEnd, onCheckedChange = { toEnd = it })
                Spacer(Modifier.width(8.dp))
                Text("До конца файла (${formatTime(duration - position)})")
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onStartSleepTimer(0, false); onDismiss() },
                modifier = Modifier.weight(1f)
            ) { Text("Выключить") }
            Button(
                onClick = {
                    if (toEnd) onStartSleepTimer(-1, true) else onStartSleepTimer(minutes, false)
                    onDismiss()
                },
                modifier = Modifier.weight(1f)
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
    PlayerSheet(title = "Скорость", onDismiss = onDismiss) {
        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 3.0f).forEach { r ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    onRateSelected(r)
                    runCatching { mediaPlayer.rate = r }
                    onDismiss()
                    android.util.Log.d("JecWeb", "VLC rate menu -> ${r}x")
                }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = playbackRate == r,
                    onClick = { onRateSelected(r); runCatching { mediaPlayer.rate = r }; onDismiss() }
                )
                Text("${r}x", modifier = Modifier.padding(start = 8.dp))
            }
        }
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
    val labels = listOf("Auto", "16:9", "4:3", "1:1", "21:9")
    PlayerSheet(title = "Соотношение сторон", onDismiss = onDismiss) {
        labels.forEachIndexed { idx, label ->
            val apply: () -> Unit = {
                onAspectSelected(idx)
                val newAspect = if (idx == 0) null else label
                applyVlcAspectRatio(mediaPlayer, vlcView, newAspect)
                android.util.Log.d("JecWeb", "VLC aspect menu -> $label")
                onDismiss()
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = apply).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = aspectIndex == idx, onClick = apply)
                Text(label, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
internal fun SeriesPickerSheet(
    loadingSeries: Boolean,
    seriesList: List<TorrentFile>,
    currentIdx: Int,
    onSelectSeries: (TorrentFile) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerSheet(title = "Выбор серии", onDismiss = onDismiss) {
        if (loadingSeries) {
            Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (seriesList.isEmpty()) {
            Text("Файлы не найдены", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                itemsIndexed(seriesList, key = { idx, f -> "ser_${f.id}_$idx" }) { _, f ->
                    val isCurrent = f.id == currentIdx
                    val fName = f.path.substringAfterLast("/")
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            onDismiss()
                            if (!isCurrent) onSelectSeries(f)
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isCurrent) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary)
                        } else {
                            Spacer(Modifier.width(24.dp))
                        }
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(fName,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal)
                            Text("${(f.length / 1024 / 1024)} MB",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
