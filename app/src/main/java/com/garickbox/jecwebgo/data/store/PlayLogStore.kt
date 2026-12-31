package com.garickbox.jecwebgo.data.store

import android.content.Context
import android.util.Log
import com.garickbox.jecwebgo.util.writeAtomicText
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
    val duration: Long = 0L,
    val fileIndex: Int = 0,
    val fileName: String = "",
    val audioPref: String = "",
    val subPref: String = "",
    val playbackSpeed: Float = 1.0f,
    val audioDelayMs: Long = 0L,
    val spuDelayMs: Long = 0L,
    val watchedIndices: List<Int> = emptyList(),
    /** Позиции по каждой серии (fileIndex -> ms). Продолжить с места именно этой серии. */
    val episodePositions: Map<Int, Long> = emptyMap()
)

internal const val SUB_PREF_OFF = "__OFF__"

internal fun clampPlaybackSpeed(speed: Float): Float =
    if (speed.isNaN() || speed.isInfinite()) 1.0f else speed.coerceIn(0.5f, 2.0f)

internal fun mergePlayLogEntry(oldMatch: PlayLogEntry?, entry: PlayLogEntry): PlayLogEntry {
    val mergedMagnet = entry.magnet.ifBlank { oldMatch?.magnet.orEmpty() }
    val mergedAudio = entry.audioPref.ifBlank { oldMatch?.audioPref.orEmpty() }
    val mergedSub = entry.subPref.ifBlank { oldMatch?.subPref.orEmpty() }
    val incomingSpeed = clampPlaybackSpeed(entry.playbackSpeed)
    val oldSpeed = clampPlaybackSpeed(oldMatch?.playbackSpeed ?: 1.0f)
    val mergedSpeed = if (incomingSpeed != 1.0f) incomingSpeed else oldSpeed
    val mergedAudioDelay = if (entry.audioDelayMs != 0L) entry.audioDelayMs else (oldMatch?.audioDelayMs ?: 0L)
    val mergedSpuDelay = if (entry.spuDelayMs != 0L) entry.spuDelayMs else (oldMatch?.spuDelayMs ?: 0L)
    val effFileIndex = if (entry.fileIndex > 0) entry.fileIndex else (oldMatch?.fileIndex ?: 0)
    val effFileName = entry.fileName.ifBlank {
        if (effFileIndex == (oldMatch?.fileIndex ?: 0)) oldMatch?.fileName.orEmpty() else ""
    }

    // Не обнуляем прогресс при повторном открытии той же серии/фильма с position=0
    val sameEpisode = oldMatch != null && (effFileIndex <= 0 || oldMatch.fileIndex <= 0 || effFileIndex == oldMatch.fileIndex)
    val effPos = if (entry.position <= 0L && entry.duration <= 0L && sameEpisode) oldMatch!!.position else entry.position
    val effDur = if (entry.duration <= 0L && sameEpisode) (oldMatch?.duration ?: 0L) else entry.duration

    // Позиции по сериям: переживают смену серии в том же торренте
    val posMap = LinkedHashMap<Int, Long>()
    oldMatch?.episodePositions?.forEach { (k, v) -> if (k > 0 && v > 60_000L) posMap[k] = v }
    if (posMap.isEmpty() && oldMatch != null && oldMatch.fileIndex > 0 && oldMatch.position > 60_000L) {
        posMap[oldMatch.fileIndex] = oldMatch.position
    }
    if (effFileIndex > 0) {
        val finishedEp = effDur > 0L && effPos >= (effDur * 0.95).toLong()
        if (effPos > 60_000L && !finishedEp) posMap[effFileIndex] = effPos else if (finishedEp) posMap.remove(effFileIndex)
    }

    val watchedSet = LinkedHashSet<Int>()
    oldMatch?.watchedIndices?.forEach { if (it > 0) watchedSet.add(it) }
    entry.watchedIndices.forEach { if (it > 0) watchedSet.add(it) }
    if (effFileIndex > 0 && effDur > 0L && effPos >= (effDur * 0.88).toLong()) {
        watchedSet.add(effFileIndex)
    }

    return entry.copy(
        magnet = mergedMagnet,
        position = effPos,
        duration = effDur,
        fileIndex = effFileIndex,
        fileName = effFileName,
        audioPref = mergedAudio,
        subPref = mergedSub,
        playbackSpeed = mergedSpeed,
        audioDelayMs = mergedAudioDelay,
        spuDelayMs = mergedSpuDelay,
        watchedIndices = watchedSet.toList(),
        episodePositions = posMap
    )
}

object PlayLogStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val mutex = Mutex()
    private fun file(ctx: Context) = File(ctx.filesDir, "play_log.json")

    private fun readUnsafe(ctx: Context): List<PlayLogEntry> = try {
        val f = file(ctx)
        if (!f.exists()) emptyList()
        else {
            val txt = f.readText()
            if (txt.isBlank()) emptyList() else json.decodeFromString<List<PlayLogEntry>>(txt)
        }
    } catch (e: Exception) {
        Log.e("JecWeb", "playLog.load fail: ${e.message}")
        emptyList()
    }

    private fun writeAtomicUnsafe(ctx: Context, items: List<PlayLogEntry>) {
        writeAtomicText(file(ctx), json.encodeToString<List<PlayLogEntry>>(items))
    }

    private fun matchesEntry(old: PlayLogEntry, targetMagnet: String, targetHash: String): Boolean {
        val sameMagnet = targetMagnet.isNotBlank() && old.magnet == targetMagnet
        val sameHash = targetHash.isNotBlank() && old.hash.equals(targetHash, ignoreCase = true)
        return sameMagnet || sameHash
    }

    suspend fun list(ctx: Context): List<PlayLogEntry> = withContext(Dispatchers.IO) {
        mutex.withLock { readUnsafe(ctx) }
    }

    suspend fun findMatch(ctx: Context, magnet: String, hash: String): PlayLogEntry? = withContext(Dispatchers.IO) {
        mutex.withLock {
            readUnsafe(ctx).lastOrNull { matchesEntry(it, magnet, hash) }
        }
    }

    suspend fun add(ctx: Context, entry: PlayLogEntry, limit: Int = 100) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val existing = readUnsafe(ctx)
            val oldMatch = existing.lastOrNull { matchesEntry(it, entry.magnet, entry.hash) }
                ?: if (entry.magnet.isBlank() && entry.hash.isNotBlank()) {
                    existing.firstOrNull { it.hash.equals(entry.hash, ignoreCase = true) }
                } else null

            val enriched = mergePlayLogEntry(oldMatch, entry)

            val cur = existing.filter { old -> !matchesEntry(old, enriched.magnet, enriched.hash) }.toMutableList()
            cur.add(enriched)
            if (cur.size > limit) cur.subList(0, cur.size - limit).clear()
            writeAtomicUnsafe(ctx, cur)
            Unit
        }
    }

    suspend fun updateAudioPref(ctx: Context, magnet: String, hash: String, audioPref: String) = withContext(Dispatchers.IO) {
        if (audioPref.isBlank() || (magnet.isBlank() && hash.isBlank())) return@withContext
        mutex.withLock {
            val existing = readUnsafe(ctx).toMutableList()
            val idx = existing.indexOfLast { matchesEntry(it, magnet, hash) }
            if (idx >= 0) {
                existing[idx] = existing[idx].copy(audioPref = audioPref)
                writeAtomicUnsafe(ctx, existing)
            }
            Unit
        }
    }

    suspend fun updateSubPref(ctx: Context, magnet: String, hash: String, subPref: String) = withContext(Dispatchers.IO) {
        if (subPref.isBlank() || (magnet.isBlank() && hash.isBlank())) return@withContext
        mutex.withLock {
            val existing = readUnsafe(ctx).toMutableList()
            val idx = existing.indexOfLast { matchesEntry(it, magnet, hash) }
            if (idx >= 0) {
                existing[idx] = existing[idx].copy(subPref = subPref)
                writeAtomicUnsafe(ctx, existing)
            }
            Unit
        }
    }

    suspend fun updatePlaybackSpeed(ctx: Context, magnet: String, hash: String, playbackSpeed: Float) = withContext(Dispatchers.IO) {
        if (magnet.isBlank() && hash.isBlank()) return@withContext
        val clamped = clampPlaybackSpeed(playbackSpeed)
        mutex.withLock {
            val existing = readUnsafe(ctx).toMutableList()
            val idx = existing.indexOfLast { matchesEntry(it, magnet, hash) }
            if (idx >= 0) {
                existing[idx] = existing[idx].copy(playbackSpeed = clamped)
                writeAtomicUnsafe(ctx, existing)
            }
            Unit
        }
    }

    suspend fun updateDelays(ctx: Context, magnet: String, hash: String, audioDelayMs: Long? = null, spuDelayMs: Long? = null) = withContext(Dispatchers.IO) {
        if (magnet.isBlank() && hash.isBlank()) return@withContext
        mutex.withLock {
            val existing = readUnsafe(ctx).toMutableList()
            val idx = existing.indexOfLast { matchesEntry(it, magnet, hash) }
            if (idx >= 0) {
                existing[idx] = existing[idx].copy(
                    audioDelayMs = audioDelayMs ?: existing[idx].audioDelayMs,
                    spuDelayMs = spuDelayMs ?: existing[idx].spuDelayMs
                )
                writeAtomicUnsafe(ctx, existing)
            }
            Unit
        }
    }

    suspend fun removeMatch(ctx: Context, magnet: String, hash: String) = withContext(Dispatchers.IO) {
        if (magnet.isBlank() && hash.isBlank()) return@withContext
        mutex.withLock {
            val cur = readUnsafe(ctx).filter { old -> !matchesEntry(old, magnet, hash) }
            writeAtomicUnsafe(ctx, cur)
            Unit
        }
    }

    suspend fun clear(ctx: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try { writeAtomicUnsafe(ctx, emptyList()) } catch (e: Exception) { Log.w("PlayLogStore", "clear failed: ${e.message}") }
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
