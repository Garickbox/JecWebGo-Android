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

private val PosterCardShape = RoundedCornerShape(14.dp)
private val PosterCardBg = Color(0xFF121520)
private val PosterBadgeShape = RoundedCornerShape(8.dp)
private val PosterScrimBrush = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.55f to Color.Transparent,
    1.0f to Color(0xD807080D)
)
private val HeroHorizontalMelt = Brush.horizontalGradient(
    0.0f to Color(0xFF07080D),
    0.34f to Color(0xEC07080D),
    0.58f to Color(0x8807080D),
    0.84f to Color(0x2207080D),
    1.0f to Color.Transparent
)
private val HeroVerticalMelt = Brush.verticalGradient(
    0.0f to Color(0x7007080D),
    0.22f to Color.Transparent,
    0.56f to Color.Transparent,
    0.85f to Color(0xBF07080D),
    1.0f to Color(0xFF07080D)
)
private val DetailsHorizontalMelt = Brush.horizontalGradient(
    0.0f to Color(0xFF07080D),
    0.36f to Color(0xEE07080D),
    0.66f to Color(0x8807080D),
    1.0f to Color(0x1407080D)
)
private val DetailsVerticalMelt = Brush.verticalGradient(
    0.0f to Color(0x4507080D),
    0.55f to Color.Transparent,
    0.86f to Color(0xD807080D),
    1.0f to Color(0xFF07080D)
)

private enum class TvHomeFilter(val label: String) {
    ALL("Все"),
    CONTINUE("▶ Продолжить"),
    BOOKMARKS("🔖 Избранное"),
    MOVIE("Фильмы"),
    SERIAL("Сериалы"),
    ANIME("Аниме"),
    CARTOON("Мульты")
}

private data class CinemaShelf(
    val id: String,
    val title: String,
    val items: List<GroupedTorrent>
)

private fun posterUrl(poster: String): String {
    if (poster.isBlank()) return ""
    if (poster.startsWith("posters/"))
        return "https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/" + poster
    return "https://ai-jecweb.garickwot.workers.dev/img?url=" + URLEncoder.encode(poster, "UTF-8")
}

private fun backdropUrl(backdrop: String): String {
    val u = com.garickbox.jecwebgo.util.PosterUtil.backdropUrl(backdrop)
    if (u.isBlank()) return ""
    if (u.startsWith("https://raw.githubusercontent.com")) return u
    return "https://ai-jecweb.garickwot.workers.dev/img?url=" + URLEncoder.encode(u, "UTF-8")
}

private fun formatResumeMmSs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val sec = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Мягкая строка метаданных КиноПоиска: слоган + чипы (возраст, хронометраж, IMDb, страны). */
@Composable
private fun KpMetaChips(g: GroupedTorrent) {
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

private fun mediaTypeLabel(mediaType: String): String = when (mediaType) {
    "serial" -> "СЕРИАЛ"
    "anime" -> "АНИМЕ"
    "cartoon" -> "МУЛЬТ"
    "docu" -> "ДОК"
    "movie" -> "ФИЛЬМ"
    else -> ""
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSearch: (String) -> Unit,
    tvRefreshNonce: Int = 0,
    isTv: Boolean = false,
    isLowRam: Boolean = false,
    contentFocusRequester: FocusRequester? = null,
    vm: HomeViewModel = viewModel(),
    onDetailOpenChange: (Boolean) -> Unit = {}
) {
    val s by vm.state.collectAsState()
    val pendingPlayer by PendingPlayer.data.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val localContentFocus = remember { FocusRequester() }
    val topDownFocusTarget = contentFocusRequester ?: localContentFocus
    val shelfFirstFocus = remember { FocusRequester() }
    val catalogFirstCardFocus = remember { FocusRequester() }
    val shelvesListState = rememberLazyListState()
    val catalogGridState = rememberLazyGridState()
    var didAutoFocusTv by remember { mutableStateOf(false) }

    var viewCatalogGrid by remember { mutableStateOf(false) }
    var activeFilter by remember { mutableStateOf(TvHomeFilter.ALL) }

    var pendingFocusGroup by remember { mutableStateOf<GroupedTorrent?>(null) }
    var focusedGroup by remember { mutableStateOf<GroupedTorrent?>(null) }
    // Debounced copy driving the hero banner: D-pad bursts across shelves
    // otherwise queue a full-size poster decode (+crossfade) per step.
    var heroGroup by remember { mutableStateOf<GroupedTorrent?>(null) }

    var playLogs by remember { mutableStateOf<List<PlayLogEntry>>(emptyList()) }
    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
    var userDataNonce by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<GroupedTorrent?>(null) }
    LaunchedEffect(selected) { onDetailOpenChange(selected != null) }
    DisposableEffect(Unit) { onDispose { onDetailOpenChange(false) } }

    BackHandler(enabled = isTv && viewCatalogGrid && selected == null) {
        viewCatalogGrid = false
    }

    LaunchedEffect(tvRefreshNonce) {
        if (tvRefreshNonce > 0) vm.refresh()
    }

    // No `selected` key: opening/closing details does not change the stores;
    // play-log/bookmark writes already bump userDataNonce or close the player.
    LaunchedEffect(isTv, pendingPlayer == null, tvRefreshNonce, userDataNonce) {
        if (isTv) {
            playLogs = runCatching { PlayLogStore.list(ctx).reversed() }.getOrDefault(emptyList())
            bookmarks = runCatching { BookmarkStore.list(ctx).reversed() }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(pendingFocusGroup) {
        val next = pendingFocusGroup ?: return@LaunchedEffect
        delay(85)
        focusedGroup = next
    }

    val bookmarkedMagnets = remember(bookmarks) {
        bookmarks.map { it.magnet }.filter { it.isNotBlank() }.toSet()
    }

    val playLogByMagnetOrHash = remember(playLogs) {
        val mMap = HashMap<String, PlayLogEntry>()
        val hMap = HashMap<String, PlayLogEntry>()
        for (p in playLogs) {
            if (p.magnet.isNotBlank() && !mMap.containsKey(p.magnet)) mMap[p.magnet] = p
            if (p.hash.isNotBlank() && !hMap.containsKey(p.hash.lowercase())) hMap[p.hash.lowercase()] = p
        }
        mMap to hMap
    }

    fun matchLogForGroup(g: GroupedTorrent): PlayLogEntry? {
        val (mMap, hMap) = playLogByMagnetOrHash
        for (item in g.items) {
            mMap[item.magnet]?.let { return it }
            val h = MagnetUtil.hashOf(item.magnet).lowercase()
            if (h.isNotBlank()) hMap[h]?.let { return it }
        }
        return null
    }

    fun isGroupBookmarked(g: GroupedTorrent): Boolean = g.items.any { it.magnet in bookmarkedMagnets }

    fun toggleBookmarkGroup(g: GroupedTorrent) {
        val primary = g.items.maxByOrNull { it.seeds } ?: g.items.firstOrNull() ?: return
        scope.launch {
            if (isGroupBookmarked(g)) {
                for (it in g.items) {
                    if (it.magnet in bookmarkedMagnets) BookmarkStore.removeByMagnet(ctx, it.magnet)
                }
                ctx.toast("Убрано из избранного")
            } else {
                BookmarkStore.addRaw(ctx, g.cleanTitle, primary.magnet)
                ctx.toast("Добавлено в избранное: ${g.cleanTitle}")
            }
            userDataNonce++
        }
    }

    fun smartPlayGroup(g: GroupedTorrent) {
        val log = matchLogForGroup(g)
        val matchedItem = if (log != null) {
            g.items.firstOrNull {
                it.magnet == log.magnet || (log.hash.isNotBlank() && MagnetUtil.hashOf(it.magnet).equals(log.hash, true))
            }
        } else null
        val chosen = matchedItem ?: g.items.sortedByDescending { it.seeds }.firstOrNull() ?: return
        // preferredFileIndex НЕ передаём: внутри playPhone сам найдёт серию/позицию по логу.
        // Чужой fileIndex (раздача в группе не совпала с логом) указал бы на неверную серию
        // и отключил авто-переход к следующей после досмотренной.
        PlayActions.playPhone(ctx, scope, chosen.magnet, chosen.title, chosen.poster, chosen.description)
    }

    val continueGroups = remember(s.items, isTv, playLogs) {
        if (!isTv) return@remember emptyList()
        val out = mutableListOf<GroupedTorrent>()
        val seenKeys = HashSet<String>()
        for (log in playLogs) {
            val keyId = log.magnet.ifBlank { log.hash }
            if (keyId.isBlank() || !seenKeys.add(keyId)) continue
            val matched = s.items.firstOrNull { g ->
                g.items.any { it.magnet == log.magnet || (log.hash.isNotBlank() && MagnetUtil.hashOf(it.magnet).equals(log.hash, true)) }
            }
            if (matched != null) {
                out.add(matched)
            } else if (log.magnet.startsWith("magnet:")) {
                val synthetic = TorrentItem(
                    title = log.title,
                    magnet = log.magnet,
                    category = if (log.fileIndex > 1) "serial" else "movie"
                )
                out.add(
                    GroupedTorrent(
                        cleanTitle = TitleUtil.cleanTitle(log.title),
                        year = "",
                        poster = "",
                        rating = 0.0,
                        genre = log.fileName.takeIf { it.isNotBlank() } ?: "Из истории",
                        description = "",
                        director = "",
                        actors = "",
                        mediaType = if (log.fileIndex > 1) "serial" else "movie",
                        items = listOf(synthetic)
                    )
                )
            }
        }
        out
    }

    val bookmarkGroups = remember(s.items, isTv, bookmarks) {
        if (!isTv) return@remember emptyList()
        val out = mutableListOf<GroupedTorrent>()
        val seen = HashSet<String>()
        for (b in bookmarks) {
            if (b.magnet.isBlank() || !seen.add(b.magnet)) continue
            val matched = s.items.firstOrNull { g -> g.items.any { it.magnet == b.magnet } }
            if (matched != null) {
                out.add(matched)
            } else {
                val synthetic = TorrentItem(title = b.title, magnet = b.magnet)
                out.add(
                    GroupedTorrent(
                        cleanTitle = TitleUtil.cleanTitle(b.title),
                        year = "",
                        poster = "",
                        rating = 0.0,
                        genre = "Избранное",
                        description = "",
                        director = "",
                        actors = "",
                        mediaType = "movie",
                        items = listOf(synthetic)
                    )
                )
            }
        }
        out
    }

    // ALPAC «Что вышло»: diff текущего каталога со снимком прошлого запуска (по magnet)
    var whatsNewGroups by remember { mutableStateOf<List<GroupedTorrent>>(emptyList()) }
    LaunchedEffect(s.items) {
        if (s.items.isEmpty()) return@LaunchedEffect
        val curKeys = s.items.flatMap { g -> g.items.map { it.magnet } }.toSet()
        val f = java.io.File(ctx.filesDir, "catalog_snapshot_keys.txt")
        val prev = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { if (f.exists()) f.readLines().toSet() else emptySet<String>() }.getOrDefault(emptySet())
        }
        if (prev.isNotEmpty()) {
            whatsNewGroups = s.items.filter { g -> g.items.any { it.magnet !in prev } }.take(28)
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { f.writeText(curKeys.joinToString("\n")) }
        }
    }

    val cinemaShelves = remember(s.items, isTv, continueGroups, bookmarkGroups, whatsNewGroups) {
        if (!isTv || s.items.isEmpty()) return@remember emptyList()
        val shelves = mutableListOf<CinemaShelf>()
        if (continueGroups.isNotEmpty()) {
            shelves.add(CinemaShelf("continue", "Продолжить просмотр", continueGroups.take(24)))
        }
        if (bookmarkGroups.isNotEmpty()) {
            shelves.add(CinemaShelf("bookmarks", "Избранное", bookmarkGroups.take(24)))
        }
        val popular = s.items
            .sortedByDescending { (it.rating * 12.0) + it.maxSeeds.coerceAtMost(200) * 0.15 }
            .take(28)
        if (popular.isNotEmpty()) shelves.add(CinemaShelf("popular", "Сейчас популярно", popular))

        // ALPAC-полки: считаются из уже загруженного каталога, сервер не нужен
        val curYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val newWithSeeds = s.items
            .filter { (it.year.toIntOrNull() ?: 0) >= curYear - 1 && it.maxSeeds >= 5 }
            .sortedWith(compareByDescending<GroupedTorrent> { it.year.toIntOrNull() ?: 0 }.thenByDescending { it.maxSeeds })
            .take(28)
        if (newWithSeeds.isNotEmpty()) shelves.add(CinemaShelf("new_seeds", "Новинки с сидами", newWithSeeds))

        val topRated = s.items
            .filter { it.rating >= 7.0 }
            .sortedByDescending { it.rating }
            .take(28)
        if (topRated.isNotEmpty()) shelves.add(CinemaShelf("top_rated", "Топ по рейтингу", topRated))

        if (whatsNewGroups.isNotEmpty()) shelves.add(CinemaShelf("whats_new", "Что вышло", whatsNewGroups))

        // Премьеры по уже сохранённым датам следующих серий (календарь в духе ALPAC, без сервера)
        val upcoming = s.items
            .filter { it.nextEpisodeDate.isNotBlank() }
            .sortedBy { it.nextEpisodeDate }
            .take(28)
        if (upcoming.isNotEmpty()) shelves.add(CinemaShelf("upcoming", "Скоро по сериям", upcoming))

        val movies = s.items.filter { it.mediaType == "movie" }.take(36)
        if (movies.isNotEmpty()) shelves.add(CinemaShelf("movies", "Фильмы", movies))

        val serials = s.items.filter { it.mediaType == "serial" }.take(36)
        if (serials.isNotEmpty()) shelves.add(CinemaShelf("serials", "Сериалы", serials))

        val anime = s.items.filter { it.mediaType == "anime" }.take(36)
        if (anime.isNotEmpty()) shelves.add(CinemaShelf("anime", "Аниме", anime))

        val cartoons = s.items.filter { it.mediaType == "cartoon" }.take(36)
        if (cartoons.isNotEmpty()) shelves.add(CinemaShelf("cartoons", "Мультфильмы и семейное", cartoons))

        shelves
    }

    val displayGridItems = remember(s.items, isTv, activeFilter, continueGroups, bookmarkGroups) {
        if (!isTv) return@remember s.items
        when (activeFilter) {
            TvHomeFilter.ALL -> s.items
            TvHomeFilter.CONTINUE -> continueGroups
            TvHomeFilter.BOOKMARKS -> bookmarkGroups
            TvHomeFilter.MOVIE -> s.items.filter { it.mediaType == "movie" }
            TvHomeFilter.SERIAL -> s.items.filter { it.mediaType == "serial" }
            TvHomeFilter.ANIME -> s.items.filter { it.mediaType == "anime" }
            TvHomeFilter.CARTOON -> s.items.filter { it.mediaType == "cartoon" }
        }
    }

    LaunchedEffect(focusedGroup) {
        if (!isTv) {
            heroGroup = focusedGroup
            return@LaunchedEffect
        }
        // Focus churn while sweeping a shelf: only settle the hero once the
        // remote rests, so Coil decodes one poster instead of a storm.
        delay(180)
        heroGroup = focusedGroup
    }

    LaunchedEffect(isTv, s.loading, cinemaShelves.isNotEmpty()) {
        if (isTv && !s.loading && s.items.isNotEmpty()) {
            if (focusedGroup == null) {
                focusedGroup = cinemaShelves.firstOrNull()?.items?.firstOrNull() ?: s.items.firstOrNull()
            }
            if (!didAutoFocusTv) {
                didAutoFocusTv = true
                delay(90)
                runCatching { topDownFocusTarget.requestFocus() }
            }
        }
    }

    // При переключении между полками и каталогом — всегда возвращаем фокус на верхнюю активную строку
    LaunchedEffect(viewCatalogGrid, isTv) {
        if (isTv && !s.loading && s.items.isNotEmpty() && didAutoFocusTv) {
            delay(80)
            runCatching { topDownFocusTarget.requestFocus() }
        }
    }

    var noNet by remember { mutableStateOf(false) }
    var netCheckKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(netCheckKey) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = if (net != null) cm.getNetworkCapabilities(net) else null
        noNet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true
    }

    val homeLifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(homeLifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (s.items.isEmpty()) vm.load()
                if (isTv) userDataNonce++
            }
        }
        homeLifecycle.lifecycle.addObserver(obs)
        onDispose { homeLifecycle.lifecycle.removeObserver(obs) }
    }

    if (isTv) {
        Box(Modifier.fillMaxSize().background(TvCinema.Bg)) {
            when {
                s.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    CircularProgressIndicator(color = TvCinema.Accent)
                }
                s.items.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.error ?: "База раздач пока пуста", color = TvCinema.Muted, fontSize = 15.sp)
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { vm.refresh() },
                            colors = ButtonDefaults.buttonColors(containerColor = TvCinema.Accent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .focusRequester(topDownFocusTarget)
                                .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 14.dp, liteMode = isLowRam)
                        ) { Text("Загрузить каталог", fontWeight = FontWeight.Bold) }
                    }
                }
                viewCatalogGrid -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(top = 64.dp)
                    ) {
                        val hasGridItems = displayGridItems.isNotEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusGroup()
                                .padding(horizontal = 24.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .focusRequester(topDownFocusTarget)
                                    .then(if (hasGridItems) Modifier.focusProperties { down = catalogFirstCardFocus } else Modifier)
                                    .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 18.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(TvCinema.SurfaceRaised)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { viewCatalogGrid = false }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("← Полки", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            LazyRow(
                                modifier = Modifier.weight(1f).focusGroup(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                lazyItems(TvHomeFilter.values().toList(), key = { it.name }) { flt ->
                                    val isSel = activeFilter == flt
                                    var chipFocused by remember { mutableStateOf(false) }
                                    Box(
                                        modifier = Modifier
                                            .height(36.dp)
                                            .onFocusChanged { chipFocused = it.hasFocus }
                                            .then(if (hasGridItems) Modifier.focusProperties { down = catalogFirstCardFocus } else Modifier)
                                            .tvFocusable(
                                                focusedBorderColor = if (isSel) TvCinema.Accent else Color.White,
                                                cornerRadius = 18.dp,
                                                borderWidth = 3.dp,
                                                liteMode = isLowRam
                                            )
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(
                                                when {
                                                    isSel -> Color.White
                                                    chipFocused -> TvCinema.SurfaceRaised
                                                    else -> TvCinema.Surface
                                                }
                                            )
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) { activeFilter = flt }
                                            .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = flt.label,
                                            color = when {
                                                isSel -> Color(0xFF0B0D14)
                                                chipFocused -> Color.White
                                                else -> Color(0xFFD2D7E5)
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel || chipFocused) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Text(
                                "${displayGridItems.size}",
                                color = TvCinema.Muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (displayGridItems.isEmpty()) {
                            Box(Modifier.fillMaxSize(), Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("В этой категории пока пусто", color = TvCinema.Muted, fontSize = 14.sp)
                                    Spacer(Modifier.height(10.dp))
                                    Button(
                                        onClick = { activeFilter = TvHomeFilter.ALL },
                                        colors = ButtonDefaults.buttonColors(containerColor = TvCinema.Accent),
                                        modifier = Modifier.tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, liteMode = isLowRam)
                                    ) { Text("Показать все") }
                                }
                            }
                        } else {
                            LazyVerticalGrid(
                                state = catalogGridState,
                                columns = GridCells.Fixed(5),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                                contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                gridItemsIndexed(
                                    displayGridItems,
                                    key = { idx, g -> "grid_${activeFilter.name}_${g.cleanTitle}|${g.year}|$idx" }
                                ) { idx, g ->
                                    val logMatch = matchLogForGroup(g)
                                    val progress = if (logMatch != null && logMatch.duration > 0L && logMatch.position > 20_000L) {
                                        (logMatch.position.toFloat() / logMatch.duration.toFloat()).coerceIn(0.04f, 1f)
                                    } else 0f
                                    TvCinemaPosterCard(
                                        g = g,
                                        isLowRam = isLowRam,
                                        progressFraction = progress,
                                        isBookmarked = isGroupBookmarked(g),
                                        resumeBadge = logMatch?.takeIf { it.position > 20_000L }?.let { formatResumeMmSs(it.position) },
                                        fillWidth = true,
                                        modifier = if (idx == 0) Modifier.focusRequester(catalogFirstCardFocus) else Modifier,
                                        onClick = { selected = g }
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    val hero = heroGroup ?: cinemaShelves.firstOrNull()?.items?.firstOrNull() ?: s.items.first()
                    val heroLog = matchLogForGroup(hero)
                    val heroBookmarked = isGroupBookmarked(hero)

                    LazyColumn(
                        state = shelvesListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 32.dp)
                    ) {
                        item(key = "cinema_hero") {
                            TvCinemaHeroBanner(
                                g = hero,
                                savedLog = heroLog,
                                isBookmarked = heroBookmarked,
                                isLowRam = isLowRam,
                                totalCatalogCount = s.items.size,
                                primaryFocusRequester = topDownFocusTarget,
                                downFocusRequester = if (cinemaShelves.isNotEmpty()) shelfFirstFocus else null,
                                onPlayNow = { smartPlayGroup(hero) },
                                onOpenDetails = { selected = hero },
                                onToggleBookmark = { toggleBookmarkGroup(hero) },
                                onOpenCatalogGrid = { viewCatalogGrid = true }
                            )
                        }

                        cinemaShelves.forEachIndexed { shelfIdx, shelf ->
                            item(key = "shelf_${shelf.id}") {
                                Column(Modifier.fillMaxWidth().padding(top = if (shelfIdx == 0) 2.dp else 14.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 28.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = shelf.title,
                                            color = TvCinema.Text,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${shelf.items.size}",
                                            color = TvCinema.Muted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    LazyRow(
                                        modifier = Modifier.fillMaxWidth().focusGroup(),
                                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        lazyItemsIndexed(
                                            shelf.items,
                                            key = { idx, g -> "${shelf.id}_${g.cleanTitle}|${g.year}|$idx" }
                                        ) { cardIdx, g ->
                                            val logMatch = matchLogForGroup(g)
                                            val progress = if (logMatch != null && logMatch.duration > 0L && logMatch.position > 20_000L) {
                                                (logMatch.position.toFloat() / logMatch.duration.toFloat()).coerceIn(0.04f, 1f)
                                            } else 0f
                                            val isAnchor = shelfIdx == 0 && cardIdx == 0
                                            TvCinemaPosterCard(
                                                g = g,
                                                isLowRam = isLowRam,
                                                progressFraction = progress,
                                                isBookmarked = isGroupBookmarked(g),
                                                resumeBadge = logMatch?.takeIf { it.position > 20_000L }?.let { formatResumeMmSs(it.position) },
                                                modifier = if (isAnchor) Modifier.focusRequester(shelfFirstFocus) else Modifier,
                                                onFocusChangedState = { focused ->
                                                    if (focused) pendingFocusGroup = g
                                                },
                                                onClick = { selected = g }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "catalog_footer") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(42.dp)
                                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 14.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(TvCinema.SurfaceRaised)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { viewCatalogGrid = true }
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "⊞ Открыть весь каталог (${s.items.size}) по жанрам",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        val content: @Composable () -> Unit = {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        s.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                        s.items.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(s.error ?: "Нет данных", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { vm.refresh() }) { Text("Загрузить") }
                            }
                        }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 140.dp),
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            contentPadding = PaddingValues(top = 44.dp, bottom = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            gridItemsIndexed(
                                s.items,
                                key = { idx, g -> "phone_${g.cleanTitle}|${g.year}|$idx" }
                            ) { _, g ->
                                TvCinemaPosterCard(
                                    g = g,
                                    isLowRam = isLowRam,
                                    fillWidth = true,
                                    onClick = { selected = g }
                                )
                            }
                        }
                    }
                }
            }
        }
        Scaffold(contentWindowInsets = WindowInsets(0, 0, 0, 0)) { pad ->
            PullToRefreshBox(
                isRefreshing = s.refreshing,
                onRefresh = { vm.refresh() },
                modifier = Modifier.fillMaxSize().padding(pad)
            ) {
                content()
            }
        }
    }

    if (noNet) {
        AlertDialog(
            onDismissRequest = { },
            containerColor = if (isTv) TvCinema.Surface else MaterialTheme.colorScheme.surface,
            titleContentColor = if (isTv) Color.White else MaterialTheme.colorScheme.onSurface,
            textContentColor = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Нет интернета") },
            text = { Text("Проверьте подключение и попробуйте снова.") },
            confirmButton = {
                TextButton(
                    onClick = { netCheckKey++ },
                    modifier = Modifier.tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp, liteMode = isLowRam)
                ) { Text("Повторить") }
            },
            dismissButton = {
                TextButton(
                    onClick = { noNet = false },
                    modifier = Modifier.tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp, liteMode = isLowRam)
                ) { Text("Позже") }
            }
        )
    }

    // Автообновление с GitHub: тихая фоновая проверка не чаще раза в 24 часа после отрисовки UI
    var pendingUpdate by remember { mutableStateOf<AppUpdater.UpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        delay(4_000L)
        AppUpdater.checkLatest(ctx)?.let { pendingUpdate = it }
    }
    pendingUpdate?.let { info ->
        UpdatePromptDialog(info = info, onLater = { pendingUpdate = null })
    }

    selected?.let { g ->
        val savedLog = if (isTv) matchLogForGroup(g) else null
        DetailsDialog(
            g = g,
            isTv = isTv,
            isLowRam = isLowRam,
            savedLog = savedLog,
            bookmarkedMagnets = bookmarkedMagnets,
            onBookmarkChanged = { userDataNonce++ },
            onRemoveFromContinue = if (isTv && savedLog != null) {
                {
                    scope.launch {
                        PlayLogStore.removeMatch(ctx, savedLog.magnet, savedLog.hash)
                        userDataNonce++
                        ctx.toast("Удалено из истории")
                    }
                    selected = null
                }
            } else null,
            onClose = { selected = null },
            onPlay = { item ->
                PlayActions.playPhone(ctx, scope, item.magnet, item.title, item.poster, item.description)
            },
            onPlaySmart = { smartPlayGroup(g) },
            onSearch = { query -> onOpenSearch(query); selected = null }
        )
    }
}

@Composable
private fun TvCinemaHeroBanner(
    g: GroupedTorrent,
    savedLog: PlayLogEntry?,
    isBookmarked: Boolean,
    isLowRam: Boolean,
    totalCatalogCount: Int,
    primaryFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester?,
    onPlayNow: () -> Unit,
    onOpenDetails: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenCatalogGrid: () -> Unit
) {
    val ctx = LocalContext.current
    val bestItem = remember(g) { g.items.maxByOrNull { it.seeds } ?: g.items.firstOrNull() }
    val bestQuality = remember(bestItem) { bestItem?.let { extractQuality(it.title) }.orEmpty() }
    val typeLabel = remember(g.mediaType) { mediaTypeLabel(g.mediaType) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(330.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .align(Alignment.CenterEnd)
        ) {
            val artUrl = remember(g.poster, g.backdrop) {
                backdropUrl(g.backdrop).ifBlank { posterUrl(g.poster) }
            }
            if (isLowRam) {
                if (artUrl.isNotBlank()) {
                    val req = remember(artUrl) {
                        coil.request.ImageRequest.Builder(ctx)
                            .data(artUrl)
                            .size(360, 540)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = g.cleanTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            } else {
                Crossfade(
                    targetState = artUrl,
                    animationSpec = tween(220),
                    label = "heroArt"
                ) { url ->
                    if (url.isNotBlank()) {
                        val req = remember(url) {
                            coil.request.ImageRequest.Builder(ctx)
                                .data(url)
                                .size(480, 720)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = g.cleanTitle,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.radialGradient(
                                        listOf(TvCinema.AccentSoft, TvCinema.Bg)
                                    )
                                )
                        )
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(HeroHorizontalMelt))
            Box(Modifier.fillMaxSize().background(HeroVerticalMelt))
            if (g.bestQuality.isNotBlank() || g.hasHdr) {
                Row(
                    Modifier.align(Alignment.BottomStart).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (g.bestQuality.isNotBlank()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(TvCinema.Gold)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(g.bestQuality, color = Color(0xFF1A1400), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (g.hasHdr) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF7C5CFF))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text("HDR", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Poster-wall: информация — парящая стеклянная карточка снизу-слева поверх арта на всю ширину
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.58f)
                .padding(start = 24.dp, end = 12.dp, bottom = 18.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(TvCinema.PanelGlass)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                val kicker = buildString {
                    when {
                        savedLog != null && savedLog.position > 20_000L -> append("▶ ПРОДОЛЖИТЬ · ${formatResumeMmSs(savedLog.position)}")
                        isBookmarked -> append("🔖 В ИЗБРАННОМ")
                        else -> append("В ФОКУСЕ")
                    }
                    if (typeLabel.isNotBlank()) append(" · $typeLabel")
                }
                Text(
                    text = kicker,
                    color = TvCinema.Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.4.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = g.cleanTitle,
                    color = Color.White,
                    fontSize = 30.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (g.rating > 0.0) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvCinema.Gold)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "★ %.1f".format(g.rating),
                                color = TvCinema.GoldInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    if (g.year.isNotBlank()) {
                        HeroMetaChip(g.year)
                    }
                    if (bestQuality.isNotBlank()) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvCinema.AccentSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                bestQuality,
                                color = Color(0xFFD8CCFF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (g.genre.isNotBlank()) {
                        Text(
                            text = g.genre,
                            color = Color(0xFFD2D7E5),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = "▲ ${g.maxSeeds}",
                        color = TvCinema.Mint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (g.description.isNotBlank()) {
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = g.description,
                        color = Color(0xFFC3C7D6),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                KpMetaChips(g)
            }

            val downPropMod = if (downFocusRequester != null) {
                Modifier.focusProperties { down = downFocusRequester }
            } else Modifier

            Row(
                modifier = Modifier.focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val watchLabel = if (savedLog != null && savedLog.position > 20_000L) {
                    "▶ Продолжить ${formatResumeMmSs(savedLog.position)}"
                } else {
                    "▶ Смотреть"
                }
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .focusRequester(primaryFocusRequester)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, borderWidth = 3.dp, liteMode = isLowRam, scaleOnFocus = 1.04f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onPlayNow
                        )
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(watchLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.03f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvCinema.SurfaceRaised)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenDetails
                        )
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Подробнее · ${g.count}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 20.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.05f)
                        .clip(CircleShape)
                        .background(if (isBookmarked) TvCinema.Accent else TvCinema.SurfaceRaised)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleBookmark
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (isBookmarked) "✓" else "🔖", color = Color.White, fontSize = 14.sp)
                }

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.03f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvCinema.SurfaceRaised)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenCatalogGrid
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "⊞ Каталог ($totalCatalogCount)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetaChip(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x22FFFFFF))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = Color(0xFFE6E9F2), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TvCinemaPosterCard(
    g: GroupedTorrent,
    isLowRam: Boolean = false,
    progressFraction: Float = 0f,
    isBookmarked: Boolean = false,
    resumeBadge: String? = null,
    fillWidth: Boolean = false,
    modifier: Modifier = Modifier,
    onFocusChangedState: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    val ctx2 = LocalContext.current
    val url = remember(g.poster) { posterUrl(g.poster) }
    val req = remember(url, isLowRam) {
        if (url.isBlank()) null
        else coil.request.ImageRequest.Builder(ctx2)
            .data(url)
            .size(if (isLowRam) 180 else 280, if (isLowRam) 270 else 420)
            .crossfade(false)
            .build()
    }
    val typeTag = remember(g.mediaType) { mediaTypeLabel(g.mediaType) }
    var cardFocused by remember { mutableStateOf(false) }

    val scaleMod = if (!isLowRam) {
        val sc by animateFloatAsState(
            targetValue = if (cardFocused) 1.055f else 1f,
            animationSpec = tween(durationMillis = 130),
            label = "posterScale"
        )
        Modifier.graphicsLayer { scaleX = sc; scaleY = sc }
    } else Modifier

    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(148.dp))
            .then(scaleMod)
            .onFocusChanged { st ->
                val f = st.hasFocus
                if (cardFocused != f) {
                    cardFocused = f
                    onFocusChangedState(f)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(PosterCardShape)
                .background(PosterCardBg)
                .drawWithContent {
                    drawContent()
                    if (cardFocused) {
                        val accentPx = 4.2.dp.toPx()
                        val half = accentPx / 2f
                        val r = (14.dp.toPx() - half).coerceAtLeast(0f)
                        drawRoundRect(
                            color = TvCinema.Accent,
                            topLeft = Offset(half, half),
                            size = Size(
                                (size.width - accentPx).coerceAtLeast(0f),
                                (size.height - accentPx).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = accentPx)
                        )
                        val rimPx = 1.7.dp.toPx()
                        val rHalf = rimPx / 2f
                        val rCorner = (14.dp.toPx() - rHalf).coerceAtLeast(0f)
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(rHalf, rHalf),
                            size = Size(
                                (size.width - rimPx).coerceAtLeast(0f),
                                (size.height - rimPx).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(rCorner, rCorner),
                            style = Stroke(width = rimPx)
                        )
                    }
                }
        ) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text("🎬", fontSize = 26.sp)
            }
            if (req != null) {
                AsyncImage(
                    model = req,
                    contentDescription = g.cleanTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Box(Modifier.fillMaxSize().background(PosterScrimBrush))

            // Просмотрено до конца (progress ≥ 92%): серая плашка + «✓»
            if (progressFraction >= 0.92f) {
                Box(Modifier.fillMaxSize().background(Color(0x5940465C)))
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(PosterBadgeShape)
                        .background(Color(0xFF3A4152))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text("✓", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (g.rating > 0.0) {
                val ratingStr = remember(g.rating) { "★ %.1f".format(g.rating) }
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(PosterBadgeShape)
                        .background(TvCinema.Gold)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(ratingStr, fontSize = 10.sp, color = TvCinema.GoldInk, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (isBookmarked || g.count > 1) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(PosterBadgeShape)
                        .background(if (isBookmarked) TvCinema.Accent else Color(0xCC121520))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    val txt = when {
                        isBookmarked && g.count > 1 -> "🔖${g.count}"
                        isBookmarked -> "🔖"
                        else -> "${g.count}"
                    }
                    Text(txt, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (resumeBadge != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 10.dp)
                        .clip(PosterBadgeShape)
                        .background(Color(0xDC0B0D14))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("▶ $resumeBadge", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (typeTag.isNotBlank() && g.mediaType != "movie") {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 10.dp)
                        .clip(PosterBadgeShape)
                        .background(Color(0xBA121520))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(typeTag, fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (progressFraction > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(Color(0x55FFFFFF))
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = g.cleanTitle,
            color = if (cardFocused) Color.White else TvCinema.Text,
            fontSize = 13.sp,
                    fontWeight = if (cardFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val subLine = remember(g.year, g.maxSeeds) {
            listOfNotNull(
                g.year.takeIf { it.isNotBlank() },
                if (g.maxSeeds > 0) "▲ ${g.maxSeeds}" else null
            ).joinToString(" · ")
        }
        if (subLine.isNotBlank()) {
            Text(
                text = subLine,
                color = if (cardFocused) TvCinema.Text else TvCinema.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailsDialog(
    g: GroupedTorrent,
    isTv: Boolean,
    isLowRam: Boolean = false,
    savedLog: PlayLogEntry? = null,
    bookmarkedMagnets: Set<String> = emptySet(),
    onBookmarkChanged: () -> Unit = {},
    onRemoveFromContinue: (() -> Unit)? = null,
    onClose: () -> Unit,
    onPlay: (TorrentItem) -> Unit,
    onPlaySmart: () -> Unit = {},
    onSearch: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickerFor by remember { mutableStateOf<TorrentItem?>(null) }
    var pickerHash by remember { mutableStateOf("") }
    var filesFor by remember { mutableStateOf<List<TorrentFile>>(emptyList()) }
    var loadingFiles by remember { mutableStateOf(false) }
    var castTarget by remember { mutableStateOf<TorrentItem?>(null) }
    var quickCastMagnet by remember { mutableStateOf<String?>(null) }
    var localBookmarked by remember(bookmarkedMagnets, g) {
        mutableStateOf(g.items.any { it.magnet in bookmarkedMagnets })
    }
    val playBtnFocus = remember { FocusRequester() }
    val sortedItems = remember(g.items) { g.items.sortedByDescending { it.seeds } }
    val primaryItem = sortedItems.firstOrNull()
    val descText = g.description.ifBlank { primaryItem?.description.orEmpty() }

    // Журнал: какие раздачи уже запускались (magnet/hash) — подсветка строк «✓»
    var playedMagnets by remember { mutableStateOf(setOf<String>()) }
    var playedHashes by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(g) {
        val logs = runCatching { PlayLogStore.list(ctx) }.getOrDefault(emptyList())
        playedMagnets = logs.mapNotNull { it.magnet.takeIf { m -> m.isNotBlank() } }.toSet()
        playedHashes = logs.mapNotNull { it.hash.takeIf { h -> h.isNotBlank() } }.map { it.lowercase() }.toSet()
    }
    fun isItemPlayed(it: TorrentItem): Boolean {
        if (it.magnet in playedMagnets) return true
        val h = MagnetUtil.hashOf(it.magnet)
        return h.isNotBlank() && h in playedHashes
    }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { playBtnFocus.requestFocus() }
    }

    if (pickerFor != null) {
        val it = pickerFor!!
        if (isTv) {
            val videoFiles = remember(filesFor) {
                val exts = setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "flv", "m4v", "ts", "m2ts")
                val v = filesFor.filter { f -> f.path.substringAfterLast(".", "").lowercase() in exts }
                (if (v.isNotEmpty()) v else filesFor).sortedBy { it.path }
            }
            val watchedSet = remember(savedLog) { savedLog?.watchedIndices?.toSet() ?: emptySet() }
            Dialog(onDismissRequest = { pickerFor = null }) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = TvCinema.Surface,
                    border = BorderStroke(1.dp, TvCinema.BorderSubtle),
                    modifier = Modifier.fillMaxWidth().padding(8.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "📂 Серии / Файлы",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            g.cleanTitle,
                            color = TvCinema.Muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        when {
                            loadingFiles -> Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
                                CircularProgressIndicator(color = TvCinema.Accent)
                            }
                            videoFiles.isEmpty() -> Text("Файлы не найдены", color = TvCinema.Muted, fontSize = 13.sp)
                            else -> LazyColumn(
                                Modifier.fillMaxWidth().heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                lazyItemsIndexed(videoFiles, key = { i, f -> "tvf_${f.id}_$i" }) { _, f ->
                                    val isWatched = f.id in watchedSet
                                    val isCur = savedLog?.fileIndex == f.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isCur) TvCinema.AccentSoft else TvCinema.SurfaceRaised)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                pickerFor = null
                                                onClose()
                                                PlayActions.playPhone(ctx, scope, it.magnet, it.title, it.poster, it.description, preferredFileIndex = f.id)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isCur) "▶ " else if (isWatched) "✓ " else "",
                                            color = if (isCur) TvCinema.Gold else TvCinema.Mint,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                f.path.substringAfterLast("/"),
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                Helpers.formatSize(f.length),
                                                color = TvCinema.Muted,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { pickerFor = null },
                            modifier = Modifier.fillMaxWidth().tvFocusable(focusedBorderColor = Color.White, cornerRadius = 10.dp, liteMode = isLowRam),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) { Text("Закрыть") }
                    }
                }
            }
        } else {
            FilePickerDialog(
                title = it.title,
                files = filesFor,
                loading = loadingFiles,
                onDismiss = { pickerFor = null },
                onPlay = { f ->
                    pickerFor = null
                    onClose()
                    PlayActions.playPhone(ctx, scope, it.magnet, it.title, it.poster, it.description, preferredFileIndex = f.id)
                },
                onConfirm = { picked ->
                    val h = pickerHash.ifBlank { MagnetUtil.hashOf(it.magnet) }
                    picked.forEach { f ->
                        DownloadRepository.enqueue(
                            ctx,
                            DownloadRequest(
                                hash = h,
                                fileIndex = f.id,
                                fileName = f.path.substringAfterLast("/"),
                                title = g.cleanTitle,
                                magnet = it.magnet,
                                totalBytes = f.length,
                                relPath = f.path
                            )
                        )
                    }
                    pickerFor = null
                    ctx.toast("В очередь: ${picked.size}")
                }
            )
        }
    }

    castTarget?.let { it ->
        TvCastDialog(
            magnet = it.magnet,
            title = it.title,
            poster = it.poster,
            description = it.description,
            onDismiss = { castTarget = null }
        )
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        if (isTv) {
            Box(Modifier.fillMaxSize().background(TvCinema.Bg)) {
                val backdropUrl = remember(g.poster) { posterUrl(g.poster) }
                if (backdropUrl.isNotBlank()) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.58f)
                            .height(340.dp)
                            .align(Alignment.TopEnd)
                    ) {
                        val req = remember(backdropUrl, isLowRam) {
                            coil.request.ImageRequest.Builder(ctx)
                                .data(backdropUrl)
                                .size(if (isLowRam) 360 else 560, if (isLowRam) 540 else 840)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = g.cleanTitle,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(Modifier.fillMaxSize().background(DetailsHorizontalMelt))
                        Box(Modifier.fillMaxSize().background(DetailsVerticalMelt))
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 36.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "top_nav") {
                        Row(
                            Modifier.fillMaxWidth().focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 18.dp, borderWidth = 2.dp, liteMode = isLowRam)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0x22FFFFFF))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onClose
                                    )
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("← Назад", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }

                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 18.dp, borderWidth = 2.dp, liteMode = isLowRam)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0x18FFFFFF))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onSearch(g.cleanTitle) }
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🔍 Искать похожие раздачи", color = TvCinema.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    item(key = "hero_info") {
                        Column(Modifier.fillMaxWidth(0.68f).padding(top = 6.dp)) {
                            val typeTag = mediaTypeLabel(g.mediaType).ifBlank { "РЕЛИЗ" }
                            val kicker = if (g.year.isNotBlank()) "$typeTag · ${g.year}" else typeTag
                            Text(
                                text = kicker,
                                color = TvCinema.Gold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.5.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = g.cleanTitle,
                                color = Color.White,
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            Spacer(Modifier.height(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (g.rating > 0.0) {
                                    DetailMetricTile(label = "TMDB", value = "%.1f".format(g.rating), labelColor = TvCinema.Gold)
                                }
                                if (g.year.isNotBlank()) {
                                    DetailMetricTile(label = "ГОД", value = g.year, labelColor = TvCinema.Muted)
                                }
                                DetailMetricTile(label = "РАЗДАЧ", value = "${sortedItems.size}", labelColor = Color(0xFFB3A4FF))
                                DetailMetricTile(label = "СИДЫ", value = "▲ ${g.maxSeeds}", labelColor = TvCinema.Mint)
                            }

                            if (savedLog != null && (savedLog.position > 10_000L || savedLog.fileIndex > 1)) {
                                Spacer(Modifier.height(12.dp))
                                val frac = if (savedLog.duration > 0L) (savedLog.position.toFloat() / savedLog.duration.toFloat()).coerceIn(0.03f, 1f) else 0f
                                val epNote = buildString {
                                    if (savedLog.fileIndex > 0 && g.mediaType in setOf("serial", "anime")) append("Серия ${savedLog.fileIndex} · ")
                                    append("${formatResumeMmSs(savedLog.position)}")
                                    if (savedLog.duration > 0L) append(" / ${formatResumeMmSs(savedLog.duration)}")
                                    if (savedLog.audioPref.isNotBlank()) append(" · 🎙 ${savedLog.audioPref}")
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("Прогресс: $epNote", color = Color(0xFFDCE1EE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Box(
                                        Modifier
                                            .width(180.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color(0x2CFFFFFF))
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(frac)
                                                .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                                        )
                                    }
                                }
                            }

                            val genres = remember(g.genre) {
                                g.genre.split(",", "·").map { it.trim() }.filter { it.isNotBlank() }.take(5)
                            }
                            if (genres.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.focusGroup(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    genres.forEach { genreName ->
                                        Box(
                                            modifier = Modifier
                                                .height(30.dp)
                                                .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 15.dp, borderWidth = 2.dp, liteMode = isLowRam)
                                                .clip(RoundedCornerShape(15.dp))
                                                .background(Color(0x1CFFFFFF))
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null
                                                ) { onSearch(genreName) }
                                                .padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(genreName, color = Color(0xFFE5E8F4), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            if (g.director.isNotBlank() || g.actors.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                val peopleLine = buildString {
                                    if (g.director.isNotBlank()) append("Режиссёр: ${g.director}")
                                    if (g.director.isNotBlank() && g.actors.isNotBlank()) append("   ·   ")
                                    if (g.actors.isNotBlank()) append("В ролях: ${g.actors}")
                                }
                                Text(
                                    text = peopleLine,
                                    color = TvCinema.Muted,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (descText.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = descText,
                                    color = Color(0xFFD5D9E8),
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    maxLines = 8,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Описание для этой раздачи не заполнено в каталоге",
                                    color = TvCinema.Muted,
                                    fontSize = 12.sp
                                )
                            }
                            KpMetaChips(g)

                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.focusGroup(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val ctaText = if (savedLog != null && savedLog.position > 20_000L) {
                                    "▶ Продолжить ${formatResumeMmSs(savedLog.position)}"
                                } else {
                                    "▶ Смотреть сейчас"
                                }
                                Box(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .focusRequester(playBtnFocus)
                                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 14.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.04f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            onClose()
                                            onPlaySmart()
                                        }
                                        .padding(horizontal = 22.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(ctaText, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                if (primaryItem != null) {
                                    Box(
                                        modifier = Modifier
                                            .height(44.dp)
                                            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 14.dp, borderWidth = 2.dp, liteMode = isLowRam)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (localBookmarked) TvCinema.Accent else Color(0x22FFFFFF))
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                scope.launch {
                                                    if (localBookmarked) {
                                                        for (it in g.items) {
                                                            if (it.magnet in bookmarkedMagnets) BookmarkStore.removeByMagnet(ctx, it.magnet)
                                                        }
                                                        localBookmarked = false
                                                        ctx.toast("Убрано из избранного")
                                                    } else {
                                                        BookmarkStore.addRaw(ctx, g.cleanTitle, primaryItem.magnet)
                                                        localBookmarked = true
                                                        ctx.toast("В избранном: ${g.cleanTitle}")
                                                    }
                                                    onBookmarkChanged()
                                                }
                                            }
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            if (localBookmarked) "✓ В избранном" else "🔖 В избранное",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .height(44.dp)
                                            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 14.dp, borderWidth = 2.dp, liteMode = isLowRam)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0x1CFFFFFF))
                                            .combinedClickable(
                                                enabled = quickCastMagnet == null,
                                                onClick = {
                                                    quickCastMagnet = primaryItem.magnet
                                                    ctx.toast("📺 Запуск на ТВ…")
                                                    scope.launch {
                                                        val res = TvCastHelper.tryQuickCastSavedTarget(
                                                            ctx, primaryItem.magnet, primaryItem.title, primaryItem.poster, primaryItem.description
                                                        )
                                                        quickCastMagnet = null
                                                        if (res != null && res.isSuccess) {
                                                            ctx.toast(res.getOrElse { "▶ Запущено на ТВ" })
                                                            onClose()
                                                        } else {
                                                            castTarget = primaryItem
                                                        }
                                                    }
                                                },
                                                onLongClick = { castTarget = primaryItem }
                                            )
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            if (quickCastMagnet != null) "⏳ Запуск…" else "📺 На ТВ",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                if (onRemoveFromContinue != null) {
                                    Box(
                                        modifier = Modifier
                                            .height(44.dp)
                                            .tvFocusable(focusedBorderColor = Color(0xFFFF6B6B), cornerRadius = 14.dp, borderWidth = 2.dp, liteMode = isLowRam)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0x33E53935))
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = onRemoveFromContinue
                                            )
                                            .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("🗑 Убрать", color = Color(0xFFFFB4B4), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "releases_hdr") {
                        Text(
                            text = "Доступные раздачи (${sortedItems.size})",
                            color = TvCinema.Text,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    lazyItemsIndexed(sortedItems, key = { idx, it -> "${it.magnet.hashCode()}_$idx" }) { _, item ->
                        val q = remember(item.title) { extractQuality(item.title) }
                        val v = remember(item.title) { extractVoice(item.title) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 14.dp, borderWidth = 3.5.dp, liteMode = isLowRam)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isItemPlayed(item)) TvCinema.SurfaceRaised else TvCinema.Surface)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onPlay(item); onClose() }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (q.isNotBlank()) {
                                        Box(
                                            Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(TvCinema.AccentSoft)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(q, color = Color(0xFFD8CCFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (v.isNotBlank()) {
                                        Box(
                                            Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(Color(0x1EFFFFFF))
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(v, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    if (item.size.isNotBlank()) {
                                        Text(item.size, color = TvCinema.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                    Text("▲ ${item.seeds}", color = TvCinema.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    if (isItemPlayed(item)) {
                                        Box(
                                            Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(TvCinema.Mint)
                                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("✓", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(
                                    text = item.title,
                                    color = TvCinema.Muted,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .height(36.dp)
                                    .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp, borderWidth = 2.dp, liteMode = isLowRam)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x20FFFFFF))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        pickerFor = item
                                        pickerHash = MagnetUtil.hashOf(item.magnet)
                                        loadingFiles = true
                                        filesFor = emptyList()
                                        scope.launch {
                                            try {
                                                val h = TorrentRepository.add(item.magnet) ?: MagnetUtil.hashOf(item.magnet)
                                                pickerHash = h
                                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                                    try { TorrentRepository.preload(h, 5, 4) } catch (_: Exception) {}
                                                }
                                                var got: List<TorrentFile> = emptyList()
                                                val deadline = System.currentTimeMillis() + 20000L
                                                while (System.currentTimeMillis() < deadline && got.isEmpty()) {
                                                    got = TorrentRepository.getFiles(h)
                                                    if (got.isEmpty()) delay(1000)
                                                }
                                                filesFor = got
                                                if (got.isEmpty()) ctx.toast("TorrServer не отдал файлы (нет пиров?)")
                                            } catch (e: Exception) {
                                                ctx.toast("Ошибка: ${e.message?.take(60) ?: "unknown"}")
                                            } finally {
                                                loadingFiles = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("📂 Серии / Файлы", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(0.dp),
                color = TvCinema.Bg,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    item(key = "header") {
                        Column(Modifier.padding(14.dp)) {
                            if (g.backdrop.isNotBlank()) {
                                AsyncImage(
                                    model = backdropUrl(g.backdrop),
                                    contentDescription = g.cleanTitle,
                                    modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(Modifier.height(10.dp))
                            }
                            Text(g.cleanTitle, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            val sub = listOfNotNull(
                                g.year.takeIf { it.isNotBlank() },
                                if (g.rating > 0) "★ %.1f".format(g.rating) else null,
                                g.genre.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (descText.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(descText, fontSize = 12.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
                            } else {
                                Spacer(Modifier.height(6.dp))
                                Text("Описание для этой раздачи не заполнено в каталоге", fontSize = 12.sp, color = TvCinema.Muted)
                            }
                            KpMetaChips(g)
                            if (g.trailer.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                val dctx = LocalContext.current
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            dctx.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse("https://www.youtube.com/watch?v=${g.trailer}")
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("▶ Трейлер") }
                            }
                            if (g.sequels.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text("Сиквелы и приквелы", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                g.sequels.forEach { s ->
                                    TextButton(onClick = { onSearch(s.title) }) {
                                        Text(
                                            "${s.title} ${if (s.year.isNotBlank()) "(${s.year})" else ""}",
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = { onSearch(g.cleanTitle) }, modifier = Modifier.fillMaxWidth()) {
                                Text("🔍 Искать другие раздачи")
                            }
                        }
                        HorizontalDivider()
                    }
                    lazyItemsIndexed(sortedItems, key = { idx, it -> "p_${it.magnet.hashCode()}_$idx" }) { _, item ->
                        Row(Modifier.fillMaxWidth().background(if (isItemPlayed(item)) TvCinema.SurfaceRaised else Color.Transparent).padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text((if (isItemPlayed(item)) "✓ " else "") + buildSpec(item), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(item.title, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(6.dp))
                            Button(onClick = { onPlay(item); onClose() }, modifier = Modifier.height(36.dp).width(44.dp), contentPadding = PaddingValues(0.dp)) {
                                Text("▶", fontSize = 14.sp)
                            }
                            Spacer(Modifier.width(4.dp))
                            OutlinedButton(onClick = {
                                quickCastMagnet = item.magnet
                                scope.launch {
                                    val res = TvCastHelper.tryQuickCastSavedTarget(ctx, item.magnet, item.title, item.poster, item.description)
                                    quickCastMagnet = null
                                    if (res != null && res.isSuccess) { ctx.toast(res.getOrElse { "▶ На ТВ" }); onClose() }
                                    else castTarget = item
                                }
                            }, modifier = Modifier.height(36.dp).width(44.dp), contentPadding = PaddingValues(0.dp)) {
                                Text("📺", fontSize = 14.sp)
                            }
                            Spacer(Modifier.width(4.dp))
                            OutlinedButton(onClick = {
                                scope.launch { BookmarkStore.addRaw(ctx, item.title, item.magnet); ctx.toast("В закладки: ${item.title}") }
                            }, modifier = Modifier.height(36.dp).width(44.dp), contentPadding = PaddingValues(0.dp)) {
                                Text("🔖", fontSize = 14.sp)
                            }
                            Spacer(Modifier.width(4.dp))
                            Button(onClick = {
                                pickerFor = item; pickerHash = MagnetUtil.hashOf(item.magnet); loadingFiles = true; filesFor = emptyList()
                                scope.launch {
                                    try {
                                        val h = TorrentRepository.add(item.magnet) ?: MagnetUtil.hashOf(item.magnet)
                                        pickerHash = h
                                        var got = emptyList<TorrentFile>()
                                        val dl = System.currentTimeMillis() + 20000L
                                        while (System.currentTimeMillis() < dl && got.isEmpty()) {
                                            got = TorrentRepository.getFiles(h)
                                            if (got.isEmpty()) delay(1000)
                                        }
                                        filesFor = got
                                    } finally { loadingFiles = false }
                                }
                            }, modifier = Modifier.height(36.dp).width(44.dp), contentPadding = PaddingValues(0.dp)) {
                                Text("⬇", fontSize = 14.sp)
                            }
                        }
                        HorizontalDivider()
                    }
                    item(key = "close") {
                        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().padding(12.dp)) { Text("Закрыть") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailMetricTile(label: String, value: String, labelColor: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x18FFFFFF))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(label, color = labelColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
        Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
    }
}

private fun buildSpec(item: TorrentItem): String {
    val parts = mutableListOf<String>()
    val q = extractQuality(item.title)
    if (q.isNotBlank()) parts.add(q)
    val v = extractVoice(item.title)
    if (v.isNotBlank()) parts.add(v)
    if (item.size.isNotBlank()) parts.add(item.size)
    parts.add("▲ ${item.seeds}")
    return parts.joinToString(" · ")
}

private fun extractVoice(title: String): String {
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

private val QUALITY_REGEX = Regex("""(2160p|1080p|720p|480p|WEB-?DL|WEB-?Rip|BDRip|HDRip|HDTV|BluRay|4K|UHD|HEVC|AVC)""", RegexOption.IGNORE_CASE)
private fun extractQuality(title: String): String {
    val m = QUALITY_REGEX.findAll(title)
        .map { it.value.uppercase() }.take(2).toList()
    return m.joinToString(" ")
}
