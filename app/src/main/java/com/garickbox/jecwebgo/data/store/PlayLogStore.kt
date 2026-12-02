package com.garickbox.jecwebgo.data.store

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PlayLogEntry(
    val type: String,
    val title: String,
    val magnet: String = "",
    val hash: String = "",
    val time: Long = 0L,
    val position: Long = 0L,
    val duration: Long = 0L
)

object PlayLogStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val mutex = Mutex()
    private fun file(ctx: Context) = File(ctx.filesDir, "play_log.json")
    private fun tmpFile(ctx: Context) = File(ctx.filesDir, "play_log.json.tmp")

    private fun readUnsafe(ctx: Context): List<PlayLogEntry> = try {
        val f = file(ctx)
        if (!f.exists()) emptyList()
        else {
            val txt = f.readText()
            if (txt.isBlank()) emptyList() else json.decodeFromString<List<PlayLogEntry>>(txt)
        }
    } catch (_: Exception) { emptyList() }

    private fun writeAtomicUnsafe(ctx: Context, items: List<PlayLogEntry>) {
        val encoded = json.encodeToString<List<PlayLogEntry>>(items)
        val tmp = tmpFile(ctx)
        tmp.writeText(encoded)
        if (!tmp.renameTo(file(ctx))) {
            file(ctx).writeText(encoded)
            tmp.delete()
        }
    }

    suspend fun list(ctx: Context): List<PlayLogEntry> = withContext(Dispatchers.IO) {
        mutex.withLock { readUnsafe(ctx) }
    }

    suspend fun add(ctx: Context, entry: PlayLogEntry, limit: Int = 100) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val existing = readUnsafe(ctx)
            // Защита: если новый entry.magnet пуст, но старая запись с тем же hash имеет magnet — сохраняем magnet
            val enriched = if (entry.magnet.isBlank() && entry.hash.isNotBlank()) {
                val oldWithMagnet = existing.firstOrNull { it.hash == entry.hash && it.magnet.isNotBlank() }
                if (oldWithMagnet != null) entry.copy(magnet = oldWithMagnet.magnet) else entry
            } else entry
            // Дедуп как в Go: удалить старую запись с тем же magnet (или hash если magnet пуст)
            val cur = existing.filter { old ->
                val sameMagnet = enriched.magnet.isNotBlank() && old.magnet == enriched.magnet
                val sameHash = enriched.magnet.isBlank() && enriched.hash.isNotBlank() && old.hash == enriched.hash
                !sameMagnet && !sameHash
            }.toMutableList()
            cur.add(enriched)
            if (cur.size > limit) cur.subList(0, cur.size - limit).clear()
            writeAtomicUnsafe(ctx, cur)
            Unit
        }
    }

    suspend fun clear(ctx: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try { writeAtomicUnsafe(ctx, emptyList()) } catch (_: Exception) {}
            Unit
        }
    }

    suspend fun removeAt(ctx: Context, index: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cur = readUnsafe(ctx).toMutableList()
            if (index in cur.indices) {
                cur.removeAt(index)
                writeAtomicUnsafe(ctx, cur)
            }
            Unit
        }
    }
}
