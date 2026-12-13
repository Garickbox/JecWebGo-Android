package com.garickbox.jecwebgo.data.store

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class HistoryEntry(val query: String, val time: Long = 0L)

object HistoryStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val mutex = Mutex()
    private fun file(ctx: Context) = File(ctx.filesDir, "history.json")
    private fun tmpFile(ctx: Context) = File(ctx.filesDir, "history.json.tmp")

    private fun readUnsafe(ctx: Context): List<HistoryEntry> = try {
        val f = file(ctx)
        if (!f.exists()) emptyList()
        else {
            val txt = f.readText()
            if (txt.isBlank()) emptyList() else json.decodeFromString<List<HistoryEntry>>(txt)
        }
    } catch (_: Exception) { emptyList() }

    private fun writeAtomicUnsafe(ctx: Context, items: List<HistoryEntry>) {
        val encoded = json.encodeToString<List<HistoryEntry>>(items)
        val tmp = tmpFile(ctx)
        tmp.writeText(encoded)
        if (!tmp.renameTo(file(ctx))) {
            file(ctx).writeText(encoded)
            tmp.delete()
        }
    }

    suspend fun list(ctx: Context): List<HistoryEntry> = withContext(Dispatchers.IO) {
        mutex.withLock { readUnsafe(ctx) }
    }

    suspend fun add(ctx: Context, query: String, limit: Int = 50) = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext
        mutex.withLock {
            val cur = readUnsafe(ctx).filter { it.query != q }.toMutableList()
            cur.add(0, HistoryEntry(q, System.currentTimeMillis() / 1000))
            if (cur.size > limit) cur.subList(limit, cur.size).clear()
            writeAtomicUnsafe(ctx, cur)
            Unit
        }
    }

    suspend fun clear(ctx: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try { writeAtomicUnsafe(ctx, emptyList()) } catch (e: Exception) { Log.w("HistoryStore", "clear failed: ${e.message}") }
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
