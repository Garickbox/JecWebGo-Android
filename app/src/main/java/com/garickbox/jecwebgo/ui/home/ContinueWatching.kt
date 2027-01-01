package com.garickbox.jecwebgo.ui.home

import com.garickbox.jecwebgo.data.store.PlayLogEntry
import com.garickbox.jecwebgo.util.TitleUtil

internal data class ContinueWatchingItem(
    val entry: PlayLogEntry,
    val title: String,
    val progress: Float,
    val progressPercent: Int,
    val remainingMinutes: Int,
    val remainingLabel: String,
    val episodeLabel: String
)

private const val MIN_CONTINUE_POSITION_MS = 30_000L
private const val FINISHED_RATIO = 0.88
private val EPISODE_NAME_RE = Regex("""(?i)(s\d{1,2}\s*e\d{1,3}|\b\d{1,2}x\d{1,3}\b|сери[яи]\s*\d+|\bep\.?\s*\d+\b)""")
private val BTIH_RE = Regex("""(?i)xt=urn:btih:([a-z0-9]+)""")

internal fun continueKeyOf(entry: PlayLogEntry): String {
    val hash = entry.hash.trim().lowercase()
    if (hash.isNotBlank()) return hash
    val magnet = entry.magnet.trim()
    BTIH_RE.find(magnet)?.groupValues?.getOrNull(1)?.lowercase()?.takeIf { it.isNotBlank() }?.let { return it }
    return magnet.lowercase()
}

internal fun isPlayableContinueEntry(
    entry: PlayLogEntry,
    playableHashes: Set<String> = emptySet()
): Boolean {
    if (entry.magnet.trim().startsWith("magnet:", ignoreCase = true)) return true
    val hash = entry.hash.trim().lowercase()
    return hash.isNotBlank() && hash in playableHashes
}

internal fun formatRemainingLabel(minutes: Int): String {
    if (minutes <= 0) return ""
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "осталось $h ч $m мин"
        h > 0 -> "осталось $h ч"
        else -> "осталось $m мин"
    }
}

internal fun isLikelySeriesLog(entry: PlayLogEntry): Boolean =
    entry.fileIndex > 1 ||
        entry.episodePositions.size > 1 ||
        entry.watchedIndices.size > 1 ||
        EPISODE_NAME_RE.containsMatchIn(entry.fileName)

internal fun buildContinueWatching(
    entries: List<PlayLogEntry>,
    limit: Int = 10,
    playableHashes: Set<String> = emptySet()
): List<ContinueWatchingItem> {
    if (entries.isEmpty() || limit <= 0) return emptyList()

    val bestByKey = LinkedHashMap<String, PlayLogEntry>()
    for (entry in entries) {
        if (!isPlayableContinueEntry(entry, playableHashes)) continue
        val key = continueKeyOf(entry)
        if (key.isBlank()) continue
        val prev = bestByKey[key]
        if (prev == null || entry.time >= prev.time) {
            bestByKey[key] = entry
        }
    }

    val result = mutableListOf<ContinueWatchingItem>()
    for (entry in bestByKey.values) {
        if (entry.position <= MIN_CONTINUE_POSITION_MS) continue
        val dur = entry.duration
        val finished = dur > 0L && entry.position >= (dur * FINISHED_RATIO).toLong()
        if (finished && !isLikelySeriesLog(entry)) continue

        val rawProgress = if (dur > 0L) (entry.position.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
        val progressPct = (rawProgress * 100f).toInt().coerceIn(0, 100)
        val remMin = if (dur > 0L && entry.position < dur) {
            ((dur - entry.position) / 60_000L).toInt().coerceAtLeast(1)
        } else 0
        val epLabel = when {
            finished && isLikelySeriesLog(entry) ->
                if (entry.fileIndex > 0) "Серия ${entry.fileIndex} ✓ · далее" else "Далее"
            entry.fileName.isNotBlank() && isLikelySeriesLog(entry) ->
                entry.fileName.substringBeforeLast('.').take(36)
            entry.fileIndex > 1 -> "Серия ${entry.fileIndex}"
            else -> ""
        }

        result.add(
            ContinueWatchingItem(
                entry = entry,
                title = TitleUtil.cleanTitle(entry.title).ifBlank { entry.title },
                progress = rawProgress,
                progressPercent = progressPct,
                remainingMinutes = remMin,
                remainingLabel = if (finished) "" else formatRemainingLabel(remMin),
                episodeLabel = epLabel
            )
        )
    }

    return result
        .sortedByDescending { it.entry.time }
        .take(limit)
}
