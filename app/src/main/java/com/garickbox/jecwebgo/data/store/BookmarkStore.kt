package com.garickbox.jecwebgo.data.store

import android.content.Context
import android.util.Log
import com.garickbox.jecwebgo.domain.model.SearchItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class Bookmark(val title: String, val magnet: String, val added: Long = 0L)

object BookmarkStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val mutex = Mutex()
    private fun file(ctx: Context) = File(ctx.filesDir, "bookmarks.json")
    private fun tmpFile(ctx: Context) = File(ctx.filesDir, "bookmarks.json.tmp")

    private fun readUnsafe(ctx: Context): List<Bookmark> = try {
        val f = file(ctx)
        if (!f.exists()) emptyList()
        else {
            val txt = f.readText()
            if (txt.isBlank()) emptyList() else json.decodeFromString<List<Bookmark>>(txt)
        }
    } catch (_: Exception) { emptyList() }

    private fun writeAtomicUnsafe(ctx: Context, items: List<Bookmark>) {
        val encoded = json.encodeToString<List<Bookmark>>(items)
        val tmp = tmpFile(ctx)
        tmp.writeText(encoded)
        if (!tmp.renameTo(file(ctx))) {
            file(ctx).writeText(encoded)
            tmp.delete()
        }
    }

    suspend fun list(ctx: Context): List<Bookmark> = withContext(Dispatchers.IO) {
        mutex.withLock { readUnsafe(ctx) }
    }

    suspend fun addRaw(ctx: Context, title: String, magnet: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cur = readUnsafe(ctx).filter { it.magnet != magnet }.toMutableList()
            cur.add(Bookmark(title, magnet, System.currentTimeMillis() / 1000))
            writeAtomicUnsafe(ctx, cur)
            Unit
        }
    }

    suspend fun add(ctx: Context, item: SearchItem) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cur = readUnsafe(ctx).filter { it.magnet != item.magnet }.toMutableList()
            cur.add(Bookmark(item.title, item.magnet, System.currentTimeMillis() / 1000))
            writeAtomicUnsafe(ctx, cur)
            Unit
        }
    }

    suspend fun removeByMagnet(ctx: Context, magnet: String) = withContext(Dispatchers.IO) {
        if (magnet.isBlank()) return@withContext
        mutex.withLock {
            val cur = readUnsafe(ctx).filter { it.magnet != magnet }
            writeAtomicUnsafe(ctx, cur)
            Unit
        }
    }

    suspend fun clear(ctx: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try { writeAtomicUnsafe(ctx, emptyList()) } catch (e: Exception) { Log.w("BookmarkStore", "clear failed: ${e.message}") }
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
