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
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.garickbox.jecwebgo.ui.common.tvClickable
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSearch: (String) -> Unit,
    tvRefreshNonce: Int = 0,
    isTv: Boolean = false,
    isLowRam: Boolean = false,
    contentFocusRequester: FocusRequester? = null,
    autoFocusOnMount: Boolean = true,
    onInitialAutoFocused: () -> Unit = {},
    vm: HomeViewModel = viewModel(),
    onDetailOpenChange: (Boolean) -> Unit = {}
) {
    val s by vm.state.collectAsState()
    val pendingPlayer by PendingPlayer.data.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val localContentFocus = remember { FocusRequester() }
    val topDownFocusTarget = contentFocusRequester ?: localContentFocus
    val shelvesListState = rememberLazyListState()
    val catalogGridState = rememberLazyGridState()
    var didAutoFocusTv by remember { mutableStateOf(!autoFocusOnMount) }
    var lastOpenedKey by remember { mutableStateOf<String?>(null) }
    val restoreCardFocus = remember { FocusRequester() }
    var wasDetailOpen by remember { mutableStateOf(false) }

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
    LaunchedEffect(selected) {
        val open = selected != null
        onDetailOpenChange(open)
        if (isTv && wasDetailOpen && !open && lastOpenedKey != null) {
            for (attempt in 0 until 5) {
                delay(if (attempt == 0) 60L else 50L)
                if (runCatching { restoreCardFocus.requestFocus(); true }.getOrDefault(false)) break
            }
        }
        wasDetailOpen = open
    }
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
        playLogs = runCatching { PlayLogStore.list(ctx).reversed() }.getOrDefault(emptyList())
        if (isTv) {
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

    val catalogByMagnetOrHash = remember(s.items) {
        val mMap = HashMap<String, Pair<GroupedTorrent, TorrentItem>>()
        val hMap = HashMap<String, Pair<GroupedTorrent, TorrentItem>>()
        for (g in s.items) {
            for (item in g.items) {
                if (item.magnet.isNotBlank()) {
                    mMap.putIfAbsent(item.magnet, g to item)
                    val h = MagnetUtil.hashOf(item.magnet).lowercase()
                    if (h.isNotBlank()) hMap.putIfAbsent(h, g to item)
                }
            }
        }
        Triple(mMap, hMap, hMap.keys.toSet())
    }

    fun matchCatalogForContinue(entry: PlayLogEntry): Pair<GroupedTorrent, TorrentItem>? {
        val (mMap, hMap, _) = catalogByMagnetOrHash
        if (entry.magnet.isNotBlank()) {
            mMap[entry.magnet]?.let { return it }
        }
        val h = entry.hash.trim().lowercase()
        if (h.isNotBlank()) {
            hMap[h]?.let { return it }
        }
        return null
    }

    val continueItems = remember(playLogs, catalogByMagnetOrHash) {
        buildContinueWatching(
            entries = playLogs,
            limit = 10,
            playableHashes = catalogByMagnetOrHash.third
        )
    }

    val continueGroups = remember(continueItems, catalogByMagnetOrHash) {
        val out = mutableListOf<GroupedTorrent>()
        for (cw in continueItems) {
            val log = cw.entry
            val matched = matchCatalogForContinue(log)?.first
            if (matched != null) {
                out.add(matched)
            } else if (log.magnet.trim().startsWith("magnet:", ignoreCase = true)) {
                val synthetic = TorrentItem(
                    title = log.title,
                    magnet = log.magnet,
                    category = if (log.fileIndex > 1) "serial" else "movie"
                )
                out.add(
                    GroupedTorrent(
                        cleanTitle = cw.title,
                        year = "",
                        poster = "",
                        rating = 0.0,
                        genre = cw.episodeLabel.ifBlank { "Из истории" },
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

    var focusedContinueKey by remember { mutableStateOf<String?>(null) }
    var pendingContinueFocusKey by remember { mutableStateOf<String?>(null) }
    var pendingContinueFocusHero by remember { mutableStateOf(false) }
    var pendingRemoveContinue by remember { mutableStateOf<ContinueWatchingItem?>(null) }

    LaunchedEffect(continueItems, pendingContinueFocusHero) {
        if (isTv && pendingContinueFocusHero && continueItems.isEmpty()) {
            delay(50)
            runCatching { topDownFocusTarget.requestFocus() }
            pendingContinueFocusHero = false
        }
    }

    fun matchPosterForContinue(entry: PlayLogEntry): String =
        matchCatalogForContinue(entry)?.first?.poster.orEmpty()

    fun playContinueItem(cw: ContinueWatchingItem) {
        val log = cw.entry
        val matched = matchCatalogForContinue(log)
        val magnet = matched?.second?.magnet?.takeIf { it.startsWith("magnet:", ignoreCase = true) }
            ?: log.magnet.trim()
        if (!magnet.startsWith("magnet:", ignoreCase = true)) {
            ctx.toast("Нет ссылки для запуска")
            return
        }
        PlayActions.playPhone(
            ctx = ctx,
            scope = scope,
            magnet = magnet,
            title = matched?.second?.title ?: log.title,
            poster = matched?.first?.poster.orEmpty(),
            description = matched?.first?.description.orEmpty(),
            preferredFileIndex = null,
            forcePlay = true
        )
    }

    fun removeContinueItem(cw: ContinueWatchingItem) {
        val curKey = continueKeyOf(cw.entry)
        val idx = continueItems.indexOfFirst { continueKeyOf(it.entry) == curKey }
        val nextKey = when {
            idx >= 0 && idx + 1 < continueItems.size -> continueKeyOf(continueItems[idx + 1].entry)
            idx > 0 -> continueKeyOf(continueItems[idx - 1].entry)
            else -> null
        }
        if (isTv) {
            if (nextKey != null) {
                pendingContinueFocusKey = nextKey
                focusedContinueKey = nextKey
            } else {
                pendingContinueFocusHero = true
                focusedContinueKey = null
            }
        }
        val appCtx = ctx.applicationContext
        val log = cw.entry
        scope.launch {
            PlayLogStore.removeMatch(appCtx, log.magnet, log.hash)
            userDataNonce++
            ctx.toast("Убрано из «Продолжить»")
        }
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

    val cinemaShelves = remember(s.items, isTv, bookmarkGroups, whatsNewGroups) {
        if (!isTv || s.items.isEmpty()) return@remember emptyList()
        val shelves = mutableListOf<CinemaShelf>()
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
                onInitialAutoFocused()
                for (attempt in 0 until 4) {
                    delay(if (attempt == 0) 70L else 60L)
                    if (runCatching { topDownFocusTarget.requestFocus(); true }.getOrDefault(false)) break
                }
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
                                    .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 18.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(TvCinema.SurfaceRaised)
                                    .tvClickable { viewCatalogGrid = false }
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
                                            .tvClickable { activeFilter = flt }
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
                                    val cardKey = "grid_${activeFilter.name}_${g.cleanTitle}|${g.year}|$idx"
                                    TvCinemaPosterCard(
                                        g = g,
                                        isLowRam = isLowRam,
                                        progressFraction = progress,
                                        isBookmarked = isGroupBookmarked(g),
                                        resumeBadge = logMatch?.takeIf { it.position > 20_000L }?.let { formatResumeMmSs(it.position) },
                                        fillWidth = true,
                                        modifier = if (lastOpenedKey == cardKey) Modifier.focusRequester(restoreCardFocus) else Modifier,
                                        onClick = {
                                            lastOpenedKey = cardKey
                                            selected = g
                                        }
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
                                downFocusRequester = null,
                                onPlayNow = { smartPlayGroup(hero) },
                                onOpenDetails = { selected = hero },
                                onToggleBookmark = { toggleBookmarkGroup(hero) },
                                onOpenCatalogGrid = { viewCatalogGrid = true }
                            )
                        }

                        if (continueItems.isNotEmpty()) {
                            item(key = "continue_row_tv") {
                                ContinueWatchingRow(
                                    items = continueItems,
                                    isTv = true,
                                    isLowRam = isLowRam,
                                    posterFor = ::matchPosterForContinue,
                                    focusedKey = focusedContinueKey,
                                    pendingFocusKey = pendingContinueFocusKey,
                                    onCardFocused = { focusedContinueKey = it },
                                    onPendingFocusConsumed = { pendingContinueFocusKey = null },
                                    onPlay = ::playContinueItem,
                                    onRemove = { cw -> pendingRemoveContinue = cw }
                                )
                            }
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
                                            val cardKey = "${shelf.id}_${g.cleanTitle}|${g.year}|$cardIdx"
                                            TvCinemaPosterCard(
                                                g = g,
                                                isLowRam = isLowRam,
                                                progressFraction = progress,
                                                isBookmarked = isGroupBookmarked(g),
                                                resumeBadge = logMatch?.takeIf { it.position > 20_000L }?.let { formatResumeMmSs(it.position) },
                                                modifier = if (lastOpenedKey == cardKey) Modifier.focusRequester(restoreCardFocus) else Modifier,
                                                onFocusChangedState = { focused ->
                                                    if (focused) pendingFocusGroup = g
                                                },
                                                onClick = {
                                                    lastOpenedKey = cardKey
                                                    selected = g
                                                }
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
                                        .tvClickable { viewCatalogGrid = true }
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
                            if (continueItems.isNotEmpty()) {
                                item(key = "continue_row_phone", span = { GridItemSpan(maxLineSpan) }) {
                                    ContinueWatchingRow(
                                        items = continueItems,
                                        isTv = false,
                                        isLowRam = isLowRam,
                                        posterFor = ::matchPosterForContinue,
                                        onPlay = ::playContinueItem,
                                        onRemove = ::removeContinueItem
                                    )
                                }
                            }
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

    pendingRemoveContinue?.let { cw ->
        AlertDialog(
            onDismissRequest = { pendingRemoveContinue = null },
            containerColor = if (isTv) TvCinema.Surface else MaterialTheme.colorScheme.surface,
            titleContentColor = if (isTv) Color.White else MaterialTheme.colorScheme.onSurface,
            textContentColor = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Убрать из «Продолжить»?") },
            text = { Text(cw.title) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemoveContinue = null
                        removeContinueItem(cw)
                    },
                    modifier = Modifier.tvFocusable(focusedBorderColor = Color(0xFFFF6B6B), cornerRadius = 10.dp, liteMode = isLowRam)
                ) { Text("Убрать", color = Color(0xFFFF8A8A)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRemoveContinue = null },
                    modifier = Modifier.tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp, liteMode = isLowRam)
                ) { Text("Отмена") }
            }
        )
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
private fun ContinueWatchingRow(
    items: List<ContinueWatchingItem>,
    isTv: Boolean,
    isLowRam: Boolean,
    posterFor: (PlayLogEntry) -> String,
    focusedKey: String? = null,
    pendingFocusKey: String? = null,
    onCardFocused: (String) -> Unit = {},
    onPendingFocusConsumed: () -> Unit = {},
    onPlay: (ContinueWatchingItem) -> Unit,
    onRemove: (ContinueWatchingItem) -> Unit
) {
    val horizPad = if (isTv) 28.dp else 4.dp
    val pendingFocusRequester = remember { FocusRequester() }
    val activeItem = remember(items, focusedKey) {
        items.firstOrNull { continueKeyOf(it.entry) == focusedKey } ?: items.firstOrNull()
    }

    LaunchedEffect(items, pendingFocusKey) {
        if (isTv && pendingFocusKey != null && items.any { continueKeyOf(it.entry) == pendingFocusKey }) {
            delay(60)
            runCatching { pendingFocusRequester.requestFocus() }
            onPendingFocusConsumed()
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = if (isTv) 4.dp else 2.dp, bottom = if (isTv) 12.dp else 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = horizPad, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Продолжить просмотр",
                color = if (isTv) TvCinema.Text else MaterialTheme.colorScheme.onBackground,
                fontSize = if (isTv) 17.sp else 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${items.size}",
                color = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (isTv && activeItem != null) {
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .height(30.dp)
                        .tvFocusable(
                            focusedBorderColor = Color(0xFFFF6B6B),
                            cornerRadius = 15.dp,
                            borderWidth = 2.dp,
                            liteMode = isLowRam
                        )
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color(0x28E53935))
                        .tvClickable { onRemove(activeItem) }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "🗑 Убрать: ${activeItem.title.take(18)}",
                        color = Color(0xFFFFC2C2),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = horizPad, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            lazyItems(
                items = items,
                key = { cw -> "cw_${continueKeyOf(cw.entry)}" }
            ) { cw ->
                val itemKey = continueKeyOf(cw.entry)
                ContinueWatchingCard(
                    item = cw,
                    poster = posterFor(cw.entry),
                    isTv = isTv,
                    isLowRam = isLowRam,
                    modifier = if (isTv && pendingFocusKey == itemKey) {
                        Modifier.focusRequester(pendingFocusRequester)
                    } else {
                        Modifier
                    },
                    onFocused = { onCardFocused(itemKey) },
                    onPlay = { onPlay(cw) },
                    onRemove = { onRemove(cw) }
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    item: ContinueWatchingItem,
    poster: String,
    isTv: Boolean,
    isLowRam: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit = {},
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    val ctx = LocalContext.current
    val url = remember(poster) { posterUrl(poster) }
    val req = remember(url, isLowRam) {
        if (url.isBlank()) null
        else coil.request.ImageRequest.Builder(ctx)
            .data(url)
            .size(if (isLowRam) 160 else 240, if (isLowRam) 96 else 144)
            .crossfade(false)
            .build()
    }
    var cardFocused by remember { mutableStateOf(false) }
    val cardBg = if (isTv) TvCinema.Surface else MaterialTheme.colorScheme.surfaceVariant
    val titleColor = if (isTv) (if (cardFocused) Color.White else TvCinema.Text) else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurfaceVariant
    val cardW = if (isTv) 224.dp else 196.dp

    Box(modifier = modifier.width(cardW)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { st ->
                    val f = st.hasFocus
                    if (cardFocused != f) cardFocused = f
                    if (f) onFocused()
                }
                .onPreviewKeyEvent { ev ->
                    if (!isTv || ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val code = ev.nativeKeyEvent.keyCode
                    if (code == android.view.KeyEvent.KEYCODE_MENU || code == android.view.KeyEvent.KEYCODE_DEL) {
                        onRemove()
                        true
                    } else {
                        false
                    }
                }
                .tvFocusable(
                    focusedBorderColor = TvCinema.Accent,
                    cornerRadius = 14.dp,
                    borderWidth = 3.dp,
                    liteMode = isLowRam
                )
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg)
                .tvClickable(onClick = onPlay)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isTv) 104.dp else 90.dp)
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF1D2234), Color(0xFF28204D)))
                    )
            ) {
                if (req != null) {
                    AsyncImage(
                        model = req,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Text("🎬", fontSize = 26.sp)
                    }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xB30B0D14)))
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xD80B0D14))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "▶ ${item.progressPercent}%",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(Color(0x55FFFFFF))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(item.progress.coerceIn(0.03f, 1f))
                            .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = item.title,
                    color = titleColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    item.episodeLabel.takeIf { it.isNotBlank() },
                    item.remainingLabel.takeIf { it.isNotBlank() }
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        color = mutedColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!isTv) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xBF0B0D14))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Text("✕", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

