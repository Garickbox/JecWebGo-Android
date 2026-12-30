package com.garickbox.jecwebgo.ui.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.lazy.itemsIndexed as lazyItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.garickbox.jecwebgo.data.download.DownloadRepository
import com.garickbox.jecwebgo.data.download.DownloadRequest
import com.garickbox.jecwebgo.data.model.GroupedTorrent
import com.garickbox.jecwebgo.data.network.TorrentItem
import com.garickbox.jecwebgo.data.store.Bookmark
import com.garickbox.jecwebgo.data.store.BookmarkStore
import com.garickbox.jecwebgo.data.store.PlayLogEntry
import com.garickbox.jecwebgo.data.store.PlayLogStore
import com.garickbox.jecwebgo.domain.TorrentFile
import com.garickbox.jecwebgo.domain.TorrentRepository
import com.garickbox.jecwebgo.ui.common.PlayActions
import com.garickbox.jecwebgo.ui.common.UpdatePromptDialog
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.TvCinema
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.handoff.TvCastDialog
import com.garickbox.jecwebgo.ui.player.PendingPlayer
import com.garickbox.jecwebgo.util.Helpers
import com.garickbox.jecwebgo.util.AppUpdater
import com.garickbox.jecwebgo.util.MagnetUtil
import com.garickbox.jecwebgo.util.TitleUtil
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URLEncoder

internal val PosterCardShape = RoundedCornerShape(14.dp)
internal val PosterCardBg = Color(0xFF121520)
internal val PosterBadgeShape = RoundedCornerShape(8.dp)
internal val PosterScrimBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.55f to Color.Transparent,
    1.0f to Color(0xD807080D)
)
internal val HeroHorizontalMelt = Brush.horizontalGradient(
    0.0f to Color(0xFF07080D),
    0.34f to Color(0xEC07080D),
    0.58f to Color(0x8807080D),
    0.84f to Color(0x2207080D),
    1.0f to Color.Transparent
)
internal val HeroVerticalMelt = Brush.verticalGradient(
    0.0f to Color(0x7007080D),
    0.22f to Color.Transparent,
    0.56f to Color.Transparent,
    0.85f to Color(0xBF07080D),
    1.0f to Color(0xFF07080D)
)
internal val DetailsHorizontalMelt = Brush.horizontalGradient(
    0.0f to Color(0xFF07080D),
    0.36f to Color(0xEE07080D),
    0.66f to Color(0x8807080D),
    1.0f to Color(0x1407080D)
)
internal val DetailsVerticalMelt = Brush.verticalGradient(
    0.0f to Color(0x4507080D),
    0.55f to Color.Transparent,
    0.86f to Color(0xD807080D),
    1.0f to Color(0xFF07080D)
)

internal enum class TvHomeFilter(val label: String) {
    ALL("Все"),
    CONTINUE("▶ Продолжить"),
    BOOKMARKS("🔖 Избранное"),
    MOVIE("Фильмы"),
    SERIAL("Сериалы"),
    ANIME("Аниме"),
    CARTOON("Мульты")
}

internal data class CinemaShelf(
    val id: String,
    val title: String,
    val items: List<GroupedTorrent>
)

internal fun posterUrl(poster: String): String {
    if (poster.isBlank()) return ""
    if (poster.startsWith("posters/"))
        return "https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/" + poster
    return "https://ai-jecweb.garickwot.workers.dev/img?url=" + URLEncoder.encode(poster, "UTF-8")
}

internal fun backdropUrl(backdrop: String): String {
    val u = com.garickbox.jecwebgo.util.PosterUtil.backdropUrl(backdrop)
    if (u.isBlank()) return ""
    if (u.startsWith("https://raw.githubusercontent.com")) return u
    return "https://ai-jecweb.garickwot.workers.dev/img?url=" + URLEncoder.encode(u, "UTF-8")
}

internal fun formatResumeMmSs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val sec = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Мягкая строка метаданных КиноПоиска: слоган + чипы (возраст, хронометраж, IMDb, страны). */
@Composable
internal fun KpMetaChips(g: GroupedTorrent) {
    val chips = buildList {
        if (g.nextEpisode.isNotBlank() || g.nextEpisodeDate.isNotBlank()) {
            val lbl = listOf(g.nextEpisode, g.nextEpisodeDate).filter { it.isNotBlank() }.joinToString(" · ")
            add("Новая серия: $lbl")
        }
        if (g.ageRating.isNotBlank()) add(g.ageRating.trim().removePrefix("age").trim())
        if (g.duration > 0) add(if (g.duration >= 60) "${g.duration / 60} ч ${g.duration % 60} мин" else "${g.duration} мин")
        if (g.ratingImdb > 0.0) add("IMDb %.1f".format(g.ratingImdb))
        if (g.countries.isNotBlank()) add(g.countries)
    }
    if (chips.isEmpty() && g.slogan.isBlank()) return
    Spacer(Modifier.height(6.dp))
    if (g.slogan.isNotBlank()) {
        Text(
            text = g.slogan,
            fontSize = 12.sp,
            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    if (chips.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chips.forEach { chip ->
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(chip, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

internal fun mediaTypeLabel(mediaType: String): String = when (mediaType) {
    "serial" -> "СЕРИАЛ"
    "anime" -> "АНИМЕ"
    "cartoon" -> "МУЛЬТ"
    "docu" -> "ДОК"
    "movie" -> "ФИЛЬМ"
    else -> ""
}


internal fun buildSpec(item: TorrentItem): String {
    val parts = mutableListOf<String>()
    val q = extractQuality(item.title)
    if (q.isNotBlank()) parts.add(q)
    val v = extractVoice(item.title)
    if (v.isNotBlank()) parts.add(v)
    if (item.size.isNotBlank()) parts.add(item.size)
    parts.add("▲ ${item.seeds}")
    return parts.joinToString(" · ")
}

internal fun extractVoice(title: String): String {
    val t = title.lowercase()
    return when {
        t.contains("jaskier") -> "MVO Jaskier"
        t.contains("moviedalen") -> "Dub MovieDalen"
        t.contains("селезень") -> "Dub Селезень"
        t.contains("hdrezka") -> "HDrezka"
        t.contains("new-team") -> "New-Team"
        t.contains("lostfilm") -> "LostFilm"
        t.contains("elektri4") || t.contains("elektri4ka") -> "ELEKTRI4KA"
        t.contains("domino") -> "DoMiNo"
        t.contains("exkinoray") -> "ExKinoRay"
        t.contains(" megapeer") -> "MegaPeer"
        t.contains(" дуб") -> "Дубляж"
        t.contains(" mvo") -> "MVO"
        t.contains(" avo") -> "AVO"
        else -> ""
    }
}

internal val QUALITY_REGEX = Regex("""(2160p|1080p|720p|480p|WEB-?DL|WEB-?Rip|BDRip|HDRip|HDTV|BluRay|4K|UHD|HEVC|AVC)""", RegexOption.IGNORE_CASE)
internal fun extractQuality(title: String): String {
    val m = QUALITY_REGEX.findAll(title)
        .map { it.value.uppercase() }.take(2).toList()
    return m.joinToString(" ")
}
