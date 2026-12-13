package com.garickbox.jecwebgo.util

object PosterUtil {
    private const val BASE = "https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/"
    fun posterUrl(poster: String): String {
        if (poster.isBlank()) return ""
        if (poster.startsWith("posters/")) return BASE + poster
        if (poster.startsWith("http")) return poster
        return ""
    }

    /** Бэкдроп: готовый URL, TMDB-путь (/...) или имя файла из posters_backdrops/ в ветке data. */
    fun backdropUrl(backdrop: String): String {
        if (backdrop.isBlank()) return ""
        if (backdrop.startsWith("http")) return backdrop
        if (backdrop.startsWith("/")) return "https://image.tmdb.org/t/p/w780$backdrop"
        return BASE + "posters_backdrops/" + backdrop
    }
}
