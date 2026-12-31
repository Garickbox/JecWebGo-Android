package com.garickbox.jecwebgo.data.store

import android.content.Context
import com.garickbox.jecwebgo.data.download.DownloadRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class PersistedDownload(
    val id: String,
    val request: DownloadRequest,
    val uri: String = "",
    val downloadedBytes: Long = 0L,
    val error: String? = null
)

object DownloadStateStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = AtomicReference<Pair<Context, List<PersistedDownload>>?>(null)

    private fun file(ctx: Context) = File(ctx.filesDir, "downloads_state.json")
    private fun tmpFile(ctx: Context) = File(ctx.filesDir, "downloads_state.json.tmp")

    internal fun encodeState(items: List<PersistedDownload>): String = json.encodeToString(items)

    internal fun decodeState(txt: String): List<PersistedDownload> =
        if (txt.isBlank()) emptyList() else json.decodeFromString<List<PersistedDownload>>(txt)

    internal fun writeAtomic(target: File, tmp: File, encoded: String) {
        tmp.writeText(encoded)
        if (!tmp.renameTo(target)) {
            target.writeText(encoded)
            tmp.delete()
        }
    }

    fun load(ctx: Context): List<PersistedDownload> = try {
        val f = file(ctx)
        if (!f.exists()) emptyList()
        else decodeState(f.readText())
    } catch (e: Exception) {
        android.util.Log.e("JecWeb", "state.load fail: ${e.message}")
        emptyList()
    }

    /** НЕ suspend — вызывается из persist() на любом потоке. Асинхронная запись latest-wins на IO. */
    fun save(ctx: Context, items: List<PersistedDownload>) {
        val appCtx = ctx.applicationContext
        pending.set(appCtx to items)
        saveScope.launch {
            flushPending()
        }
    }

    private suspend fun flushPending() {
        mutex.withLock {
            while (true) {
                val snapshot = pending.getAndSet(null) ?: break
                val (appCtx, items) = snapshot
                try {
                    val encoded = encodeState(items)
                    writeAtomic(file(appCtx), tmpFile(appCtx), encoded)
                } catch (e: Exception) {
                    android.util.Log.e("JecWeb", "state.save fail: ${e.message}")
                }
            }
        }
    }
}
