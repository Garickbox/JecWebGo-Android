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
    // Singleton scope — живёт с процессом, не отменяется уходом Composable из composition.
    // Иначе addWithFile / preloadFile / delay(3000) обрываются после nav.navigate("player").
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

    fun playPhone(ctx: Context, scope: CoroutineScope, magnet: String, title: String, poster: String = "", description: String = "") {
        if (magnet.isBlank()) {
            ctx.toast("Magnet пуст")
            return
        }
        bgScope.launch {
            com.garickbox.jecwebgo.ui.player.PendingPlayer.openLoading(title, poster, description)
            com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Добавляем торрент...")

            // ПАРАЛЛЕЛЬНО: remote TMDB через worker — если локально postera/desc нет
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
            val idx: Int
            val fname: String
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
            // ПРОГРЕВ: TorrServer должен набрать пиров ДО старта VLC,
            // иначе первый play падает с EncounteredError (network-caching 15с не успевает)
            com.garickbox.jecwebgo.ui.player.PendingPlayer.updateStatus("Прогрев торрента...")
            bgScope.launch {
                try {
                    TorrentRepository.preloadFile(hash, idx, 15, 3)
                    android.util.Log.d("JecWeb", "preloadFile done: hash=${hash.take(8)} idx=$idx")
                } catch (e: Exception) {
                    android.util.Log.e("JecWeb", "preloadFile fail: ${e.message}")
                }
            }
            TorrentRepository.waitReadyWarm(hash, idx, 3000L)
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

    /**
     * Ищет первый видеофайл в торренте (не .srt/.sub/.ass/.nfo/.txt).
     * Ждёт до 20 сек пока TorrServer получит file_stats.
     */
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
                // fallback: самый большой файл (обычно это видео)
                return files.maxByOrNull { it.length }
            }
            kotlinx.coroutines.delay(1000)
        }
        return null
    }

    private suspend fun openVlc(ctx: Context, hash: String, index: Int, title: String, magnet: String, fileName: String = "") {
        PlayLogStore.add(ctx, PlayLogEntry("phone", title, magnet, hash, System.currentTimeMillis()/1000))
        val base = "http://127.0.0.1:8090/stream?link=$hash&index=$index&play"
        val url = "$base&t=${System.currentTimeMillis()}"
        val cleanT = com.garickbox.jecwebgo.util.TitleUtil.cleanTitle(title)
        android.util.Log.d("JecWeb", "openVlc file=$fileName hash=${hash.take(8)} idx=$index")
        com.garickbox.jecwebgo.ui.player.PendingPlayer.openReady(url, cleanT, hash, index, fileName, magnet = magnet)
    }
}
