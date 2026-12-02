package com.garickbox.jecwebgo.data.download

import android.content.Context
import android.os.Build
import com.garickbox.jecwebgo.data.store.DownloadHistoryStore
import com.garickbox.jecwebgo.data.store.DownloadStateStore
import com.garickbox.jecwebgo.data.store.PersistedDownload
import com.garickbox.jecwebgo.service.DownloadService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

object DownloadRepository {
    private val _active = MutableStateFlow<DownloadItem?>(null)
    val active: StateFlow<DownloadItem?> = _active.asStateFlow()

    private val _queue = MutableStateFlow<List<DownloadItem>>(emptyList())
    val queue: StateFlow<List<DownloadItem>> = _queue.asStateFlow()

    private val _history = MutableStateFlow<List<DownloadedItem>>(emptyList())
    val history: StateFlow<List<DownloadedItem>> = _history.asStateFlow()

    @Volatile var paused: Boolean = false
    @Volatile var cancelled: Boolean = false

    @Volatile private var appCtx: Context? = null
    @Volatile private var initialized = false

    fun init(ctx: Context) {
        if (initialized) return
        val appContext = ctx.applicationContext
        synchronized(this) {
            if (initialized) return
            initialized = true
            appCtx = appContext
            _history.value = DownloadHistoryStore.load(appContext)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        rescanHistoryInternal(appContext)
                    } catch (e: Exception) {
                        android.util.Log.e("JecWeb", "init rescan fail: ${e.message}")
                    }
                }
            }
            val persisted = DownloadStateStore.load(appContext)
            if (persisted.isNotEmpty()) {
                android.util.Log.d("JecWeb", "restoring ${persisted.size} interrupted downloads")
                _queue.value = persisted.map { p ->
                    var uri = p.uri.takeIf { it.isNotBlank() }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        // Восстановление через MediaStore, если uri потерян или файл не доступен
                        if (uri != null && !MediaStoreWriter.exists(appContext, android.net.Uri.parse(uri))) {
                            android.util.Log.w("JecWeb", "uri не доступен, ищем по имени: ${p.request.fileName}")
                            uri = null
                        }
                        if (uri == null) {
                            val parentRel = p.request.relPath.substringBeforeLast("/", "")
                            val found = MediaStoreWriter.findByName(appContext, p.request.fileName, parentRel)
                            if (found != null) {
                                val size = MediaStoreWriter.getFileSize(appContext, found)
                                android.util.Log.d("JecWeb", "recovered file: ${p.request.fileName} size=$size")
                                uri = found.toString()
                            }
                        }
                    }
                    DownloadItem(
                        id = p.id,
                        request = p.request,
                        totalBytes = p.request.totalBytes,
                        downloadedBytes = p.downloadedBytes,
                        status = DownloadItem.Status.QUEUED,
                        existingUri = uri,
                        error = p.error
                    )
                }
                DownloadService.start(appContext)
            }
        }
    }

    @Volatile private var _lastPersistMs = 0L
    private fun persist(force: Boolean = true) {
        val ctx = appCtx ?: return
        val now = System.currentTimeMillis()
        if (!force && now - _lastPersistMs < 3000L) return
        _lastPersistMs = now
        val items = (listOfNotNull(_active.value) + _queue.value).map {
            PersistedDownload(it.id, it.request, it.existingUri ?: "", it.downloadedBytes, it.error)
        }
        DownloadStateStore.save(ctx, items)
    }

    fun enqueue(ctx: Context, request: DownloadRequest): String {
        val id = UUID.randomUUID().toString()
        _queue.update { it + DownloadItem(id = id, request = request, totalBytes = request.totalBytes) }
        persist()
        DownloadService.start(ctx)
        return id
    }

    fun groupKeyOf(item: DownloadItem): String =
        item.request.title + "|" + item.request.relPath.substringBeforeLast("/", "")

    fun moveGroupInQueue(groupKey: String, neighborKey: String) {
        if (groupKey == neighborKey || groupKey.isBlank() || neighborKey.isBlank()) return
        _queue.update { cur ->
            val q = cur.toMutableList()
            val groupIdx = q.indices.filter { groupKeyOf(q[it]) == groupKey }
            val neighIdx = q.indices.filter { groupKeyOf(q[it]) == neighborKey }
            if (groupIdx.isEmpty() || neighIdx.isEmpty()) return@update cur
            val groupFirst = groupIdx.first()
            val groupLast = groupIdx.last()
            val neighFirst = neighIdx.first()
            val neighLast = neighIdx.last()
            val adjacent = (groupLast + 1 == neighFirst) || (neighLast + 1 == groupFirst)
            if (!adjacent) {
                android.util.Log.w("JecWeb", "moveGroupInQueue: blocks not adjacent")
                return@update cur
            }
            val groupItems = groupIdx.map { q[it] }
            val neighItems = neighIdx.map { q[it] }
            val allIdx = (groupIdx + neighIdx).sorted()
            val combined = if (groupFirst < neighFirst) neighItems + groupItems else groupItems + neighItems
            allIdx.forEachIndexed { i, idx -> q[idx] = combined[i] }
            q.toList()
        }
        persist()
    }

    fun removeGroupFromQueue(groupKey: String) {
        _queue.update { q -> q.filter { groupKeyOf(it) != groupKey } }
        persist()
    }

    fun moveInQueue(from: Int, to: Int) {
        _queue.update { cur ->
            val q = cur.toMutableList()
            if (from !in q.indices || to !in q.indices || from == to) return@update cur
            val item = q.removeAt(from)
            q.add(to, item)
            q.toList()
        }
        persist()
    }

    fun removeFromQueue(id: String) {
        _queue.update { q -> q.filter { it.id != id } }
        persist()
    }

    fun pauseQueueItem(id: String) {
        _queue.update { q -> q.map { if (it.id == id) it.copy(status = DownloadItem.Status.PAUSED) else it } }
        persist()
    }

    fun resumeQueueItem(id: String) {
        _queue.update { q -> q.map { if (it.id == id) it.copy(status = DownloadItem.Status.QUEUED) else it } }
        persist()
    }

    fun pauseGroup(groupKey: String) {
        _queue.update { q ->
            q.map { if (groupKeyOf(it) == groupKey) it.copy(status = DownloadItem.Status.PAUSED) else it }
        }
        persist()
    }

    fun resumeGroup(groupKey: String) {
        _queue.update { q ->
            q.map { if (groupKeyOf(it) == groupKey) it.copy(status = DownloadItem.Status.QUEUED) else it }
        }
        persist()
    }

    fun next(): DownloadItem? {
        val n = _queue.value.firstOrNull { it.status != DownloadItem.Status.PAUSED } ?: return null
        _queue.update { q -> q.filter { it.id != n.id } }
        paused = false
        cancelled = false
        val item = n.copy(status = DownloadItem.Status.ACTIVE, totalBytes = n.request.totalBytes)
        _active.value = item
        persist()
        return item
    }

    fun setActiveUri(uri: String) {
        val cur = _active.value ?: return
        _active.value = cur.copy(existingUri = uri)
        persist()
    }

    fun setTotal(total: Long) {
        val cur = _active.value ?: return
        _active.value = cur.copy(totalBytes = total)
    }

    fun updateProgress(downloaded: Long, total: Long, speed: Long) {
        val cur = _active.value ?: return
        _active.value = cur.copy(
            downloadedBytes = downloaded,
            totalBytes = if (total > 0) total else cur.totalBytes,
            speedBps = speed
        )
        persist(force = false)
    }

    fun pause() {
        val cur = _active.value ?: return
        paused = true
        _active.value = cur.copy(status = DownloadItem.Status.PAUSED, speedBps = 0L)
        persist()
    }

    fun resume() {
        val cur = _active.value ?: return
        paused = false
        cancelled = false
        _active.value = cur.copy(status = DownloadItem.Status.ACTIVE)
    }

    /** Мгновенный стоп: _active = null сразу, downloader увидит cancelled на след. chunk */
    fun cancel() {
        if (_active.value == null) return
        cancelled = true
        paused = false
        _active.value = null
        persist()
    }

    fun complete(ctx: Context, item: DownloadItem, uri: String, size: Long) {
        _active.value = null
        paused = false
        cancelled = false
        val newItem = DownloadedItem(
            id = item.id, title = item.request.title, fileName = item.request.fileName,
            uri = uri, sizeBytes = size, completedAt = System.currentTimeMillis(),
            magnet = item.request.magnet,
            relativePath = item.request.relPath.substringBeforeLast("/", "")
        )
        var snapshot: List<DownloadedItem> = emptyList()
        _history.update { cur ->
            val updated = listOf(newItem) + cur
            snapshot = updated
            updated
        }
        persist()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            DownloadHistoryStore.save(ctx, snapshot)
        }
    }

    fun removeHistory(ctx: Context, id: String) {
        var snapshot: List<DownloadedItem> = emptyList()
        _history.update { h ->
            val updated = h.filter { it.id != id }
            snapshot = updated
            updated
        }
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            DownloadHistoryStore.save(ctx, snapshot)
        }
    }

    fun requeueForRetry(item: DownloadItem, delayMs: Long) {
        _active.value = null
        val pausedItem = item.copy(status = DownloadItem.Status.PAUSED)
        _queue.update { q -> listOf(pausedItem) + q }
        persist()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            kotlinx.coroutines.delay(delayMs)
            _queue.update { q ->
                q.map { if (it.id == item.id) it.copy(status = DownloadItem.Status.QUEUED) else it }
            }
            persist()
            appCtx?.let { DownloadService.start(it) }
        }
        android.util.Log.d("JecWeb", "requeueForRetry ${item.request.fileName} in ${delayMs}ms")
    }

    fun fail(item: DownloadItem, error: String) {
        _active.value = null
        paused = false
        cancelled = false
        val failed = item.copy(status = DownloadItem.Status.PAUSED, error = error, speedBps = 0L)
        _queue.update { q -> listOf(failed) + q }
        persist()
        android.util.Log.e("JecWeb", "download fail: ${item.request.fileName} — $error")
    }

    // ═══ MEDIASTORE SCAN + MERGE ═══

    /** Мерж loaded (JSON) + scanned (MediaStore). 3 состояния: rich / recovered / ghost. */
    private fun mergeHistory(
        loaded: List<DownloadedItem>,
        scanned: List<MediaStoreWriter.ScannedFile>
    ): List<DownloadedItem> {
        val scannedByUri = scanned.associateBy { it.uri }
        val usedScannedUris = mutableSetOf<String>()
        val result = mutableListOf<DownloadedItem>()
        val relPrefix = "Download/JecWeb/"
        fun relOf(rp: String): String =
            if (rp.startsWith(relPrefix)) rp.removePrefix(relPrefix).trimEnd('/') else ""

        var updated = 0
        for (h in loaded) {
            val file = scannedByUri[h.uri]
            if (file != null) {
                val newRel = relOf(file.relativePath)
                if (newRel != h.relativePath) updated++
                result.add(h.copy(fileExists = true, recovered = false, relativePath = newRel))
                usedScannedUris.add(file.uri)
            } else {
                result.add(h.copy(fileExists = false, recovered = false))
            }
        }
        android.util.Log.d("JecWeb", "mergeHistory: loaded=${loaded.size} scanned=${scanned.size} relUpdated=$updated")

        for (f in scanned) {
            if (f.uri in usedScannedUris) continue
            val isMedia = f.mimeType.startsWith("video/") || f.mimeType.startsWith("audio/") || run {
                val ext = f.displayName.substringAfterLast('.', "").lowercase()
                ext in setOf("mp4","mkv","avi","mov","wmv","webm","flv","m4v","ts","m2ts","srt","ass","sub","vtt")
            }
            if (!isMedia) continue
            val subDir = relOf(f.relativePath)
            result.add(DownloadedItem(
                id = "scan_" + f.uri.hashCode().toString(16),
                title = f.displayName.substringBeforeLast('.'),
                fileName = f.displayName,
                uri = f.uri,
                sizeBytes = f.sizeBytes,
                completedAt = if (f.mtimeSec > 0) f.mtimeSec * 1000 else System.currentTimeMillis(),
                magnet = "",
                recovered = true,
                fileExists = true,
                relativePath = subDir
            ))
        }

        return result.sortedByDescending { it.completedAt }
    }

    private suspend fun rescanHistoryInternal(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val scanned = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            MediaStoreWriter.scanJecWeb(ctx)
        }
        var snapshot: List<DownloadedItem> = emptyList()
        _history.update { cur ->
            val merged = mergeHistory(cur, scanned)
            snapshot = merged
            merged
        }
        DownloadHistoryStore.save(ctx, snapshot)
    }

    /** Публичный rescan для «Файл → Обновить список» */
    fun rescanHistory(ctx: Context) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                rescanHistoryInternal(ctx)
                android.util.Log.d("JecWeb", "rescanHistory done")
            } catch (e: Exception) {
                android.util.Log.e("JecWeb", "rescanHistory fail: ${e.message}")
            }
        }
    }
}
