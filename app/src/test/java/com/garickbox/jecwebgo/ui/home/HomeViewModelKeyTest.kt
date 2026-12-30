package com.garickbox.jecwebgo.ui.home

import com.garickbox.jecwebgo.data.network.TorrentItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HomeViewModelKeyTest {

    private fun baseItem(
        magnet: String = "magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567",
        seeds: Int = 10,
        leeches: Int = 2,
        poster: String = "posters/1.jpg",
        backdrop: String = "https://img/bg.jpg",
        rating: Double = 7.5,
        nextEpisodeDate: String = "2026-12-30"
    ) = TorrentItem(
        title = "Movie",
        magnet = magnet,
        seeds = seeds,
        leeches = leeches,
        poster = poster,
        backdrop = backdrop,
        rating = rating,
        next_episode_date = nextEpisodeDate
    )

    @Test
    fun `computeDataKey is stable for identical lists`() {
        val list = listOf(baseItem())
        assertEquals(HomeViewModel.computeDataKey(list), HomeViewModel.computeDataKey(list.toList()))
    }

    @Test
    fun `computeDataKey changes when seeds or poster change without size change`() {
        val a = listOf(baseItem(seeds = 10, poster = "posters/1.jpg"))
        val b = listOf(baseItem(seeds = 25, poster = "posters/1.jpg"))
        val c = listOf(baseItem(seeds = 10, poster = "posters/2.jpg"))
        val d = listOf(baseItem(rating = 8.1))
        val e = listOf(baseItem(nextEpisodeDate = "2027-01-05"))

        val keyA = HomeViewModel.computeDataKey(a)
        assertNotEquals(keyA, HomeViewModel.computeDataKey(b))
        assertNotEquals(keyA, HomeViewModel.computeDataKey(c))
        assertNotEquals(keyA, HomeViewModel.computeDataKey(d))
        assertNotEquals(keyA, HomeViewModel.computeDataKey(e))
    }
}
