package com.garickbox.jecwebgo.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TitleUtilTest {

    @Test
    fun `cleanTitle cuts at slash original title`() {
        assertEquals("Название", TitleUtil.cleanTitle("Название / Original Title"))
    }

    @Test
    fun `cleanTitle cuts year in parentheses and quality in brackets`() {
        assertEquals("Фильм", TitleUtil.cleanTitle("Фильм (2020) [1080p]"))
    }

    @Test
    fun `cleanTitle trims plain title`() {
        assertEquals("Просто фильм", TitleUtil.cleanTitle("  Просто фильм  "))
    }

    @Test
    fun `cleanTitle keeps leading parenthesised title intact`() {
        // Индекс " (" равен 0 — резать нечего, заголовок остаётся как есть
        assertEquals("(2020) Фильм", TitleUtil.cleanTitle("(2020) Фильм"))
    }

    @Test
    fun `mediaType maps russian categories`() {
        assertEquals("serial", TitleUtil.mediaType("Сериалы"))
        assertEquals("anime", TitleUtil.mediaType("Аниме"))
        assertEquals("cartoon", TitleUtil.mediaType("Мультипликация"))
        assertEquals("docu", TitleUtil.mediaType("Научно-популярное"))
        assertEquals("docu", TitleUtil.mediaType("Телевизор"))
        assertEquals("movie", TitleUtil.mediaType("Художественные фильмы"))
    }
}
