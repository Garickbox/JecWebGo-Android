package com.garickbox.jecwebgo.data

import com.garickbox.jecwebgo.data.network.TorrentItem
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class TorrentItemTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes Kinopoisk enriched fields from torrents json`() {
        val body = """[{"title":"Матрица","slogan":"Добро пожаловать в реальный мир","duration":136,"age_rating":"age16","countries":"США","rating_imdb":8.7,"rating":8.5,"kp_id":"301"}]"""
        val items = json.decodeFromString<List<TorrentItem>>(body)
        assertEquals(1, items.size)
        assertEquals("Добро пожаловать в реальный мир", items[0].slogan)
        assertEquals(136, items[0].duration)
        assertEquals("age16", items[0].age_rating)
        assertEquals("США", items[0].countries)
        assertEquals(8.7, items[0].rating_imdb, 0.001)
    }

    @Test
    fun `decodes alcopa-style backdrop trailer sequels next episode`() {
        val body = """[{"title":"Сериал","backdrop":"https://image.tmdb.org/t/p/w780/abc.jpg","trailer":"dQw4w9WgXcQ","sequels":[{"kp_id":"777","title":"Сиквел","year":"2027","relation":"SEQUEL"}],"next_episode":"S2E5 · Финал","next_episode_date":"2026-12-20"}]"""
        val items = json.decodeFromString<List<TorrentItem>>(body)
        assertEquals("dQw4w9WgXcQ", items[0].trailer)
        assertEquals(1, items[0].sequels.size)
        assertEquals("777", items[0].sequels[0].kp_id)
        assertEquals("2026-12-20", items[0].next_episode_date)
    }

    @Test
    fun `missing new fields default to empty for old cached json`() {
        val body = """[{"title":"Старый фильм","magnet":"magnet:?xt=urn:btih:abc"}]"""
        val items = json.decodeFromString<List<TorrentItem>>(body)
        assertEquals("", items[0].slogan)
        assertEquals(0, items[0].duration)
        assertEquals(0.0, items[0].rating_imdb, 0.001)
    }
}
