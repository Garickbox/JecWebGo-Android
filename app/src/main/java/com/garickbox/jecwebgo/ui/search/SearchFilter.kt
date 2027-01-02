package com.garickbox.jecwebgo.ui.search

import com.garickbox.jecwebgo.domain.model.SearchItem

enum class SearchSort(val label: String) {
    SEEDS("По сидам"),
    SIZE("По размеру"),
    YEAR("По году")
}

private val SIZE_RE = Regex("""(\d+(?:[.,]\d+)?)\s*(tb|тб|gb|гб|mb|мб|kb|кб|b|б)(?![\p{L}\p{Nd}])""", RegexOption.IGNORE_CASE)
private val YEAR_RE = Regex("""\b(19|20)\d{2}\b""")

internal fun parseSizeNameBytes(sizeName: String): Long {
    if (sizeName.isBlank()) return 0L
    val match = SIZE_RE.find(sizeName.trim()) ?: return 0L
    val num = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
    if (num <= 0.0 || num.isNaN() || num.isInfinite()) return 0L
    val unit = match.groupValues[2].lowercase()
    val mul = when (unit) {
        "tb", "тб" -> 1024.0 * 1024.0 * 1024.0 * 1024.0
        "gb", "гб" -> 1024.0 * 1024.0 * 1024.0
        "mb", "мб" -> 1024.0 * 1024.0
        "kb", "кб" -> 1024.0
        "b", "б" -> 1.0
        else -> return 0L
    }
    return (num * mul).toLong()
}

internal fun extractReleaseYear(relased: String): Int {
    if (relased.isBlank()) return 0
    return YEAR_RE.find(relased)?.value?.toIntOrNull()
        ?: relased.trim().toIntOrNull()
        ?: 0
}

internal fun filterAndSortSearchItems(
    items: List<SearchItem>,
    hideZeroSeeds: Boolean,
    sort: SearchSort
): List<SearchItem> {
    if (items.isEmpty()) return emptyList()
    val filtered = if (hideZeroSeeds) items.filter { it.pir > 0 } else items
    return when (sort) {
        SearchSort.SEEDS -> filtered.sortedWith(
            compareByDescending<SearchItem> { it.pir }
                .thenByDescending { it.quality }
                .thenByDescending { if (it.size > 0L) it.size else parseSizeNameBytes(it.sizeName) }
        )
        SearchSort.SIZE -> filtered.sortedWith(
            compareByDescending<SearchItem> { if (it.size > 0L) it.size else parseSizeNameBytes(it.sizeName) }
                .thenByDescending { it.pir }
        )
        SearchSort.YEAR -> filtered.sortedWith(
            compareByDescending<SearchItem> { extractReleaseYear(it.relased) }
                .thenByDescending { it.pir }
        )
    }
}
