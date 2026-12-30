package com.garickbox.jecwebgo.ui.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.garickbox.jecwebgo.data.store.PlayLogStore
import com.garickbox.jecwebgo.data.store.PlayLogEntry
import com.garickbox.jecwebgo.domain.TorrentFile
import com.garickbox.jecwebgo.domain.TorrentRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.garickbox.jecwebgo.util.toast

object PlayActions {
    private val bgScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val VIDEO_EXT = setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "flv", "m4v", "ts", "m2ts")

    private suspend fun ensureTorrServerAlive(ctx: Context) {
        if (!com.garickbox.jecwebgo.torrent.TorrServerLauncher.isAlive() || !TorrentRepository.isAlive()) {
            com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Запуск TorrServer...")
            com.garickbox.jecwebgo.torrent.TorrServerLauncher.start(ctx.applicationContext)
            var wait = 0
            while (wait < 6000 && !TorrentRepository.isAlive()) {
                kotlinx.coroutines.delay(300)
                wait += 300
            }
        }
    }

    fun playPhone(
        ctx: Context,
        scope: CoroutineScope,
        magnet: String,
        title: String,
        poster: String = "",
        description: String = "",
        preferredFileIndex: Int? = null,
        forcePlay: Boolean = false
    ) {
        if (magnet.isBlank()) {
            ctx.toast("Magnet пуст")
            return
        }
        // Сразу открываем экран загрузки синхронно на текущем потоке, чтобы
        // после первого OK на ТВ мгновенно появился отклик и не было повторных нажатий.
        com.garickbox.jecwebgo.ui.player.PendingPlayer.openLoading(title, poster, description)
        com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Добавляем торрент...")
        bgScope.launch {
            if (poster.isBlank() || description.isBlank()) {
                bgScope.launch {
                    try {
                        val tmdbInfo = com.garickbox.jecwebgo.data.network.TmdbRepository.searchMovieInfo(title, "")
                        if (tmdbInfo != null) {
                            if (poster.isBlank() && tmdbInfo.posterUrl.isNotBlank()) {
                                com.garickbox.jecwebgo.ui.player.PendingPlayer.updatePoster(tmdbInfo.posterUrl)
                                android.util.Log.d("JecWeb", "playPhone: TMDB remote poster -> $title")
                            }
                            if (description.isBlank() && tmdbInfo.overview.isNotBlank()) {
                                com.garickbox.jecwebgo.ui.player.PendingPlayer.updateDescription(tmdbInfo.overview)
                                android.util.Log.d("JecWeb", "playPhone: TMDB remote desc -> $title (${tmdbInfo.overview.length})")
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("JecWeb", "playPhone TMDB remote fail: ${e.message}")
                    }
                }
            }
            ensureTorrServerAlive(ctx)
            val result = TorrentRepository.addWithFile(magnet)
            android.util.Log.d("JecWeb", "play_phone result hash=${result?.hash?.take(8)} idx=${result?.firstVideoIndex}")
            val hash: String
            var idx: Int
            var fname: String
            if (result == null) {
                hash = com.garickbox.jecwebgo.util.MagnetUtil.hashOf(magnet)
                idx = 1
                fname = ""
                if (hash.isBlank()) {
                    com.garickbox.jecwebgo.ui.player.PendingPlayer.error("TorrServer недоступен")
                    return@launch
                }
                android.util.Log.w("JecWeb", "playPhone: addWithFile null, fallback hash=${hash.take(8)} idx=1")
            } else {
                hash = result.hash
                idx = result.firstVideoIndex
                fname = result.firstVideoName
                android.util.Log.d("JecWeb", "playPhone: file=$fname idx=$idx hash=${hash.take(8)}")
            }

            // Несколько видеофайлов и пользователь ещё не выбрал: показываем список серий
            // (с папками сезонов и кнопкой «Продолжить» сверху), а не играем вслепую.
            if (!forcePlay && preferredFileIndex == null) {
                try {
                    val vfiles = TorrentRepository.getFiles(hash)
                        .filter { f -> f.path.substringAfterLast(".", "").lowercase() in VIDEO_EXT }
                        .sortedBy { it.path }
                    if (vfiles.size > 1) {
                        // Отмена во время addWithFile: не показываем пикер поверх главного экрана
                        if (com.garickbox.jecwebgo.ui.player.PendingPlayer.data.value == null) {
                            android.util.Log.d("JecWeb", "playPhone cancelled before series picker")
                            return@launch
                        }
                        val saved = PlayLogStore.findMatch(ctx, magnet, hash)
                        var contLabel: String? = null
                        if (saved != null && saved.fileIndex > 0) {
                            val pos = vfiles.indexOfFirst { it.id == saved.fileIndex }
                            if (pos >= 0) {
                                val finished = saved.duration > 0L && saved.position >= (saved.duration * 0.92).toLong()
                                val target = if (finished && pos + 1 < vfiles.size) vfiles[pos + 1] else vfiles[pos]
                                contLabel = (if (finished) "▶ Следующая серия: " else "▶ Продолжить: ") + target.path.substringAfterLast("/")
                            }
                        }
                        com.garickbox.jecwebgo.ui.player.PendingPlayer.showFilePicker(
                            com.garickbox.jecwebgo.ui.player.FilePickerRequest(
                                magnet = magnet, title = title, poster = poster, description = description,
                                hash = hash, files = vfiles, continueLabel = contLabel
                            )
                        )
                        android.util.Log.d("JecWeb", "playPhone: multi-file (${vfiles.size}) -> series picker")
                        return@launch
                    }
                } catch (e: Exception) {
                    android.util.Log.w("JecWeb", "series picker gate fail: ${e.message}")
                }
            }

            // Восстановление сохранённой серии (и авто-переход к следующей, если текущая досмотрена >= 92%)
            try {
                val savedLog = PlayLogStore.findMatch(ctx, magnet, hash)
                val targetFromUser = preferredFileIndex?.takeIf { it > 0 }
                val savedIdx = targetFromUser ?: savedLog?.fileIndex ?: 0
                if (savedIdx > 0) {
                    val videoFiles = TorrentRepository.getFiles(hash)
                        .filter { f -> f.path.substringAfterLast(".", "").lowercase() in VIDEO_EXT }
                        .sortedBy { it.path }
                    if (videoFiles.isNotEmpty()) {
                        val posInList = videoFiles.indexOfFirst { it.id == savedIdx }
                        if (posInList >= 0) {
                            val finished = targetFromUser == null && savedLog != null &&
                                savedLog.duration > 0L && savedLog.position >= (savedLog.duration * 0.92).toLong()
                            val chosen = if (finished && posInList + 1 < videoFiles.size) {
                                videoFiles[posInList + 1]
                            } else {
                                videoFiles[posInList]
                            }
                            idx = chosen.id
                            fname = chosen.path.substringAfterLast("/")
                            android.util.Log.d("JecWeb", "playPhone smart episode: idx=$idx file=$fname finishedPrev=$finished")
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("JecWeb", "smart episode lookup fail: ${e.message}")
            }

            // Умный прогрев: если пользователь сам серию не выбирал и продолжения нет,
            // а в торренте серий много — греем первую лишь слегка (10MB), полный прогрев
            // только для выбранной/возобновлённой серии. Лишнее не греем.
            val preloadMb = try {
                val userPicked = preferredFileIndex?.takeIf { it > 0 } != null
                val hasSaved = PlayLogStore.findMatch(ctx, magnet, hash) != null
                if (userPicked || hasSaved) 35 else {
                    val count = TorrentRepository.getFiles(hash)
                        .count { f -> f.path.substringAfterLast(".", "").lowercase() in VIDEO_EXT }
                    if (count > 1) 10 else 35
                }
            } catch (e: Exception) { 35 }
            com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Прогрев торрента...")
            bgScope.launch {
                try {
                    TorrentRepository.preloadFile(hash, idx, preloadMb, 4)
                    android.util.Log.d("JecWeb", "preloadFile done: hash=${hash.take(8)} idx=$idx (${preloadMb}MB)")
                } catch (e: Exception) {
                    android.util.Log.e("JecWeb", "preloadFile fail: ${e.message}")
                }
            }
            // Прогрев с живым статусом: до ~20 с, статус раз в ~3 с (раньше слепые 4.5с
            // и VLC уходил в висящий стрим на холодном торренте)
            var warmed = false
            var warmSec = 0
            val warmDeadline = System.currentTimeMillis() + 20_000L
            while (System.currentTimeMillis() < warmDeadline && !warmed) {
                // Экран загрузки закрыли (Отменить -> PendingPlayer.consume()): выходим молча
                if (com.garickbox.jecwebgo.ui.player.PendingPlayer.data.value == null) {
                    android.util.Log.d("JecWeb", "playPhone cancelled during warmup")
                    return@launch
                }
                warmed = TorrentRepository.waitReadyWarm(hash, idx, 3000L)
                if (!warmed) {
                    warmSec += 3
                    com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Прогрев торрента… ${warmSec} с")
                }
            }
            if (com.garickbox.jecwebgo.ui.player.PendingPlayer.data.value == null) {
                android.util.Log.d("JecWeb", "playPhone cancelled after warmup")
                return@launch
            }
            if (!warmed) {
                com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Прогрев торрента… запускаем как есть")
            }
            com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Запускаем VLC...")
            openVlc(ctx, hash, idx, title, magnet, fname)
        }
    }

    fun playHash(ctx: Context, scope: CoroutineScope, hash: String, title: String) {
        if (hash.isBlank()) {
            ctx.toast("Hash пуст")
            return
        }
        bgScope.launch {
            try {
                ctx.toast("Загрузка торрента…", Toast.LENGTH_SHORT)
                ensureTorrServerAlive(ctx)
                val video = findVideoFile(hash)
                if (video == null) {
                    ctx.toast("Видеофайл не найден", Toast.LENGTH_LONG)
                    return@launch
                }
                val ready = TorrentRepository.waitReady(hash, video.id, 30000L)
                if (!ready) {
                    ctx.toast("Торрент не готов за 30с", Toast.LENGTH_LONG)
                    return@launch
                }
                openVlc(ctx, hash, video.id, title, "", video.path.substringAfterLast("/"))
            } catch (e: Exception) {
                android.util.Log.e("JecWeb", "playHash fail: ${e.message}")
                ctx.toast("Ошибка запуска: ${e.message?.take(60) ?: "unknown"}", Toast.LENGTH_LONG)
            }
        }
    }

    private suspend fun findVideoFile(hash: String, onProgress: (String) -> Unit = {}): TorrentFile? {
        val deadline = System.currentTimeMillis() + 60000L
        val startTime = System.currentTimeMillis()
        while (System.currentTimeMillis() < deadline) {
            val elapsed = (System.currentTimeMillis() - startTime) / 1000
            onProgress("Ожидание метаданных... ${elapsed}с")
            val files = TorrentRepository.getFiles(hash)
            if (files.isNotEmpty()) {
                val video = files.firstOrNull { f ->
                    val ext = f.path.substringAfterLast(".", "").lowercase()
                    ext in VIDEO_EXT
                }
                if (video != null) return video
                return files.maxByOrNull { it.length }
            }
            kotlinx.coroutines.delay(1000)
        }
        return null
    }

    private suspend fun openVlc(ctx: Context, hash: String, index: Int, title: String, magnet: String, fileName: String = "") {
        PlayLogStore.add(
            ctx,
            PlayLogEntry(
                type = "phone",
                title = title,
                magnet = magnet,
                hash = hash,
                time = System.currentTimeMillis() / 1000,
                fileIndex = index,
                fileName = fileName
            )
        )
        val base = "${com.garickbox.jecwebgo.torrent.TorrServerLauncher.baseUrl()}/stream?link=$hash&index=$index&play"
        val url = "$base&t=${System.currentTimeMillis()}"
        val cleanT = com.garickbox.jecwebgo.util.TitleUtil.cleanTitle(title)
        android.util.Log.d("JecWeb", "openVlc file=$fileName hash=${hash.take(8)} idx=$index")
        com.garickbox.jecwebgo.ui.player.PendingPlayer.openReady(url, cleanT, hash, index, fileName, magnet = magnet)
    }
}
