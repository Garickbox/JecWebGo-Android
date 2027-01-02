package com.garickbox.jecwebgo.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.garickbox.jecwebgo.data.store.SUB_PREF_OFF
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

@Composable
internal fun PlayerSheet(
    title: String,
    onDismiss: () -> Unit,
    scrollable: Boolean = true,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
        DisposableEffect(Unit) {
            dialogWindowProvider?.window?.let { w ->
                val wic = WindowCompat.getInsetsController(w, w.decorView)
                wic.hide(WindowInsetsCompat.Type.systemBars())
                wic.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            onDispose { }
        }
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .pointerInput(Unit) { detectTapGestures { onDismiss() } },
            contentAlignment = Alignment.Center
        ) {
            Card(
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .heightIn(max = 560.dp)
                    .pointerInput(Unit) { detectTapGestures { /* consume touch inside dialog without stealing D-pad focus */ } },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF2B3242)),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF151923),
                    contentColor = Color.White
                )
            ) {
                val bodyMod = if (scrollable) {
                    Modifier.padding(16.dp).verticalScroll(rememberScrollState())
                } else {
                    Modifier.padding(16.dp)
                }
                Column(bodyMod) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        // Фокусируемое закрытие для пульта из 5 кнопок (без Back)
                        TextButton(onClick = onDismiss) { Text("✕ Закрыть") }
                    }
                    Spacer(Modifier.height(10.dp))
                    content()
                }
            }
        }
    }
}

internal fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun isRussianTrack(name: String): Boolean {
    val n = name.lowercase()
    return n.contains("rus") || n.contains("рус") || n.contains("russian")
        || n.contains("[ru]") || n.contains("(ru)") || n.contains("ru ")
        || n.startsWith("ru") || n.contains("ru-") || n.contains("ru_")
        || n.contains("дуб") || n.contains("mvo") || n.contains("avo")
        || n.contains("мво") || n.contains("многоголос")
}

internal fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

internal fun vibrateShort(ctx: Context) {
    try {
        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION") v.vibrate(30)
        }
    } catch (_: Exception) {}
}

internal fun applyVlcAspectRatio(mediaPlayer: MediaPlayer, vlcView: VLCVideoLayout, aspect: String?) {
    try {
        if (vlcView.width > 0 && vlcView.height > 0) {
            mediaPlayer.vlcVout.setWindowSize(vlcView.width, vlcView.height)
        }
        mediaPlayer.aspectRatio = aspect
    } catch (e: Exception) {
        android.util.Log.e("JecWeb", "aspect fail: ${e.message}")
    }
}

internal fun matchAudioTrackByPref(tracks: List<Pair<Int, String>>, pref: String): Pair<Int, String>? {
    if (pref.isBlank() || tracks.isEmpty()) return null
    tracks.firstOrNull { it.second.equals(pref, ignoreCase = true) }?.let { return it }
    val pLower = pref.lowercase()
    val tokens = pLower.split(Regex("[^\\p{L}\\p{Nd}]+")).filter { it.length >= 3 }
    return tracks.firstOrNull { (_, name) ->
        val nLower = name.lowercase()
        nLower.contains(pLower) || pLower.contains(nLower) || tokens.any { tok -> nLower.contains(tok) }
    }
}

internal fun matchSubtitleTrackByPref(tracks: List<Pair<Int, String>>, pref: String): Pair<Int, String>? {
    if (pref.isBlank() || pref == SUB_PREF_OFF || tracks.isEmpty()) return null
    matchAudioTrackByPref(tracks, pref)?.let { return it }
    if (isRussianTrack(pref)) {
        tracks.firstOrNull { (_, name) -> isRussianTrack(name) }?.let { return it }
    }
    return null
}

@Composable
internal fun PlayerAudioFocusEffect(
    context: Context,
    mediaPlayer: MediaPlayer,
    isPlayingProvider: () -> Boolean
) {
    DisposableEffect(Unit) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        var resumeOnGain = false
        var duckSavedVol: Int? = null
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    runCatching { mediaPlayer.pause() }
                    resumeOnGain = false
                    android.util.Log.d("JecWeb", "AudioFocus LOSS -> pause (no resume)")
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    resumeOnGain = runCatching { mediaPlayer.isPlaying }.getOrDefault(isPlayingProvider())
                    runCatching { mediaPlayer.pause() }
                    android.util.Log.d("JecWeb", "AudioFocus LOSS_TRANSIENT -> pause, resume=$resumeOnGain")
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    duckSavedVol?.let { prev ->
                        runCatching { mediaPlayer.volume = prev }
                        duckSavedVol = null
                        android.util.Log.d("JecWeb", "AudioFocus GAIN -> restore vol $prev")
                    }
                    if (resumeOnGain) {
                        runCatching { mediaPlayer.play() }
                        android.util.Log.d("JecWeb", "AudioFocus GAIN -> play")
                    }
                    resumeOnGain = false
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    if (duckSavedVol == null) {
                        duckSavedVol = runCatching { mediaPlayer.volume }.getOrNull()
                    }
                    runCatching { mediaPlayer.volume = 30 }
                    android.util.Log.d("JecWeb", "AudioFocus DUCK -> vol 30 (saved=$duckSavedVol)")
                }
            }
        }
        val req = if (Build.VERSION.SDK_INT >= 26) {
            AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build()
            ).setOnAudioFocusChangeListener(listener).build()
        } else null
        if (Build.VERSION.SDK_INT >= 26) {
            am.requestAudioFocus(req!!)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        android.util.Log.d("JecWeb", "AudioFocus requested")
        onDispose {
            if (Build.VERSION.SDK_INT >= 26) am.abandonAudioFocusRequest(req!!)
            else @Suppress("DEPRECATION") am.abandonAudioFocus(listener)
            android.util.Log.d("JecWeb", "AudioFocus abandoned")
        }
    }
}
