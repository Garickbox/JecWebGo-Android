package com.garickbox.jecwebgo.util

/**
 * Чистый парсер релизного имени торрента: тир качества и HDR-признак.
 * Нужно для бейджей в стиле Alcopa (4K / FHD / HD + HDR) на постерах:
 * агрегат считается по всем раздачам группы, а не по одной.
 */
object ReleaseQuality {
    private val RE_4K = Regex("""(2160p|\b4k\b|uhd)""")
    private val RE_1440 = Regex("""1440p""")
    private val RE_1080 = Regex("""1080p""")
    private val RE_720 = Regex("""720p""")
    private val RE_HDR = Regex("""(hdr10|hdr\+|dolby\s*vision|\bdovi\b|\bhdr\b)""")

    /** 4=2160p/4K, 3=1440p, 2=1080p, 1=720p, 0=прочее/неизвестно */
    fun tier(title: String): Int {
        val t = title.lowercase()
        return when {
            RE_4K.containsMatchIn(t) -> 4
            RE_1440.containsMatchIn(t) -> 3
            RE_1080.containsMatchIn(t) -> 2
            RE_720.containsMatchIn(t) -> 1
            else -> 0
        }
    }

    /** Короткий бейдж как у Alcopa: 4K / 1440p / FHD / HD */
    fun badge(tier: Int): String = when (tier) {
        4 -> "4K"
        3 -> "1440p"
        2 -> "FHD"
        1 -> "HD"
        else -> ""
    }

    fun isHdr(title: String): Boolean = RE_HDR.containsMatchIn(title.lowercase())
}
