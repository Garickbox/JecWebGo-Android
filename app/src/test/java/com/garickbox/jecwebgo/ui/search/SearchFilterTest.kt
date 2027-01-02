package com.garickbox.jecwebgo.ui.search

import com.garickbox.jecwebgo.domain.model.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchFilterTest {

    @Test
    fun `parses english russian decimal and invalid size strings`() {
        assertEquals((1.4 * 1024 * 1024 * 1024).toLong(), parseSizeNameBytes("1.4 GB"))
        assertEquals((750L * 1024 * 1024), parseSizeNameBytes("750 MB"))
        assertEquals((2.1 * 1024 * 1024 * 1024).toLong(), parseSizeNameBytes("2,1 ГБ"))
        assertEquals((1024L * 1024 * 1024 * 1024), parseSizeNameBytes("1 ТБ"))
        assertEquals(512L * 1024L, parseSizeNameBytes("512 кб"))
        assertEquals(42L, parseSizeNameBytes("42 B"))
        assertEquals((2.1 * 1024 * 1024 * 1024).toLong(), parseSizeNameBytes("размер: 2,1 ГБ)"))
        assertEquals((750L * 1024 * 1024), parseSizeNameBytes("750 МБ, 1080p"))
        assertEquals(0L, parseSizeNameBytes("10 ГБайт"))
        assertEquals(0L, parseSizeNameBytes("200 батов"))
        assertEquals(0L, parseSizeNameBytes("неизвестно"))
        assertEquals(0L, parseSizeNameBytes(""))
    }

    @Test
    fun `filters out zero seeders and sorts by seeds size and year`() {
        val list = listOf(
            SearchItem(title = "Dead", relased = "2025", sizeName = "10 GB", pir = 0, magnet = "m1"),
            SearchItem(title = "Small New", relased = "2024", sizeName = "1,2 ГБ", pir = 20, magnet = "m2"),
            SearchItem(title = "Big Old", relased = "2019", sizeName = "8.5 GB", pir = 5, magnet = "m3"),
            SearchItem(title = "Mid Popular", relased = "2022", sizeName = "750 MB", pir = 120, magnet = "m4")
        )

        val bySeeds = filterAndSortSearchItems(list, hideZeroSeeds = true, sort = SearchSort.SEEDS)
        assertEquals(listOf("Mid Popular", "Small New", "Big Old"), bySeeds.map { it.title })

        val bySize = filterAndSortSearchItems(list, hideZeroSeeds = false, sort = SearchSort.SIZE)
        assertEquals(listOf("Dead", "Big Old", "Small New", "Mid Popular"), bySize.map { it.title })

        val byYear = filterAndSortSearchItems(list, hideZeroSeeds = true, sort = SearchSort.YEAR)
        assertEquals(listOf("Small New", "Mid Popular", "Big Old"), byYear.map { it.title })
    }
}
