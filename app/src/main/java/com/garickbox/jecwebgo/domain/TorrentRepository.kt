package com.garickbox.jecwebgo.domain

import com.garickbox.jecwebgo.data.network.DataRepository
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.data.network.TmdbCache
import com.garickbox.jecwebgo.data.network.TorrentItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@androidx.compose.runtime.Immutable
data class TorrentFile(val id: Int, val path: String, val length: Long)

object TorrentRepository {
    private val BASE: String get() = com.garickbox.jecwebgo.torrent.TorrServerLauncher.baseUrl()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val media = "application/json; charset=utf-8".toMediaType()
    private val downloadProbeClient = HttpClient.newDerivedClient(connectSec = 3, readSec = 15)

    private fun post(body: String): String {
        val req = Request.Builder().url("$BASE/torrents").post(body.toRequestBody(media)).build()
        return HttpClient.client.newCall(req).execute().use { it.body?.string().orEmpty() }
    }

    suspend fun add(magnet: String): String? = withContext(Dispatchers.IO) {
        try {
            val enriched = com.garickbox.jecwebgo.util.MagnetUtil.enrich(magnet)
            val b = buildJsonObject { put("action", "add"); put("link", enriched); put("save_to_db", true) }.toString()
            val resp = post(b)
            android.util.Log.d("JecWeb", "add resp: ${resp.take(300)}")
            json.parseToJsonElement(resp).jsonObject["hash"]?.jsonPrimitive?.contentOrNull
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "add fail: ${e.message}")
            null
        }
    }

    data class AddResult(
        val hash: String,
        val firstVideoIndex: Int,
        val firstVideoName: String
    )

    private val VIDEO_EXT_SET = setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "flv", "m4v", "ts", "m2ts")

    /**
     * Добавляет торрент и СРАЗУ возвращает hash + первый video (из data.TorrServer.Files).
     * Не ждёт findVideoFile/getFiles — данные уже в add resp.
     */
    suspend fun addWithFile(magnet: String): AddResult? = withContext(Dispatchers.IO) {
        try {
            val enriched = com.garickbox.jecwebgo.util.MagnetUtil.enrich(magnet)
            val b = buildJsonObject { put("action", "add"); put("link", enriched); put("save_to_db", true) }.toString()
            val resp = post(b)
            android.util.Log.d("JecWeb", "addWithFile resp: ${resp.take(400)}")
            val root = json.parseToJsonElement(resp).jsonObject
            val hash = root["hash"]?.jsonPrimitive?.contentOrNull ?: return@withContext null
            val files = parseFilesFromObj(root)
            val firstVideo = files.firstOrNull { f ->
                f.path.substringAfterLast(".", "").lowercase() in VIDEO_EXT_SET
            }
            if (firstVideo != null) {
                return@withContext AddResult(hash, firstVideo.id, firstVideo.path.substringAfterLast("/"))
            }
            android.util.Log.w("JecWeb", "addWithFile: no video in add resp, polling up to 40s")
            val video = waitForVideo(hash, 40000L) ?: run {
                android.util.Log.e("JecWeb", "addWithFile: no video after 40s, abort")
                return@withContext null
            }
            AddResult(hash, video.id, video.path.substringAfterLast("/"))
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "addWithFile fail: ${e.message}")
            null
        }
    }

    suspend fun addTorrentBase64(b64: String): String? = withContext(Dispatchers.IO) {
        try {
            val b = buildJsonObject {
                put("action", "add"); put("torrent", b64); put("save_to_db", true)
            }.toString()
            json.parseToJsonElement(post(b)).jsonObject["hash"]?.jsonPrimitive?.contentOrNull
        } catch (_: Exception) { null }
    }

    suspend fun list(): JsonArray = withContext(Dispatchers.IO) {
        try {
            val b = buildJsonObject { put("action", "list") }.toString()
            json.parseToJsonElement(post(b)).jsonArray
        } catch (_: Exception) { JsonArray(emptyList()) }
    }

    suspend fun get(hash: String): JsonObject? = withContext(Dispatchers.IO) {
        try {
            val b = buildJsonObject { put("action", "get"); put("hash", hash) }.toString()
            json.parseToJsonElement(post(b)).jsonObject
        } catch (_: Exception) { null }
    }

    private fun parseFilesFromObj(obj: JsonObject): List<TorrentFile> {
        obj["file_stats"]?.jsonArray?.let { stats ->
            val list = stats.mapNotNull { el ->
                val o = el.jsonObject
                val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                val path = o["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val len = o["length"]?.jsonPrimitive?.longOrNull ?: 0L
                if (len > 0) TorrentFile(id, path, len) else null
            }
            if (list.isNotEmpty()) return list
        }
        obj["data"]?.jsonPrimitive?.contentOrNull?.let { dataStr ->
            if (dataStr.isNotBlank()) {
                return try {
                    val inner = json.parseToJsonElement(dataStr).jsonObject
                    val files = inner["TorrServer"]?.jsonObject?.get("Files")?.jsonArray ?: return emptyList()
                    files.mapNotNull { el ->
                        val o = el.jsonObject
                        val id = o["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                        val path = o["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val len = o["length"]?.jsonPrimitive?.longOrNull ?: 0L
                        if (len > 0) TorrentFile(id, path, len) else null
                    }
                } catch (_: Exception) { emptyList() }
            }
        }
        return emptyList()
    }

    /** Один HTTP get(hash) за итерацию + cancellable delay вместо блокирующего сна. */
    suspend fun waitForVideo(hash: String, timeoutMs: Long = 90000L): TorrentFile? = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        var polls = 0
        var lastStat = -1
        while (System.currentTimeMillis() < deadline) {
            polls++
            val obj = try { get(hash) } catch (_: Exception) { null }
            val stat = obj?.get("stat")?.jsonPrimitive?.intOrNull ?: -1
            val files = if (obj != null) parseFilesFromObj(obj) else emptyList()
            if (polls % 5 == 0 || stat != lastStat) {
                android.util.Log.d("JecWeb", "waitForVideo poll=$polls stat=$stat files=${files.size}")
                lastStat = stat
            }
            if (files.isNotEmpty()) {
                val video = files.firstOrNull { f ->
                    f.path.substringAfterLast(".", "").lowercase() in VIDEO_EXT_SET && f.length > 0
                } ?: files.firstOrNull { f ->
                    f.path.substringAfterLast(".", "").lowercase() in VIDEO_EXT_SET
                }
                if (video != null) {
                    android.util.Log.d("JecWeb", "waitForVideo: found ${video.path} len=${video.length} stat=$stat after ${polls}s")
                    return@withContext video
                }
            }
            delay(800L)
        }
        android.util.Log.w("JecWeb", "waitForVideo: timeout ${timeoutMs}ms, no video")
        null
    }

    suspend fun getFiles(hash: String): List<TorrentFile> = withContext(Dispatchers.IO) {
        try {
            val obj = get(hash) ?: return@withContext emptyList()
            parseFilesFromObj(obj)
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "getFiles err: ${e.message}")
            emptyList()
        }
    }

    suspend fun stop(hash: String): Unit = withContext(Dispatchers.IO) {
        try { post(buildJsonObject { put("action", "stop"); put("link", hash) }.toString()); Unit } catch (e: Exception) { android.util.Log.w("JecWeb", "stop failed: ${e.message}"); Unit }
    }

    suspend fun rem(hash: String): Unit = withContext(Dispatchers.IO) {
        try { post(buildJsonObject { put("action", "rem"); put("hash", hash) }.toString()); Unit } catch (e: Exception) { android.util.Log.w("JecWeb", "rem failed: ${e.message}"); Unit }
    }

    fun isAlive(): Boolean = try {
        val req = Request.Builder().url("$BASE/").head().build()
        HttpClient.probeClient.newCall(req).execute().use { it.code in 200..499 }
    } catch (_: Exception) { false }

    fun isAliveAt(
        ip: String,
        port: Int = if (ip == "127.0.0.1") com.garickbox.jecwebgo.torrent.TorrServerLauncher.port else 8090
    ): Boolean = try {
        val req = Request.Builder().url("http://$ip:$port/").head().build()
        HttpClient.probeClient.newCall(req).execute().use { it.code in 200..499 }
    } catch (_: Exception) { false }

    suspend fun firstHash(): String? = withContext(Dispatchers.IO) {
        try {
            val arr = list()
            for (el in arr) {
                val h = el.jsonObject["hash"]?.jsonPrimitive?.contentOrNull
                if (h != null) return@withContext h
            }
            null
        } catch (_: Exception) { null }
    }

    /** Лёгкая предзагрузка конкретного файла (для бесшовного перехода на след. серию) */
    suspend fun preloadFile(hash: String, index: Int, totalMB: Int = 10, threads: Int = 2) = withContext(Dispatchers.IO) {
        val url = "$BASE/stream?link=$hash&index=$index"
        val chunkBytes = (totalMB.coerceIn(5, 50) * 1024L * 1024L) / threads
        val jobs = (0 until threads).map { i ->
            async(Dispatchers.IO) {
                try {
                    val s = i.toLong() * chunkBytes
                    val e = s + chunkBytes - 1
                    val r = Request.Builder().url(url).header("Range", "bytes=$s-$e").build()
                    HttpClient.downloadClient.newCall(r).execute().use { it.body?.bytes() }
                } catch (e: Exception) { android.util.Log.w("JecWeb", "preloadFile chunk err: ${e.message}"); null }
            }
        }
        jobs.forEach { it.await() }
    }

    suspend fun preload(hash: String, totalMB: Int = 50, threads: Int = 6) = withContext(Dispatchers.IO) {
        val url = "$BASE/stream?link=$hash&index=1"
        val chunkBytes = (totalMB.coerceIn(10, 200) * 1024L * 1024L) / threads
        val jobs = (0 until threads).map { i ->
            async(Dispatchers.IO) {
                try {
                    val s = i.toLong() * chunkBytes
                    val e = s + chunkBytes - 1
                    val r = Request.Builder().url(url).header("Range", "bytes=$s-$e").build()
                    HttpClient.downloadClient.newCall(r).execute().use { it.body?.bytes() }
                } catch (e: Exception) { android.util.Log.w("JecWeb", "preload chunk err: ${e.message}"); null }
            }
        }
        jobs.forEach { it.await() }
    }

    /**
     * Быстрый опрос прогрева для запуска VLC:
     * не ждём слепо 3с, если TorrServer уже отдаёт первые 64 KB (горячий кэш/быстрые пиры),
     * и выходим по maxWaitMs для холодных торрентов.
     */
    suspend fun waitReadyWarm(hash: String, index: Int, maxWaitMs: Long = 3000L): Boolean = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + maxWaitMs
        val url = "$BASE/stream?link=$hash&index=$index&play"
        while (System.currentTimeMillis() < deadline) {
            try {
                val stat = get(hash)?.get("stat")?.jsonPrimitive?.intOrNull ?: -1
                if (stat > 2) {
                    val req = Request.Builder().url(url).header("Range", "bytes=0-65535").get().build()
                    val got = HttpClient.probeClient.newCall(req).execute().use { resp ->
                        if (resp.code in 200..299) {
                            val stream = resp.body?.byteStream()
                            if (stream != null) {
                                val buf = ByteArray(16384)
                                var total = 0
                                while (total < 32768) {
                                    val n = stream.read(buf)
                                    if (n <= 0) break
                                    total += n
                                }
                                runCatching { stream.close() }
                                total
                            } else 0
                        } else 0
                    }
                    if (got >= 32768) return@withContext true
                }
            } catch (e: Exception) { android.util.Log.w("JecWeb", "waitReadyWarm poll err: ${e.message}") }
            val rem = deadline - System.currentTimeMillis()
            if (rem <= 0L) break
            delay(minOf(350L, rem))
        }
        false
    }

    suspend fun waitReady(hash: String, index: Int = 1, timeoutMs: Long = 30000L): Boolean = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        val url = "$BASE/stream?link=$hash&index=$index&play"
        var lastStat = -1
        while (System.currentTimeMillis() < deadline) {
            try {
                val stat = try {
                    get(hash)?.get("stat")?.jsonPrimitive?.intOrNull ?: -1
                } catch (_: Exception) { -1 }
                if (stat != lastStat) {
                    android.util.Log.d("JecWeb", "waitReady: stat=$stat")
                    lastStat = stat
                }
                if (stat in 0..2) {
                    delay(800L)
                    continue
                }
                val req = Request.Builder().url(url).header("Range", "bytes=0-1").get().build()
                val (code, bytesRead) = HttpClient.probeClient.newCall(req).execute().use {
                    val body = it.body
                    val n = if (body != null) {
                        try {
                            val buf = ByteArray(2)
                            val stream = body.byteStream()
                            val got = stream.read(buf)
                            runCatching { stream.close() }
                            if (got > 0) got else 0
                        } catch (_: Exception) { 0 }
                    } else 0
                    Pair(it.code, n)
                }
                if (code in 200..299 && bytesRead >= 2) {
                    android.util.Log.d("JecWeb", "waitReady: OK stat=$stat")
                    return@withContext true
                }
            } catch (e: Exception) { android.util.Log.w("JecWeb", "waitReady poll err: ${e.message}") }
            delay(1500L)
        }
        false
    }

    suspend fun waitReadyForDownload(
        hash: String,
        index: Int,
        timeoutMs: Long = 60000L,
        onProgress: (attempt: Int, bytesGot: Long) -> Unit = { _, _ -> }
    ): Boolean = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        val url = "$BASE/stream?link=$hash&index=$index&play"
        var attempt = 0
        var lastStat = -1
        while (System.currentTimeMillis() < deadline) {
            attempt++
            val stat = try {
                get(hash)?.get("stat")?.jsonPrimitive?.intOrNull ?: -1
            } catch (_: Exception) { -1 }
            if (stat != lastStat) {
                android.util.Log.d("JecWeb", "waitDl.stat=$stat attempt=$attempt")
                lastStat = stat
            }
            if (stat in 0..2) {
                onProgress(attempt, 0L)
                delay(1200L)
                continue
            }
            try {
                val req = Request.Builder().url(url).header("Range", "bytes=0-65535").build()
                val (code, bytesGot) = downloadProbeClient.newCall(req).execute().use { resp ->
                    val body = resp.body
                    val n = if (body != null) {
                        try {
                            val stream = body.byteStream()
                            val buf = ByteArray(65536)
                            var total = 0L
                            while (total < 65536) {
                                val r = stream.read(buf, 0, (65536 - total).toInt())
                                if (r <= 0) break
                                total += r
                            }
                            runCatching { stream.close() }
                            total
                        } catch (_: Exception) { 0L }
                    } else 0L
                    Pair(resp.code, n)
                }
                onProgress(attempt, bytesGot)
                if (code in 200..299 && bytesGot >= 65536L) {
                    android.util.Log.d("JecWeb", "waitDl.OK stat=$stat bytes=$bytesGot attempt=$attempt")
                    return@withContext true
                }
                android.util.Log.d("JecWeb", "waitDl.partial attempt=$attempt code=$code got=$bytesGot/65536")
            } catch (e: Exception) {
                onProgress(attempt, 0L)
                android.util.Log.d("JecWeb", "waitDl.err attempt=$attempt: ${e.message}")
            }
            delay(1500L)
        }
        android.util.Log.w("JecWeb", "waitDl.TIMEOUT ${timeoutMs}ms after $attempt attempts")
        false
    }

    suspend fun waitReadyReal(
        hash: String,
        index: Int,
        timeoutMs: Long = 30000L,
        onProgress: (String) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + timeoutMs
        val url = "$BASE/stream?link=$hash&index=$index&play"
        var attempts = 0
        while (System.currentTimeMillis() < deadline) {
            attempts++
            try {
                val req = Request.Builder().url(url).header("Range", "bytes=0-1").get().build()
                val code = HttpClient.probeClient.newCall(req).execute().use { it.code }
                if (code in 200..299) {
                    onProgress("Готов")
                    return@withContext true
                }
                onProgress("HTTP $code (попытка $attempts)")
            } catch (_: Exception) {
                onProgress("Ожидание TorrServer... ($attempts)")
            }
            delay(1500L)
        }
        false
    }

    /** O(1) поиск по кэшу hashes без перечитывания torrents.json с диска. */
    suspend fun posterInfoByHash(ctx: android.content.Context, hash: String): TorrentItem? =
        withContext(Dispatchers.IO) {
            if (hash.isBlank()) return@withContext null
            try {
                DataRepository.findByHash(ctx, hash)
            } catch (_: Exception) {
                null
            }
        }

    suspend fun randomAnnouncement(ctx: android.content.Context): String = withContext(Dispatchers.IO) {
        try {
            val tmdb = try {
                TmdbCache.peek() ?: TmdbCache.load(ctx)
            } catch (_: Exception) { null }
            if (tmdb != null) {
                val tmdbMovies = tmdb.movies.filter {
                    it.overview.isNotBlank() && it.poster_file.isNotBlank() && it.title.isNotBlank()
                }
                if (tmdbMovies.isNotEmpty()) {
                    val r = tmdbMovies.random()
                    val rating = if (r.rating > 0.0) " ★${"%.1f".format(r.rating)}" else ""
                    val year = if (r.year.isNotBlank()) " (${r.year})" else ""
                    return@withContext "🎬 А пока посмотрите:\n\n${r.title}$year$rating\n\n${r.overview}"
                }
            }
            val all = DataRepository.loadCached(ctx)
                .filter { it.description.isNotBlank() && it.poster.isNotBlank() && it.title.isNotBlank() }
            if (all.isEmpty()) return@withContext "🎬 Подключение к торренту..."
            val r = all.random()
            val rating = if (r.rating > 0.0) " ★${"%.1f".format(r.rating)}" else ""
            val year = if (r.year.isNotBlank()) " (${r.year})" else ""
            "🎬 А пока посмотрите:\n\n${r.title}$year$rating\n\n${r.description}"
        } catch (_: Exception) {
            "🎬 Подключение к торренту..."
        }
    }

    fun streamM3U(
        hash: String,
        ip: String = "127.0.0.1",
        port: Int = com.garickbox.jecwebgo.torrent.TorrServerLauncher.port
    ) = "http://$ip:$port/stream?link=$hash&m3u"

    fun streamPlay(
        hash: String,
        ip: String = "127.0.0.1",
        port: Int = com.garickbox.jecwebgo.torrent.TorrServerLauncher.port
    ) = "http://$ip:$port/stream?link=$hash&index=1&play"
}
