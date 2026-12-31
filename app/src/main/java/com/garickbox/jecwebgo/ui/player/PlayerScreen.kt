package com.garickbox.jecwebgo.ui.player

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.app.admin.DevicePolicyManager
import android.view.KeyEvent as AndroidKeyEvent
import android.view.SurfaceView
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.garickbox.jecwebgo.admin.AdminReceiver
import com.garickbox.jecwebgo.admin.TouchBlockerService
import com.garickbox.jecwebgo.data.store.PlayLogEntry
import com.garickbox.jecwebgo.data.store.PlayLogStore
import com.garickbox.jecwebgo.data.store.SUB_PREF_OFF
import com.garickbox.jecwebgo.data.store.SettingsStore
import com.garickbox.jecwebgo.data.store.clampPlaybackSpeed
import com.garickbox.jecwebgo.domain.TorrentFile
import com.garickbox.jecwebgo.domain.TorrentRepository
import com.garickbox.jecwebgo.ui.common.TvCinema
import com.garickbox.jecwebgo.ui.common.TvSupport
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.util.TitleUtil
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.abs

@Composable
fun PlayerScreen(
    url: String,
    title: String,
    hash: String = "",
    currentIndex: Int = 1,
    fileName: String = "",
    poster: String = "",
    description: String = "",
    localKey: String = "",
    magnet: String = "",
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val savedMode = remember { runCatching { SettingsStore.load(ctx).hw_mode }.getOrDefault("full") }
    var effectiveMode by remember { mutableStateOf(savedMode) }
    val cleanMainTitle = remember(title) { TitleUtil.cleanTitle(title) }

    fun fallback() {
        val next = when (effectiveMode) {
            "full" -> "auto"
            "auto" -> "sw"
            else -> null
        }
        if (next != null) {
            ctx.toast("Кодек не поддержан HW, переключаю на ${next.uppercase()}", Toast.LENGTH_LONG)
            effectiveMode = next
        } else {
            ctx.toast("Ошибка воспроизведения", Toast.LENGTH_SHORT)
            onBack()
        }
    }

    key(effectiveMode) {
        PlayerScreenImpl(
            url = url,
            mainTitle = cleanMainTitle,
            hash = hash,
            currentIndex = currentIndex,
            fileName = fileName,
            poster = poster,
            description = description,
            hwMode = effectiveMode,
            localKey = localKey,
            onBack = onBack,
            onError = { fallback() }
        )
    }
}

private val playerLogScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerScreenImpl(
    url: String,
    mainTitle: String,
    hash: String,
    currentIndex: Int,
    fileName: String,
    poster: String,
    description: String,
    hwMode: String,
    localKey: String,
    onBack: () -> Unit,
    onError: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val useTextureView = hwMode == "auto"

    val activity = remember(context) { context.findActivity() }
    val dpm = remember(context) { context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager }
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    DisposableEffect(activity) {
        onDispose {
            try {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } catch (_: Exception) {}
        }
    }
    DisposableEffect(activity) {
        activity?.let {
            val wic = WindowCompat.getInsetsController(it.window, it.window.decorView)
            wic.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            wic.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            activity?.let { act ->
                val wic = WindowCompat.getInsetsController(act.window, act.window.decorView)
                act.window.decorView.postDelayed({
                    try {
                        wic.hide(WindowInsetsCompat.Type.systemBars())
                        wic.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    } catch (_: Exception) {}
                }, 100)
            }
        }
    }

    val isTv = remember(context) {
        val st = runCatching { SettingsStore.load(context) }.getOrNull()
        TvSupport.isTvUi(context, st)
    }
    var controlsVisible by remember { mutableStateOf(!isTv) }
    var keyActivityNonce by remember { mutableIntStateOf(0) }
    var remoteOsdNonce by remember { mutableIntStateOf(0) }
    val isLowRam = remember { TvSupport.isLowRam(context) }
    val overscanPad = remember(isTv) {
        if (isTv) TvSupport.overscanPaddingDp(runCatching { SettingsStore.load(context).tv_overscan_pct }.getOrDefault(0))
        else 0.dp
    }
    val rootFocusRequester = remember { FocusRequester() }
    val nextUpFocusRequester = remember { FocusRequester() }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var seekStreakCount by remember { mutableIntStateOf(0) }
    var seekStreakDir by remember { mutableIntStateOf(0) }
    var lastSeekMs by remember { mutableLongStateOf(0L) }
    var pendingRemoteSeekTarget by remember { mutableStateOf<Long?>(null) }
    var pendingRemoteSeekNonce by remember { mutableIntStateOf(0) }

    val vlcView = remember {
        VLCVideoLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }
    val libVLC = remember(hwMode, isLowRam, isTv) {
        val netCacheMs = when {
            isTv && isLowRam -> 30000
            isTv -> 35000
            isLowRam -> 10000
            else -> 15000
        }
        val args = arrayListOf(
            "--audio-time-stretch",
            "--network-caching=$netCacheMs",
            "--http-reconnect"
        )
        if (hwMode == "sw") {
            args.add("--avcodec-fast")
        }
        LibVLC(context, args)
    }
    val mediaPlayer = remember(libVLC) { MediaPlayer(libVLC) }

    var currentUrl by remember { mutableStateOf(url) }
    var currentTitle by remember { mutableStateOf(mainTitle) }
    var currentIdx by remember { mutableIntStateOf(currentIndex) }
    var currentFileName by remember { mutableStateOf(fileName) }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var backgroundedAt by remember { mutableLongStateOf(0L) }
    var wasPlayingBeforeBackground by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var audioSheet by remember { mutableStateOf(false) }
    var subSheet by remember { mutableStateOf(false) }
    var seriesSheet by remember { mutableStateOf(false) }
    var audioTracks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var subTracks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var seriesList by remember { mutableStateOf<List<TorrentFile>>(emptyList()) }

    suspend fun loadSeriesList(): List<TorrentFile> {
        if (hash.isBlank()) return emptyList()
        return try {
            val files = TorrentRepository.getFiles(hash)
                .filter {
                    val ext = it.path.substringAfterLast(".", "").lowercase()
                    ext in setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "flv", "m4v", "ts", "m2ts")
                }
                .sortedBy { it.path }
            seriesList = files
            files
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "loadSeriesList fail: ${e.message}")
            emptyList()
        }
    }
    var loadingSeries by remember { mutableStateOf(false) }
    var firstFrameReady by remember { mutableStateOf(false) }
    var loadWaitedSec by remember { mutableIntStateOf(0) }
    // URL текущей загрузки: отличаем retry того же стрима от новой загрузки (см. шторку ниже)
    var lastLoadUrl by remember { mutableStateOf("") }
    var bufferingPct by remember { mutableIntStateOf(0) }
    var vlcErrorCount by remember { mutableIntStateOf(0) }
    var playbackRate by remember { mutableFloatStateOf(1.0f) }
    var aspectIndex by remember { mutableIntStateOf(0) }
    var speedMenuSheet by remember { mutableStateOf(false) }
    var aspectMenuSheet by remember { mutableStateOf(false) }
    var spuTextScale by remember { mutableFloatStateOf(1.0f) }
    var localPfd by remember { mutableStateOf<android.os.ParcelFileDescriptor?>(null) }
    var userSelectedAudio by remember { mutableStateOf(false) }
    var userSelectedSubs by remember { mutableStateOf(false) }
    var preferredAudioName by remember { mutableStateOf("") }
    var preferredSubName by remember { mutableStateOf("") }
    var audioDelayPrefMs by remember { mutableLongStateOf(0L) }
    var spuDelayPrefMs by remember { mutableLongStateOf(0L) }
    // Снапшот состояния для scale-reload субтитров: reloadKey++ без смены URL не должен
    // сбрасывать выбранные дорожки, скорость и позицию (выставляются в onScaleCommitted).
    var pendingRestorePos by remember { mutableLongStateOf(0L) }
    var pendingRestoreRate by remember { mutableFloatStateOf(1.0f) }
    var pendingRestoreSpu by remember { mutableIntStateOf(-1) }
    var pendingRestoreAudio by remember { mutableIntStateOf(-1) }
    var pendingRestoreSubs by remember { mutableStateOf(false) }
    var pendingRestoreAudioSel by remember { mutableStateOf(false) }
    var watchedEpisodes by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var dismissedNextForIdx by remember { mutableIntStateOf(-1) }
    var tracksLoadedOnce by remember { mutableStateOf(false) }
    var isSeriesTransition by remember { mutableStateOf(false) }
    var preloadedNextFor by remember { mutableLongStateOf(-1L) }
    var gestureHint by remember { mutableStateOf("") }
    var gestureVisible by remember { mutableStateOf(false) }
    var sleepTimerEndMs by remember { mutableLongStateOf(0L) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var stopAtFileEnd by remember { mutableStateOf(false) }
    var sleepSheet by remember { mutableStateOf(false) }
    var sleepTimerRemaining by remember { mutableLongStateOf(0L) }
    var uiLocked by remember { mutableStateOf(false) }
    var lockIconPulse by remember { mutableStateOf(false) }
    var restrictedSettingsDialog by remember { mutableStateOf(false) }
    val isInPip by PipState.isInPip

    fun savePlaybackPositionNow() {
        val logMagnet = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
        val snapPos = position
        val snapDur = duration
        val snapIdx = currentIdx
        val snapFile = currentFileName
        val snapAudio = preferredAudioName
        val snapSub = preferredSubName
        val snapSpeed = clampPlaybackSpeed(playbackRate)
        val nextWatched = if (snapDur > 0L && snapPos >= (snapDur * 0.88).toLong() && snapIdx > 0) {
            watchedEpisodes + snapIdx
        } else watchedEpisodes
        if (nextWatched !== watchedEpisodes) watchedEpisodes = nextWatched
        if ((hash.isNotBlank() || localKey.isNotBlank()) && snapPos > 30_000L && snapDur > 0L) {
            val appCtx = context.applicationContext
            playerLogScope.launch {
                try {
                    PlayLogStore.add(
                        appCtx,
                        PlayLogEntry(
                            type = "phone",
                            title = mainTitle,
                            magnet = logMagnet,
                            hash = hash,
                            time = System.currentTimeMillis() / 1000,
                            position = snapPos,
                            duration = snapDur,
                            fileIndex = snapIdx,
                            fileName = snapFile,
                            audioPref = snapAudio,
                            subPref = snapSub,
                            playbackSpeed = snapSpeed,
                            watchedIndices = nextWatched.toList()
                        )
                    )
                } catch (_: Exception) {}
            }
        }
    }

    fun exitPlayer() {
        savePlaybackPositionNow()
        onBack()
    }

    // Команды из PiP-окошка (RemoteAction паузы) и при его закрытии (stop)
    val pipCommand by PipState.command.collectAsState()
    LaunchedEffect(pipCommand) {
        when (pipCommand) {
            "toggle" -> {
                if (isPlaying) mediaPlayer.pause() else mediaPlayer.play()
                PipState.command.value = null
            }
            "stop" -> {
                PipState.command.value = null
                exitPlayer()
            }
        }
    }

    BackHandler(enabled = uiLocked) { lockIconPulse = true }

    val nextEpisode = remember(seriesList, currentIdx) {
        if (seriesList.size <= 1) null
        else {
            val idx = seriesList.indexOfFirst { it.id == currentIdx }
            if (idx >= 0) seriesList.getOrNull(idx + 1) else null
        }
    }
    val anySheetOpen = audioSheet || subSheet || seriesSheet || speedMenuSheet || aspectMenuSheet || sleepSheet || restrictedSettingsDialog
    val showNextUp = isTv && firstFrameReady && !uiLocked && !isInPip && !stopAtFileEnd &&
        nextEpisode != null && duration > 90_000L && (duration - position) in 1_000L..25_000L &&
        dismissedNextForIdx != currentIdx

    BackHandler(enabled = isTv && !uiLocked && !controlsVisible && !anySheetOpen && showNextUp) {
        dismissedNextForIdx = currentIdx
    }

    BackHandler(enabled = isTv && !uiLocked && controlsVisible) {
        controlsVisible = false
    }

    BackHandler(enabled = isTv && !uiLocked && !controlsVisible && !anySheetOpen && !showNextUp) {
        val now = System.currentTimeMillis()
        if (!firstFrameReady || now - lastBackPressMs <= 2500L) {
            exitPlayer()
        } else {
            lastBackPressMs = now
            context.toast("Нажмите «Назад» ещё раз для выхода")
        }
    }

    // Телефон: Назад сначала закрывает шиты/панель, только потом выходит из плеера
    BackHandler(enabled = !isTv && !uiLocked) {
        when {
            anySheetOpen -> {
                audioSheet = false; subSheet = false; seriesSheet = false
                speedMenuSheet = false; aspectMenuSheet = false; sleepSheet = false
                restrictedSettingsDialog = false
            }
            controlsVisible -> controlsVisible = false
            else -> exitPlayer()
        }
    }

    LaunchedEffect(pendingRemoteSeekNonce) {
        if (pendingRemoteSeekNonce <= 0) return@LaunchedEffect
        delay(380L)
        val target = pendingRemoteSeekTarget ?: return@LaunchedEffect
        pendingRemoteSeekTarget = null
        mediaPlayer.time = target
        position = target
    }

    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == TouchBlockerService.ACTION_UNLOCK) {
                    uiLocked = false
                    lockIconPulse = false
                    try { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } catch (_: Exception) {}
                    android.util.Log.d("JecWeb", "TouchBlocker unlock broadcast -> uiLocked=false")
                }
            }
        }
        val filter = android.content.IntentFilter(TouchBlockerService.ACTION_UNLOCK)
        try {
            // Own-app broadcast only (TouchBlockerService) -> NOT_EXPORTED;
            // ContextCompat applies the flag on API 33+ and plain registration below.
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (_: Exception) {}
        onDispose { try { context.unregisterReceiver(receiver) } catch (_: Exception) {} }
    }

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
                    resumeOnGain = runCatching { mediaPlayer.isPlaying }.getOrDefault(isPlaying)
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

    DisposableEffect(mediaPlayer, vlcView, useTextureView) {
        mediaPlayer.attachViews(vlcView, null, false, useTextureView)
        if (!useTextureView) {
            vlcView.post {
                for (i in 0 until vlcView.childCount) {
                    (vlcView.getChildAt(i) as? SurfaceView)?.setZOrderMediaOverlay(true)
                }
            }
        }
        val listener = MediaPlayer.EventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Playing -> {
                    isPlaying = true
                    vlcErrorCount = 0
                    bufferingPct = 0
                    PendingPlayer.setPlaying(true)
                    activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    // Скорость переживает паузу: повторно применяем выбранную пользователем
                    if (playbackRate != 1.0f) runCatching { mediaPlayer.rate = playbackRate }
                    android.util.Log.d("JecWeb", "VLC Playing")
                }
                MediaPlayer.Event.Paused -> {
                    isPlaying = false
                    PendingPlayer.setPlaying(false)
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    // Скорость НЕ сбрасываем на паузе: выбранная пользователем скорость —
                    // липкая, применится заново в событии Playing.
                }
                MediaPlayer.Event.Stopped -> {
                    isPlaying = false
                    PendingPlayer.setPlaying(false)
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                MediaPlayer.Event.EndReached -> {
                    android.util.Log.d("JecWeb", "EndReached seriesList=${seriesList.size} curIdx=$currentIdx stopAtFileEnd=$stopAtFileEnd")
                    if (currentIdx > 0) watchedEpisodes = watchedEpisodes + currentIdx
                    if (stopAtFileEnd) {
                        android.util.Log.d("JecWeb", "EndReached: sleep timer stopAtFileEnd -> pause")
                        runCatching { mediaPlayer.pause() }
                        return@EventListener
                    }
                    scope.launch(Dispatchers.Main) {
                        if (seriesList.size <= 1 && hash.isNotBlank()) {
                            // Префетч серий ранее мог упасть — пробуем ещё раз перед выходом
                            loadSeriesList()
                        }
                        if (seriesList.size > 1) {
                            val idx = seriesList.indexOfFirst { it.id == currentIdx }
                            val next = seriesList.getOrNull(idx + 1)
                            if (next != null) {
                                isSeriesTransition = true
                                val fName = next.path.substringAfterLast("/")
                                currentFileName = fName
                                currentUrl = "${com.garickbox.jecwebgo.torrent.TorrServerLauncher.baseUrl()}/stream?link=$hash&index=${next.id}&play&t=${System.currentTimeMillis()}"
                                currentTitle = "$mainTitle · $fName"
                                currentIdx = next.id
                                android.util.Log.d("JecWeb", "auto-next: $fName id=${next.id}")
                            } else {
                                android.util.Log.d("JecWeb", "auto-next: last, back")
                                exitPlayer()
                            }
                        } else {
                            exitPlayer()
                        }
                    }
                }
                MediaPlayer.Event.TimeChanged -> {
                    val t = event.timeChanged
                    if (t > 100 && !firstFrameReady) {
                        firstFrameReady = true
                        android.util.Log.d("JecWeb", "VLC firstFrameReady at ${t}ms")
                        // Scale-reload: возвращаемся на позицию до перезагрузки субтитров
                        if (pendingRestorePos > 0L) {
                            runCatching { mediaPlayer.time = pendingRestorePos }
                            position = pendingRestorePos
                            pendingRestorePos = 0L
                        }
                    }
                    if (bufferingPct != 0) bufferingPct = 0
                    val nearEnd = duration > 0L && duration - t <= 35_000L
                    if (controlsVisible || nearEnd || abs(t - position) >= 950L || t < position) {
                        position = t
                    }
                    if (duration > 0 && t > 0 && seriesList.size > 1 && (duration - t) in 1..300000L) {
                        val curI = seriesList.indexOfFirst { it.id == currentIdx }
                        val nxt = seriesList.getOrNull(curI + 1)
                        if (nxt != null && preloadedNextFor != nxt.id.toLong()) {
                            preloadedNextFor = nxt.id.toLong()
                            android.util.Log.d("JecWeb", "preload next серия: idx=${nxt.id} за ${(duration - t) / 1000}s до конца")
                            scope.launch {
                                try {
                                    TorrentRepository.preloadFile(hash, nxt.id, 40, 2)
                                    android.util.Log.d("JecWeb", "preload done: idx=${nxt.id} (40MB)")
                                } catch (e: Exception) {
                                    android.util.Log.e("JecWeb", "preload err: ${e.message}")
                                }
                            }
                        }
                    }
                }
                MediaPlayer.Event.LengthChanged -> duration = event.lengthChanged
                MediaPlayer.Event.Buffering -> {
                    val pct = event.buffering.toInt().coerceIn(0, 100)
                    bufferingPct = if (pct >= 100) 0 else pct
                    if (pct % 10 == 0) android.util.Log.d("JecWeb", "VLC buffering $pct%")
                }
                MediaPlayer.Event.EncounteredError -> {
                    vlcErrorCount++
                    android.util.Log.e("JecWeb", "VLC EncounteredError #$vlcErrorCount")
                    // firstFrameReady НЕ сбрасываем: если кадр уже показан, шторка LoadingView
                    // при ребуфере/ошибке торрента накрывать экран не должна — перезагрузка
                    // того же URL сама поднимет стрим, ошибку покажет onError после 3 попыток.
                    val errCountSnapshot = vlcErrorCount
                    scope.launch(Dispatchers.Main) {
                        if (errCountSnapshot >= 3) {
                            android.util.Log.e("JecWeb", "VLC fail 3x — onError")
                            onError()
                        } else {
                            delay(2000L)
                            reloadKey++
                        }
                    }
                }
            }
        }
        mediaPlayer.setEventListener(listener)
        onDispose {
            val mp = mediaPlayer
            val lv = libVLC
            val vv = vlcView
            runCatching { mp.setEventListener(null) }
            runCatching { mp.detachViews() }
            runCatching { vv.removeAllViews() }
            Thread {
                runCatching { mp.stop() }
                runCatching { mp.release() }
                runCatching { lv.release() }
            }.apply { isDaemon = true }.start()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    backgroundedAt = System.currentTimeMillis()
                    if (!PipState.isInPip.value) {
                        wasPlayingBeforeBackground = runCatching { mediaPlayer.isPlaying }.getOrDefault(isPlaying)
                        savePlaybackPositionNow()
                        val savedPos = position
                        runCatching { mediaPlayer.pause() }
                        android.util.Log.d("JecWeb", "ON_STOP без PiP -> pause() wasPlaying=$wasPlayingBeforeBackground at ${savedPos}ms")
                    } else {
                        android.util.Log.d("JecWeb", "ON_STOP в PiP -> keep playing")
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (backgroundedAt > 0L) {
                        if (!PipState.isInPip.value) {
                            val away = System.currentTimeMillis() - backgroundedAt
                            if (wasPlayingBeforeBackground) {
                                runCatching { mediaPlayer.play() }
                                if (position > 1000) {
                                    runCatching { mediaPlayer.time = position }
                                }
                            }
                            android.util.Log.d("JecWeb", "ON_START без PiP -> resume=$wasPlayingBeforeBackground pos=$position (away=${away}ms)")
                        } else {
                            android.util.Log.d("JecWeb", "ON_START в PiP -> no-op")
                        }
                        wasPlayingBeforeBackground = false
                        backgroundedAt = 0L
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as PowerManager }
    var wakeLock by remember { mutableStateOf<PowerManager.WakeLock?>(null) }

    fun startSleepTimer(minutes: Int, toEnd: Boolean) {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        if (!toEnd && minutes <= 0) {
            sleepTimerEndMs = 0L
            sleepTimerMinutes = 0
            stopAtFileEnd = false
            android.util.Log.d("JecWeb", "sleep timer off")
            return
        }
        // "До конца": без wall-clock — seek назад после установки не должен срабатывать раньше конца.
        // Фактический конец ловит EndReached по флагу stopAtFileEnd; wakeLock держим с запасом.
        if (toEnd) {
            val remMs = (duration - position).coerceAtLeast(0L)
            sleepTimerEndMs = 0L
            sleepTimerMinutes = -1
            stopAtFileEnd = true
            wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JecWeb:SleepTimer").apply {
                setReferenceCounted(false)
                acquire(remMs + 120_000L)
            }
            android.util.Log.d("JecWeb", "sleep timer: toEnd=true remMs=$remMs")
            return
        }
        val ms = minutes * 60_000L
        if (ms <= 0) return
        sleepTimerEndMs = System.currentTimeMillis() + ms
        sleepTimerMinutes = minutes
        stopAtFileEnd = false
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JecWeb:SleepTimer").apply {
            setReferenceCounted(false)
            acquire(ms + 120_000L)
        }
        android.util.Log.d("JecWeb", "sleep timer: toEnd=$toEnd minutes=$minutes ms=$ms")
    }

    fun selectSeriesFile(f: TorrentFile) {
        // Снапшот scale-reload не должен переноситься на чужую серию
        pendingRestorePos = 0L
        pendingRestoreSpu = -1
        pendingRestoreAudio = -1
        pendingRestoreRate = 1.0f
        pendingRestoreSubs = false
        pendingRestoreAudioSel = false
        val fName = f.path.substringAfterLast("/")
        isSeriesTransition = true
        currentFileName = fName
        currentUrl = "${com.garickbox.jecwebgo.torrent.TorrServerLauncher.baseUrl()}/stream?link=$hash&index=${f.id}&play&t=${System.currentTimeMillis()}"
        currentTitle = "$mainTitle · $fName"
        currentIdx = f.id
        android.util.Log.d("JecWeb", "gotoSeries: $fName id=${f.id} (transition)")
    }

    fun prevSeries() {
        val idx = seriesList.indexOfFirst { it.id == currentIdx }
        if (idx > 0) selectSeriesFile(seriesList[idx - 1]) else context.toast("Первая серия")
    }

    fun nextSeries() {
        val idx = seriesList.indexOfFirst { it.id == currentIdx }
        if (idx >= 0 && idx + 1 < seriesList.size) selectSeriesFile(seriesList[idx + 1]) else context.toast("Последняя серия")
    }

    LaunchedEffect(sleepTimerEndMs) {
        if (sleepTimerEndMs <= 0L) {
            sleepTimerRemaining = 0L
            return@LaunchedEffect
        }
        while (true) {
            val rem = sleepTimerEndMs - System.currentTimeMillis()
            sleepTimerRemaining = rem.coerceAtLeast(0L)
            if (rem <= 0L) break
            delay(1000L)
        }
        android.util.Log.d("JecWeb", "sleep timer FIRED")
        runCatching { mediaPlayer.pause() }
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        TouchBlockerService.stop(context)
        context.toast("🌙 Таймер сна: пауза", Toast.LENGTH_LONG)
        delay(500L)
        val act = activity ?: context.findActivity()
        if (AdminReceiver.isActive(context)) {
            try { dpm.lockNow() } catch (_: Exception) {}
        }
        try {
            act?.finishAndRemoveTask()
        } catch (_: Exception) {
            try { act?.finishAffinity() } catch (_: Exception) {}
        }
        sleepTimerEndMs = 0L
        sleepTimerMinutes = 0
        stopAtFileEnd = false
    }

    DisposableEffect(Unit) {
        // Прямой стоп из MainActivity.onStop при закрытии PiP: Compose-эффект на
        // PipState.command при остановленной активити может не выполниться вовремя.
        PipState.playerStopper = { runCatching { mediaPlayer.stop() } }
        onDispose {
            PipState.playerStopper = null
            wakeLock?.let { if (it.isHeld) it.release() }
            // Плеер ушёл из композиции (в т.ч. закрыли PiP-окошко) — звук в фоне недопустим
            runCatching { mediaPlayer.stop() }
            localPfd?.let { runCatching { it.close() } }
            localPfd = null
        }
    }

    LaunchedEffect(currentUrl, reloadKey) {
        pendingRemoteSeekTarget = null
        val urlChanged = currentUrl != lastLoadUrl
        lastLoadUrl = currentUrl
        if (isSeriesTransition) {
            android.util.Log.d("JecWeb", "series transition — БЕЗ stop/firstFrameReady сброса")
            isSeriesTransition = false
        } else {
            isPlaying = false
            if (urlChanged) {
                runCatching { mediaPlayer.stop() }
                firstFrameReady = false
            }
            // Same-URL retry (ошибка стрима/scale-reload): НЕ stop() — поверхность не гаснет,
            // последний кадр остаётся под чипсом буферизации (stop() затемнял кадр в чёрный
            // до нового первого кадра). mediaPlayer.media=... ниже заменит поток без stop.
        }
        position = 0L
        duration = 0L
        bufferingPct = 0
        // При scale-reload pendingRestore* выставлены в onScaleCommitted — уважаем их;
        // для обычной загрузки/смены серии они в дефолтах (1.0f/false), поведение прежнее.
        playbackRate = pendingRestoreRate
        vlcErrorCount = 0
        preloadedNextFor = -1L
        dismissedNextForIdx = -1
        userSelectedAudio = pendingRestoreAudioSel
        userSelectedSubs = pendingRestoreSubs
        tracksLoadedOnce = false
        pendingRestoreRate = 1.0f
        pendingRestoreAudioSel = false
        pendingRestoreSubs = false

        val isLocal = currentUrl.startsWith("content://") || currentUrl.startsWith("file://")
        val isAvi = currentFileName.endsWith(".avi", ignoreCase = true)
        val autoRusSubsInit = runCatching { SettingsStore.load(context).auto_russian_subs }.getOrDefault(false)
        val netCacheMs = when {
            isTv && isLowRam -> 30000
            isTv -> 35000
            isLowRam -> 10000
            else -> 15000
        }
        android.util.Log.d("JecWeb", "PlayerScreen play local=$isLocal file=$currentFileName hw=$hwMode isAvi=$isAvi netCache=${netCacheMs}ms autoSubs=$autoRusSubsInit url=$currentUrl")
        val media: Media = if (isLocal) {
            val uri = Uri.parse(currentUrl)
            val pfd = if (uri.scheme == "content") {
                try { context.contentResolver.openFileDescriptor(uri, "r") }
                catch (e: Exception) { android.util.Log.e("JecWeb", "openFD fail: ${e.message}"); null }
            } else null
            localPfd?.let { runCatching { it.close() } }
            localPfd = pfd
            if (pfd != null) {
                Media(libVLC, pfd.fileDescriptor)
            } else {
                Media(libVLC, uri)
            }.apply {
                when (hwMode) {
                    "full" -> setHWDecoderEnabled(true, true)
                    "auto" -> setHWDecoderEnabled(true, false)
                    "sw" -> setHWDecoderEnabled(false, false)
                }
                if (!autoRusSubsInit) {
                    addOption(":sub-track=-1")
                    addOption(":no-sub-autodetect-file")
                }
                if (spuTextScale != 1.0f) addOption(":sub-text-scale=$spuTextScale")
                addOption(":file-caching=5000")
                addOption(":start-time=0")
                if (isAvi) {
                    addOption(":demux=avformat")
                    addOption(":no-seektable")
                }
            }
        } else {
            Media(libVLC, Uri.parse(currentUrl)).apply {
                if (!autoRusSubsInit) {
                    addOption(":sub-track=-1")
                    addOption(":no-sub-autodetect-file")
                }
                if (spuTextScale != 1.0f) addOption(":sub-text-scale=$spuTextScale")
                if (isAvi) {
                    setHWDecoderEnabled(false, false)
                    addOption(":avcodec-hw=disabled")
                    addOption(":network-caching=${if (isTv) maxOf(netCacheMs, 35000) else 20000}")
                    addOption(":demux=avformat")
                    addOption(":no-seektable")
                } else {
                    when (hwMode) {
                        "full" -> setHWDecoderEnabled(true, true)
                        "auto" -> setHWDecoderEnabled(true, false)
                        "sw" -> setHWDecoderEnabled(false, false)
                    }
                    addOption(":network-caching=$netCacheMs")
                }
                addOption(":file-caching=5000")
                addOption(":start-time=0")
            }
        }
        mediaPlayer.media = media
        media.release()
        val playOk = mediaPlayer.play()
        android.util.Log.d("JecWeb", "VLC play() ok=$playOk isAvi=$isAvi hw=$hwMode")

        if (hash.isNotBlank() && seriesList.isEmpty()) {
            scope.launch {
                loadSeriesList()
                android.util.Log.d("JecWeb", "prefetch seriesList=${seriesList.size}")
            }
        }

        if (hash.isNotBlank() || localKey.isNotBlank()) {
            scope.launch {
                var waited = 0
                val resumeWaitLimit = if (isTv) 45000 else 20000
                while (waited < resumeWaitLimit && (!firstFrameReady || duration <= 0L)) {
                    delay(300)
                    waited += 300
                }
                try {
                    val logMagnet = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                    val log = PlayLogStore.findMatch(context, logMagnet, hash)
                    if (log != null) {
                        if (log.audioPref.isNotBlank() && preferredAudioName.isBlank()) {
                            preferredAudioName = log.audioPref
                        }
                        if (log.subPref.isNotBlank() && preferredSubName.isBlank()) {
                            preferredSubName = log.subPref
                        }
                        val savedSpeed = clampPlaybackSpeed(log.playbackSpeed)
                        if (savedSpeed != 1.0f && playbackRate == 1.0f) {
                            playbackRate = savedSpeed
                            runCatching { mediaPlayer.rate = savedSpeed }
                        }
                        if (log.watchedIndices.isNotEmpty()) {
                            watchedEpisodes = watchedEpisodes + log.watchedIndices
                        }
                        val sameEpisode = log.fileIndex <= 0 || log.fileIndex == currentIdx
                        // Позиция именно этой серии (если смотрели её раньше и ушли на другую)
                        val epPos = log.episodePositions[currentIdx] ?: if (sameEpisode) log.position else 0L
                        if (epPos > 60000 && duration > 0 && epPos < duration * 0.95) {
                            mediaPlayer.time = epPos
                            position = epPos
                            gestureHint = "⏩ Продолжение · ${formatTime(epPos)}"
                            gestureVisible = true
                            remoteOsdNonce++
                            android.util.Log.d("JecWeb", "resume from $epPos/$duration ep=$currentIdx")
                        } else {
                            android.util.Log.d("JecWeb", "resume skip: sameEp=$sameEpisode pos=$epPos dur=$duration")
                        }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("JecWeb", "resume err: ${e.message}")
                }
            }
        }
    }

    LaunchedEffect(controlsVisible, keyActivityNonce, anySheetOpen, isPlaying, bufferingPct in 1..99) {
        if (PlayerOverlayPolicy.shouldAutoHide(controlsVisible, anySheetOpen)) {
            delay(PlayerOverlayPolicy.autoHideTimeoutMs(isTv, isPlaying, bufferingPct in 1..99))
            if (PlayerOverlayPolicy.shouldAutoHide(controlsVisible, anySheetOpen)) {
                controlsVisible = false
            }
        }
    }

    LaunchedEffect(remoteOsdNonce) {
        if (remoteOsdNonce > 0) {
            delay(1300L)
            gestureVisible = false
            gestureHint = ""
        }
    }

    LaunchedEffect(
        controlsVisible,
        firstFrameReady,
        anySheetOpen,
        showNextUp
    ) {
        if (isTv && firstFrameReady && !controlsVisible && !anySheetOpen) {
            if (showNextUp) {
                delay(60)
                runCatching { nextUpFocusRequester.requestFocus() }
            } else {
                runCatching { rootFocusRequester.requestFocus() }
            }
        }
    }

    // Watchdog первого кадра: секундомер в статусе, один reload на 20-й секунде,
    // жёсткий выход по ошибке на 45-й (sw — 60-я) вместо молчаливых 120 секунд.
    LaunchedEffect(firstFrameReady, currentUrl, hwMode) {
        if (firstFrameReady) {
            loadWaitedSec = 0
            return@LaunchedEffect
        }
        loadWaitedSec = 0
        var reloaded = false
        val hardDeadlineSec = if (hwMode == "sw") 60 else 45
        while (loadWaitedSec < hardDeadlineSec) {
            delay(1000L)
            if (firstFrameReady) {
                loadWaitedSec = 0
                return@LaunchedEffect
            }
            loadWaitedSec++
            if (!reloaded && loadWaitedSec >= 20) {
                reloaded = true
                android.util.Log.w("JecWeb", "VLC no first frame in 20s -> reload once")
                reloadKey++
            }
        }
        if (!firstFrameReady) {
            android.util.Log.e("JecWeb", "VLC first frame timeout ${hardDeadlineSec}s -> onError")
            onError()
        }
    }

    LaunchedEffect(audioSheet, subSheet, seriesSheet, speedMenuSheet, aspectMenuSheet, sleepSheet) {
        if (audioSheet || subSheet || seriesSheet || speedMenuSheet || aspectMenuSheet || sleepSheet) {
            delay(150)
            activity?.let {
                val wic = WindowCompat.getInsetsController(it.window, it.window.decorView)
                wic.hide(WindowInsetsCompat.Type.systemBars())
                wic.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying && (hash.isNotBlank() || localKey.isNotBlank())) {
            while (true) {
                delay(20000)
                val logMagnet = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                if ((hash.isNotBlank() || localKey.isNotBlank()) && position > 60000 && duration > 0) {
                    try {
                        val updatedWatched = if (duration > 0L && position >= (duration * 0.88).toLong() && currentIdx > 0) {
                            watchedEpisodes + currentIdx
                        } else watchedEpisodes
                        if (updatedWatched !== watchedEpisodes) watchedEpisodes = updatedWatched
                        PlayLogStore.add(
                            context,
                            PlayLogEntry(
                                type = "phone",
                                title = mainTitle,
                                magnet = logMagnet,
                                hash = hash,
                                time = System.currentTimeMillis() / 1000,
                                position = position,
                                duration = duration,
                                fileIndex = currentIdx,
                                fileName = currentFileName,
                                audioPref = preferredAudioName,
                                subPref = preferredSubName,
                                playbackSpeed = clampPlaybackSpeed(playbackRate),
                                watchedIndices = updatedWatched.toList()
                            )
                        )
                        android.util.Log.d("JecWeb", "save pos $position/$duration ep=$currentIdx")
                    } catch (_: Exception) {}
                }
            }
        }
    }

    LaunchedEffect(isPlaying, tracksLoadedOnce) {
        if (isPlaying && !tracksLoadedOnce) {
            var waited = 0
            while (waited < 6000) {
                val a = mediaPlayer.audioTracks
                val sp = mediaPlayer.spuTracks
                if ((a?.size ?: 0) > 0 || (sp?.size ?: 0) > 0) break
                delay(300)
                waited += 300
            }
            delay(500)
            val a = mediaPlayer.audioTracks
            audioTracks = (a?.toList() ?: emptyList())
                .filter { it.id >= 0 }
                .map { it.id to (it.name ?: "Дорожка ${it.id}") }
            val sp = mediaPlayer.spuTracks
            subTracks = (sp?.toList() ?: emptyList())
                .filter { it.id >= 0 }
                .map { it.id to (it.name ?: "Субтитры ${it.id}") }

            // Восстановление дорожек после scale-reload субтитров
            if (pendingRestoreAudio >= 0) {
                runCatching { mediaPlayer.audioTrack = pendingRestoreAudio }
                pendingRestoreAudio = -1
            }
            if (pendingRestoreSpu >= 0) {
                runCatching { mediaPlayer.spuTrack = pendingRestoreSpu }
                pendingRestoreSpu = -1
            }
            // Липсинк-задержки из прошлого просмотра этой раздачи
            if (audioDelayPrefMs != 0L) runCatching { mediaPlayer.setAudioDelay(audioDelayPrefMs * 1000L) }
            if (spuDelayPrefMs != 0L) runCatching { mediaPlayer.setSpuDelay(spuDelayPrefMs * 1000L) }

            val settings = try { SettingsStore.load(context) } catch (_: Exception) { null }
            val autoRusAudio = settings?.auto_russian_audio ?: true
            val autoRusSubs = settings?.auto_russian_subs ?: false

            // Читаем сохранённую озвучку, субтитры, скорость и задержки, если ещё не подгрузились
            if ((hash.isNotBlank() || localKey.isNotBlank()) &&
                (preferredAudioName.isBlank() || preferredSubName.isBlank() || (audioDelayPrefMs == 0L && spuDelayPrefMs == 0L))
            ) {
                val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                runCatching { PlayLogStore.findMatch(context, lm, hash) }.getOrNull()?.let { e ->
                    if (preferredAudioName.isBlank()) preferredAudioName = e.audioPref
                    if (preferredSubName.isBlank()) preferredSubName = e.subPref
                    if (audioDelayPrefMs == 0L) audioDelayPrefMs = e.audioDelayMs
                    if (spuDelayPrefMs == 0L) spuDelayPrefMs = e.spuDelayMs
                    val savedSpeed = clampPlaybackSpeed(e.playbackSpeed)
                    if (savedSpeed != 1.0f && playbackRate == 1.0f) {
                        playbackRate = savedSpeed
                        runCatching { mediaPlayer.rate = savedSpeed }
                    }
                }
            }

            if (!userSelectedAudio && audioTracks.isNotEmpty()) {
                val prefMatch = matchAudioTrackByPref(audioTracks, preferredAudioName)
                if (prefMatch != null && mediaPlayer.audioTrack != prefMatch.first) {
                    mediaPlayer.audioTrack = prefMatch.first
                    android.util.Log.d("JecWeb", "pref audio: ${prefMatch.second} (id=${prefMatch.first})")
                } else if (autoRusAudio) {
                    val rusAudio = audioTracks.firstOrNull { (_, name) -> isRussianTrack(name) }
                    if (rusAudio != null && mediaPlayer.audioTrack != rusAudio.first) {
                        mediaPlayer.audioTrack = rusAudio.first
                        android.util.Log.d("JecWeb", "auto audio: ${rusAudio.second} (id=${rusAudio.first})")
                    }
                }
            }

            if (!userSelectedSubs) {
                when {
                    preferredSubName == SUB_PREF_OFF -> {
                        if (mediaPlayer.spuTrack != -1) {
                            mediaPlayer.spuTrack = -1
                            android.util.Log.d("JecWeb", "pref subs: OFF")
                        }
                    }
                    preferredSubName.isNotBlank() && subTracks.isNotEmpty() -> {
                        val subMatch = matchSubtitleTrackByPref(subTracks, preferredSubName)
                        if (subMatch != null && mediaPlayer.spuTrack != subMatch.first) {
                            mediaPlayer.spuTrack = subMatch.first
                            android.util.Log.d("JecWeb", "pref subs: ${subMatch.second} (id=${subMatch.first})")
                        }
                    }
                    !autoRusSubs -> {
                        if (mediaPlayer.spuTrack != -1) {
                            mediaPlayer.spuTrack = -1
                            android.util.Log.d("JecWeb", "subs disabled by default (spuTrack=-1)")
                        }
                    }
                    subTracks.isNotEmpty() && mediaPlayer.spuTrack == -1 -> {
                        val rusSubs = subTracks.firstOrNull { (_, name) -> isRussianTrack(name) }
                        if (rusSubs != null) {
                            mediaPlayer.spuTrack = rusSubs.first
                            android.util.Log.d("JecWeb", "auto subs: ${rusSubs.second} (id=${rusSubs.first})")
                        }
                    }
                }
            }

            // Не помечаем загруженными, если треки ещё пустые: эффект перезапустится
            // по isPlaying/открытию шита и перечитает.
            if (audioTracks.isNotEmpty() || subTracks.isNotEmpty()) tracksLoadedOnce = true
            val shouldDisableSubsLate = preferredSubName == SUB_PREF_OFF || (preferredSubName.isBlank() && !autoRusSubs)
            if (shouldDisableSubsLate && !userSelectedSubs) {
                delay(1500)
                if (!userSelectedSubs && mediaPlayer.spuTrack != -1) {
                    mediaPlayer.spuTrack = -1
                    android.util.Log.d("JecWeb", "subs late-disabled (spuTrack=-1)")
                }
            }
        }
    }

    fun openSeriesSheet() {
        if (hash.isBlank()) {
            context.toast("Нет данных о сериях")
            return
        }
        audioSheet = false; subSheet = false; speedMenuSheet = false
        aspectMenuSheet = false; sleepSheet = false
        loadingSeries = true
        seriesSheet = true
        scope.launch {
            try {
                val loaded = loadSeriesList()
                if (loaded.isEmpty()) context.toast("Ошибка загрузки серий")
            } finally {
                loadingSeries = false
            }
        }
    }

    fun showRemoteOsd(text: String) {
        gestureHint = text
        gestureVisible = true
        remoteOsdNonce++
    }

    fun seekByRemote(dir: Int) {
        val now = System.currentTimeMillis()
        if (dir != seekStreakDir || now - lastSeekMs > 1200L) {
            seekStreakDir = dir
            seekStreakCount = 1
        } else {
            seekStreakCount++
        }
        lastSeekMs = now
        val stepSec = when {
            seekStreakCount >= 8 -> 60
            seekStreakCount >= 4 -> 30
            else -> 10
        }
        val deltaMs = dir * stepSec * 1000L
        val cur = (pendingRemoteSeekTarget ?: mediaPlayer.time).coerceAtLeast(0L)
        val maxDur = if (duration > 0L) (duration - 1500L).coerceAtLeast(0L) else Long.MAX_VALUE
        val target = (cur + deltaMs).coerceIn(0L, maxDur)
        pendingRemoteSeekTarget = target
        pendingRemoteSeekNonce++
        val arrow = if (dir < 0) "⏪ -${stepSec}с" else "⏩ +${stepSec}с"
        val durSuffix = if (duration > 0L) " / ${formatTime(duration)}" else ""
        showRemoteOsd("$arrow · ${formatTime(target)}$durSuffix")
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown || isInPip || !firstFrameReady || uiLocked) {
                    return@onPreviewKeyEvent false
                }
                val code = ev.nativeKeyEvent.keyCode
                keyActivityNonce++
                when (code) {
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    AndroidKeyEvent.KEYCODE_SPACE -> {
                        if (isPlaying) {
                            mediaPlayer.pause()
                            showRemoteOsd("⏸ Пауза")
                        } else {
                            mediaPlayer.play()
                            showRemoteOsd("▶ Играет")
                        }
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        if (!isPlaying) mediaPlayer.play()
                        showRemoteOsd("▶ Играет")
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        if (isPlaying) mediaPlayer.pause()
                        showRemoteOsd("⏸ Пауза")
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_STOP -> {
                        exitPlayer()
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekByRemote(-1)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekByRemote(1)
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_NEXT,
                    AndroidKeyEvent.KEYCODE_CHANNEL_UP -> {
                        nextSeries()
                        showRemoteOsd("⏭ Следующая серия")
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS,
                    AndroidKeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        prevSeries()
                        showRemoteOsd("⏮ Предыдущая серия")
                        true
                    }
                    AndroidKeyEvent.KEYCODE_CAPTIONS -> {
                        audioSheet = false; seriesSheet = false; speedMenuSheet = false
                        aspectMenuSheet = false; sleepSheet = false
                        subSheet = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> {
                        subSheet = false; seriesSheet = false; speedMenuSheet = false
                        aspectMenuSheet = false; sleepSheet = false
                        audioSheet = true
                        true
                    }
                    AndroidKeyEvent.KEYCODE_MENU,
                    AndroidKeyEvent.KEYCODE_INFO -> {
                        controlsVisible = !controlsVisible
                        true
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!controlsVisible && !showNextUp) {
                            seekByRemote(-1)
                            true
                        } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!controlsVisible && !showNextUp) {
                            seekByRemote(1)
                            true
                        } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                    AndroidKeyEvent.KEYCODE_ENTER,
                    AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (!controlsVisible && !showNextUp) {
                            controlsVisible = true
                            true
                        } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_UP,
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!controlsVisible && !showNextUp) {
                            controlsVisible = true
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(factory = { vlcView }, modifier = Modifier.fillMaxSize())

        if (!isInPip) {
            PlayerGestureLayer(
                context = context,
                activity = activity,
                mediaPlayer = mediaPlayer,
                duration = duration,
                isPlaying = isPlaying,
                controlsVisible = controlsVisible,
                onControlsVisibleChange = { controlsVisible = it },
                uiLocked = uiLocked,
                onLockEnabled = {
                    uiLocked = true
                    controlsVisible = false
                },
                onShowRestrictedDialog = {
                    // Диалог про «ограниченные настройки» — один раз до выдачи разрешения,
                    // дальше только короткий тост, чтобы окно не всплывало вечно.
                    val prefs = context.getSharedPreferences("player_prefs", Context.MODE_PRIVATE)
                    if (!prefs.getBoolean("tb_dialog_seen", false)) {
                        prefs.edit().putBoolean("tb_dialog_seen", true).apply()
                        restrictedSettingsDialog = true
                    } else {
                        context.toast("Блокировка тача выключена: включите «Ограниченные настройки» для приложения в системных настройках")
                    }
                },
                onGestureHintChange = { vis, hint ->
                    gestureVisible = vis
                    gestureHint = hint
                }
            )

            GestureHintOverlay(visible = gestureVisible, hint = gestureHint)

            AnimatedVisibility(
                modifier = Modifier.fillMaxSize(),
                visible = firstFrameReady && bufferingPct in 1..99,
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

            AnimatedVisibility(
                modifier = Modifier.fillMaxSize(),
                visible = controlsVisible,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(160))
            ) {
                PlayerControlsOverlay(
                    currentTitle = currentTitle,
                    isPlaying = isPlaying,
                    position = position,
                    duration = duration,
                    playbackRate = playbackRate,
                    aspectIndex = aspectIndex,
                    sleepTimerEndMs = sleepTimerEndMs,
                    sleepTimerRemaining = sleepTimerRemaining,
                    audioTracksCount = audioTracks.size,
                    subTracksCount = subTracks.size,
                    seriesList = seriesList,
                    currentIdx = currentIdx,
                    mediaPlayer = mediaPlayer,
                    vlcView = vlcView,
                    isTv = isTv,
                    overscanPad = overscanPad,
                    showSeriesButton = hash.isNotBlank(),
                    onScrubActivity = { keyActivityNonce++ },
                    onBack = { exitPlayer() },
                    onPlaybackRateChange = { rate ->
                        val clamped = clampPlaybackSpeed(rate)
                        playbackRate = clamped
                        keyActivityNonce++
                        val appCtx = context.applicationContext
                        val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                        playerLogScope.launch {
                            PlayLogStore.updatePlaybackSpeed(appCtx, lm, hash, clamped)
                        }
                    },
                    onOpenSpeedMenu = { audioSheet = false; subSheet = false; seriesSheet = false; aspectMenuSheet = false; sleepSheet = false; speedMenuSheet = true },
                    onOpenSleepMenu = { audioSheet = false; subSheet = false; seriesSheet = false; speedMenuSheet = false; aspectMenuSheet = false; sleepSheet = true },
                    onAspectIndexChange = { aspectIndex = it; keyActivityNonce++ },
                    onOpenAspectMenu = { audioSheet = false; subSheet = false; seriesSheet = false; speedMenuSheet = false; sleepSheet = false; aspectMenuSheet = true },
                    onPrevSeries = { prevSeries(); keyActivityNonce++ },
                    onNextSeries = { nextSeries(); keyActivityNonce++ },
                    onOpenAudio = { tracksLoadedOnce = false; subSheet = false; seriesSheet = false; speedMenuSheet = false; aspectMenuSheet = false; sleepSheet = false; audioSheet = true },
                    onOpenSubs = { tracksLoadedOnce = false; audioSheet = false; seriesSheet = false; speedMenuSheet = false; aspectMenuSheet = false; sleepSheet = false; subSheet = true },
                    onOpenSeries = { openSeriesSheet() }
                )
            }

            AnimatedVisibility(
                modifier = Modifier.fillMaxSize(),
                visible = showNextUp && nextEpisode != null,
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
                                onClick = {
                                    if (currentIdx > 0) watchedEpisodes = watchedEpisodes + currentIdx
                                    selectSeriesFile(ep)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .focusRequester(nextUpFocusRequester)
                                    .tvFocusable(cornerRadius = 8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) { Text("▶ Смотреть", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = { dismissedNextForIdx = currentIdx },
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

            if (uiLocked) {
                PlayerLockedOverlay(
                    context = context,
                    activity = activity,
                    lockIconPulse = lockIconPulse,
                    onLockPulseChange = { lockIconPulse = it },
                    onUnlock = { uiLocked = false }
                )
            }

            if (!firstFrameReady) {
                LoadingView(
                    title = mainTitle,
                    description = description,
                    poster = poster,
                    status = if (bufferingPct > 0) "Буферизация $bufferingPct%" else "Ожидание потока… ${loadWaitedSec} с",
                    useOpaqueBackground = false,
                    onCancel = onBack
                )
            }

            SleepTimerBadges(
                firstFrameReady = firstFrameReady,
                sleepTimerEndMs = sleepTimerEndMs,
                sleepTimerRemaining = sleepTimerRemaining,
                controlsVisible = controlsVisible,
                lockIconPulse = lockIconPulse
            )
        }
    }

    if (restrictedSettingsDialog) {
        RestrictedSettingsDialog(
            context = context,
            onDismiss = { restrictedSettingsDialog = false }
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
                userSelectedAudio = true
                preferredAudioName = trackName
                val appCtx = context.applicationContext
                val logMagnet = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                playerLogScope.launch {
                    PlayLogStore.updateAudioPref(appCtx, logMagnet, hash, trackName)
                }
            },
            onAudioDelayChange = { ms ->
                audioDelayPrefMs = ms
                val appCtx = context.applicationContext
                val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                playerLogScope.launch { PlayLogStore.updateDelays(appCtx, lm, hash, audioDelayMs = ms) }
            },
            onDismiss = { audioSheet = false }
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
                userSelectedSubs = true
                preferredSubName = subName
                val appCtx = context.applicationContext
                val logMagnet = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                playerLogScope.launch {
                    PlayLogStore.updateSubPref(appCtx, logMagnet, hash, subName)
                }
            },
            onScaleChange = { spuTextScale = it },
            onScaleCommitted = {
                // Снапшот перед reload: позиция/скорость/дорожки вернутся после перезагрузки
                pendingRestorePos = position
                pendingRestoreRate = playbackRate
                pendingRestoreSpu = runCatching { mediaPlayer.spuTrack }.getOrDefault(-1)
                pendingRestoreAudio = runCatching { mediaPlayer.audioTrack }.getOrDefault(-1)
                pendingRestoreSubs = userSelectedSubs
                pendingRestoreAudioSel = userSelectedAudio
                reloadKey++
            },
            onSpuDelayChange = { ms ->
                spuDelayPrefMs = ms
                val appCtx = context.applicationContext
                val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                playerLogScope.launch { PlayLogStore.updateDelays(appCtx, lm, hash, spuDelayMs = ms) }
            },
            onDismiss = { subSheet = false }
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
            onStartSleepTimer = { mins, toEnd -> startSleepTimer(mins, toEnd) },
            onDismiss = { sleepSheet = false }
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
                playbackRate = clamped
                val appCtx = context.applicationContext
                val lm = (PendingPlayer.data.value?.magnet ?: "").ifBlank { localKey }
                playerLogScope.launch {
                    PlayLogStore.updatePlaybackSpeed(appCtx, lm, hash, clamped)
                }
            },
            onDismiss = { speedMenuSheet = false }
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
            onAspectSelected = { aspectIndex = it },
            onDismiss = { aspectMenuSheet = false }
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
            onSelectSeries = { f -> selectSeriesFile(f) },
            onDismiss = { seriesSheet = false }
        )
    }
}
