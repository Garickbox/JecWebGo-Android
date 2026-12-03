package com.garickbox.jecwebgo.ui.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.handoff.TvCastDialog
import com.garickbox.jecwebgo.ui.player.PendingPlayer
import com.garickbox.jecwebgo.util.MagnetUtil
import com.garickbox.jecwebgo.util.TitleUtil
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.launch
import java.net.URLEncoder

private val PosterCardShape = RoundedCornerShape(10.dp)
private val PosterBadgeShape = RoundedCornerShape(6.dp)
private val PosterCardBg = Color(0xFF181A22)
private val PosterRatingBg = Color(0xFFFFC107)
private val TvAccent = Color(0xFF00D4FF)
private val TvPanelBg = Color(0xFF111520)
private val TvCardSurface = Color(0xFF171C2A)
private val PosterScrimBrush = Brush.verticalGradient(
    listOf(Color.Transparent, Color(0xE0000000))
)

private enum class TvHomeFilter(val label: String) {
    ALL("Все"),
    CONTINUE("▶ Продолжить"),
    BOOKMARKS("🔖 Закладки"),
    MOVIE("Фильмы"),
    SERIAL("Сериалы"),
    ANIME("Аниме"),
    CARTOON("Мульты")
}

private fun posterUrl(poster: String): String {
    if (poster.isBlank()) return ""
    if (poster.startsWith("posters/"))
        return "https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/" + poster
    return "https://ai-jecweb.garickwot.workers.dev/img?url=" + URLEncoder.encode(poster, "UTF-8")
}

private fun formatResumeMmSs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val sec = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSearch: (String) -> Unit,
    tvRefreshNonce: Int = 0,
    isTv: Boolean = false,
    isLowRam: Boolean = false,
    contentFocusRequester: FocusRequester? = null,
    vm: HomeViewModel = viewModel()
) {
    val s by vm.state.collectAsState()
    val pendingPlayer by PendingPlayer.data.collectAsState()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val localContentFocus = remember { FocusRequester() }
    val firstPosterFocus = contentFocusRequester ?: localContentFocus
    var didAutoFocusTv by remember { mutableStateOf(false) }

    var activeFilter by remember { mutableStateOf(TvHomeFilter.ALL) }
    var focusedGroup by remember { mutableStateOf<GroupedTorrent?>(null) }
    var playLogs by remember { mutableStateOf<List<PlayLogEntry>>(emptyList()) }
    var bookmarks by remember { mutableStateOf<List<Bookmark>>(emptyList()) }
    var userDataNonce by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<GroupedTorrent?>(null) }

    LaunchedEffect(tvRefreshNonce) {
        if (tvRefreshNonce > 0) vm.refresh()
    }

    LaunchedEffect(isTv, pendingPlayer == null, tvRefreshNonce, userDataNonce, selected) {
        if (isTv) {
            playLogs = runCatching { PlayLogStore.list(ctx).reversed() }.getOrDefault(emptyList())
            bookmarks = runCatching { BookmarkStore.list(ctx).reversed() }.getOrDefault(emptyList())
        }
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

    fun isGroupBookmarked(g: GroupedTorrent): Boolean {
        return g.items.any { it.magnet in bookmarkedMagnets }
    }

    val displayItems = remember(s.items, isTv, activeFilter, playLogs, bookmarks) {
        if (!isTv) return@remember s.items
        when (activeFilter) {
            TvHomeFilter.ALL -> s.items
            TvHomeFilter.MOVIE -> s.items.filter { it.mediaType == "movie" }
            TvHomeFilter.SERIAL -> s.items.filter { it.mediaType == "serial" }
            TvHomeFilter.ANIME -> s.items.filter { it.mediaType == "anime" }
            TvHomeFilter.CARTOON -> s.items.filter { it.mediaType == "cartoon" }
            TvHomeFilter.CONTINUE -> {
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
            TvHomeFilter.BOOKMARKS -> {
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
                                genre = "Закладка",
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
        }
    }

    LaunchedEffect(isTv, s.loading, displayItems.isNotEmpty(), activeFilter) {
        if (isTv && !s.loading && displayItems.isNotEmpty()) {
            if (focusedGroup == null || focusedGroup !in displayItems) {
                focusedGroup = displayItems.firstOrNull()
            }
            if (!didAutoFocusTv) {
                didAutoFocusTv = true
                kotlinx.coroutines.delay(80)
                runCatching { firstPosterFocus.requestFocus() }
            }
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

    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize()) {
            if (isTv) {
                // Панель категорий + «Продолжить» / «Закладки»
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusGroup()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    lazyItems(TvHomeFilter.entries, key = { it.name }) { flt ->
                        val isSel = activeFilter == flt
                        val extraCount = when (flt) {
                            TvHomeFilter.CONTINUE -> if (playLogs.isNotEmpty()) " (${playLogs.count { it.magnet.startsWith("magnet:") }})" else ""
                            TvHomeFilter.BOOKMARKS -> if (bookmarks.isNotEmpty()) " (${bookmarks.size})" else ""
                            else -> ""
                        }
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 8.dp, borderWidth = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) Color(0xFF1E3A4C) else Color(0xFF141822))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { activeFilter = flt }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${flt.label}$extraCount",
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSel) Color.White else Color(0xFFB4BCD0),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Лёгкий Spotlight-инфобар фиксированной высоты (0 лишних битмапов на 32-bit ТВ)
                val spot = focusedGroup ?: displayItems.firstOrNull()
                val spotLog = remember(spot, playLogs) { spot?.let { matchLogForGroup(it) } }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(TvPanelBg)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (spot != null) {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = spot.cleanTitle,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (spot.year.isNotBlank()) {
                                    Text(spot.year, color = Color(0xFF9EA6B8), fontSize = 12.sp)
                                }
                                if (spot.rating > 0.0) {
                                    Text("★ ${"%.1f".format(spot.rating)}", color = PosterRatingBg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                if (spot.genre.isNotBlank()) {
                                    Text(
                                        spot.genre,
                                        color = TvAccent.copy(alpha = 0.9f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    "· ${spot.count} разд.",
                                    color = Color(0xFF8C95A8),
                                    fontSize = 11.sp
                                )
                                if (spotLog != null && spotLog.position > 30_000L) {
                                    val ep = if (spotLog.fileIndex > 1) "S·#${spotLog.fileIndex} " else ""
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(TvAccent.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            "▶ ${ep}${formatResumeMmSs(spotLog.position)}",
                                            color = TvAccent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            val subLine = spot.description.ifBlank {
                                listOfNotNull(
                                    spot.director.takeIf { it.isNotBlank() }?.let { "Реж.: $it" },
                                    spot.actors.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                            }
                            Text(
                                text = subLine.ifBlank { "Нажмите OK для выбора раздачи и запуска просмотра" },
                                color = Color(0xFFA8B0C2),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                            Text("Выберите фильм или сериал", color = Color(0xFF8C95A8), fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    s.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                    s.items.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s.error ?: "Нет данных", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { vm.refresh() },
                                modifier = Modifier
                                    .focusRequester(firstPosterFocus)
                                    .tvFocusable(cornerRadius = 10.dp)
                            ) { Text("Загрузить") }
                        }
                    }
                    displayItems.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val emptyText = when (activeFilter) {
                                TvHomeFilter.CONTINUE -> "Нет сохранённой истории просмотра"
                                TvHomeFilter.BOOKMARKS -> "Закладок пока нет — добавляйте фильмы кнопкой 🔖"
                                else -> "В этой категории пока пусто"
                            }
                            Text(emptyText, color = Color(0xFFA8B0C2), fontSize = 14.sp)
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = { activeFilter = TvHomeFilter.ALL },
                                modifier = Modifier
                                    .focusRequester(firstPosterFocus)
                                    .tvFocusable(cornerRadius = 10.dp)
                            ) { Text("Показать все") }
                        }
                    }
                    else -> LazyVerticalGrid(
                        columns = if (isTv) GridCells.Fixed(5) else GridCells.Adaptive(minSize = 140.dp),
                        modifier = Modifier.fillMaxSize().padding(horizontal = if (isTv) 12.dp else 8.dp),
                        contentPadding = PaddingValues(
                            top = if (isTv) 2.dp else 44.dp,
                            bottom = if (isTv) 18.dp else 96.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 8.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 8.dp)
                    ) {
                        itemsIndexed(
                            displayItems,
                            key = { idx, g -> "${activeFilter.name}_${g.cleanTitle}|${g.year}|$idx" }
                        ) { idx, g ->
                            val logMatch = if (isTv) matchLogForGroup(g) else null
                            val progress = if (logMatch != null && logMatch.duration > 0L && logMatch.position > 30_000L) {
                                (logMatch.position.toFloat() / logMatch.duration.toFloat()).coerceIn(0.03f, 1f)
                            } else 0f
                            val isBookmarked = isTv && isGroupBookmarked(g)
                            val cardMod = (if (idx == 0) Modifier.focusRequester(firstPosterFocus) else Modifier)
                                .then(
                                    if (isTv) Modifier.onFocusChanged { st ->
                                        if (st.hasFocus) focusedGroup = g
                                    } else Modifier
                                )
                            GroupCard(
                                g = g,
                                isLowRam = isLowRam || isTv,
                                progressFraction = progress,
                                isBookmarked = isBookmarked,
                                modifier = cardMod
                            ) { selected = g }
                        }
                    }
                }
            }
        }
    }

    if (isTv) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0A))) {
            content()
        }
    } else {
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
            containerColor = if (isTv) TvCardSurface else MaterialTheme.colorScheme.surface,
            titleContentColor = if (isTv) Color.White else MaterialTheme.colorScheme.onSurface,
            textContentColor = if (isTv) Color(0xFFD6DCE8) else MaterialTheme.colorScheme.onSurfaceVariant,
            title = { Text("Нет интернета") },
            text = { Text("Проверьте подключение и попробуйте снова.") },
            confirmButton = {
                TextButton(
                    onClick = { netCheckKey++ },
                    modifier = Modifier.tvFocusable(cornerRadius = 8.dp)
                ) { Text("Повторить") }
            },
            dismissButton = {
                TextButton(
                    onClick = { noNet = false },
                    modifier = Modifier.tvFocusable(cornerRadius = 8.dp)
                ) { Text("Позже") }
            }
        )
    }

    selected?.let { g ->
        val savedLog = if (isTv) matchLogForGroup(g) else null
        DetailsDialog(
            g = g,
            isTv = isTv,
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
            onSearch = { onOpenSearch(g.cleanTitle); selected = null }
        )
    }
}

@Composable
private fun GroupCard(
    g: GroupedTorrent,
    isLowRam: Boolean = false,
    progressFraction: Float = 0f,
    isBookmarked: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ctx2 = LocalContext.current
    val url = remember(g.poster) { posterUrl(g.poster) }
    val req = remember(url, isLowRam) {
        if (url.isBlank()) null
        else coil.request.ImageRequest.Builder(ctx2)
            .data(url)
            .size(if (isLowRam) 180 else 360, if (isLowRam) 270 else 540)
            .crossfade(false)
            .build()
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .tvFocusable(cornerRadius = 10.dp, borderWidth = 3.dp)
            .clip(PosterCardShape)
            .background(PosterCardBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text("🎬", fontSize = 28.sp)
        }
        if (req != null) {
            AsyncImage(
                model = req,
                contentDescription = g.cleanTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        if (g.mediaType != "movie" && g.mediaType.isNotBlank()) {
            val label = when (g.mediaType) {
                "serial" -> "СЕРИАЛ"
                "anime" -> "АНИМЕ"
                "cartoon" -> "МУЛЬТ"
                "docu" -> "ДОК"
                else -> ""
            }
            if (label.isNotBlank()) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = if (progressFraction > 0f) 9.dp else 6.dp, end = 6.dp)
                        .clip(PosterBadgeShape)
                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.92f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(label, fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (g.rating > 0.0) {
            val ratingStr = remember(g.rating) { "★ %.1f".format(g.rating) }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(PosterBadgeShape)
                    .background(PosterRatingBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(ratingStr, fontSize = 10.sp, color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
        if (g.count > 1 || isBookmarked) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(PosterBadgeShape)
                    .background(if (isBookmarked) Color(0xFF00A0D0) else MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                val badgeTxt = when {
                    isBookmarked && g.count > 1 -> "🔖 ${g.count}"
                    isBookmarked -> "🔖"
                    else -> "${g.count} разд."
                }
                Text(
                    badgeTxt,
                    fontSize = 10.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(72.dp)
                .background(PosterScrimBrush)
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = if (progressFraction > 0f) 9.dp else 8.dp)
        ) {
            if (g.year.isNotBlank()) {
                Text(
                    g.year,
                    fontSize = 10.sp,
                    color = Color.White.copy(alpha = 0.75f),
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                g.cleanTitle,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontSize = 12.sp,
                color = Color.White
            )
        }
        if (progressFraction > 0f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.22f))
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .background(TvAccent)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailsDialog(
    g: GroupedTorrent,
    isTv: Boolean,
    savedLog: PlayLogEntry?,
    bookmarkedMagnets: Set<String>,
    onBookmarkChanged: () -> Unit,
    onRemoveFromContinue: (() -> Unit)?,
    onClose: () -> Unit,
    onPlay: (TorrentItem) -> Unit,
    onSearch: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pickerFor by remember { mutableStateOf<TorrentItem?>(null) }
    var filesFor by remember { mutableStateOf<List<TorrentFile>>(emptyList()) }
    var loadingFiles by remember { mutableStateOf(false) }
    var castTarget by remember { mutableStateOf<TorrentItem?>(null) }
    var quickCastMagnet by remember { mutableStateOf<String?>(null) }

    castTarget?.let { item ->
        TvCastDialog(
            magnet = item.magnet,
            title = item.title,
            poster = item.poster,
            description = item.description,
            onDismiss = { castTarget = null }
        )
    }

    pickerFor?.let { item ->
        FilePickerDialog(
            title = item.title,
            files = filesFor,
            loading = loadingFiles,
            onDismiss = { pickerFor = null },
            onConfirm = { picked: List<TorrentFile> ->
                picked.forEach { f ->
                    DownloadRepository.enqueue(ctx, DownloadRequest(
                        hash = MagnetUtil.hashOf(item.magnet),
                        fileIndex = f.id,
                        fileName = f.path.substringAfterLast("/"),
                        title = TitleUtil.cleanTitle(item.title),
                        magnet = item.magnet,
                        totalBytes = f.length
                    ))
                }
                ctx.toast("В очередь: ${picked.size}")
                pickerFor = null
                onClose()
            }
        )
    }

    if (isTv) {
        val playPrimaryFocus = remember { FocusRequester() }
        val primaryItem = remember(g.items, savedLog) {
            if (savedLog != null && savedLog.magnet.isNotBlank()) {
                g.items.firstOrNull { it.magnet == savedLog.magnet } ?: g.items.firstOrNull()
            } else g.items.firstOrNull()
        }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(60)
            runCatching { playPrimaryFocus.requestFocus() }
        }
        Dialog(
            onDismissRequest = onClose,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 940.dp)
                    .heightIn(max = 560.dp)
                    .padding(12.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF283246)),
                colors = CardDefaults.cardColors(containerColor = TvPanelBg, contentColor = Color.White)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Левая колонка: постер + метаданные + главная кнопка
                    Column(
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight()
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .width(104.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(PosterCardShape)
                                        .background(PosterCardBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val url = remember(g.poster) { posterUrl(g.poster) }
                                    if (url.isNotBlank()) {
                                        AsyncImage(
                                            model = url,
                                            contentDescription = g.cleanTitle,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Text("🎬", fontSize = 36.sp)
                                    }
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(g.cleanTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (g.rating > 0.0) {
                                            Text("★ %.1f".format(g.rating), fontSize = 13.sp, color = PosterRatingBg, fontWeight = FontWeight.Bold)
                                        }
                                        if (g.year.isNotBlank()) {
                                            Text(g.year, fontSize = 12.sp, color = Color(0xFFB4BCD0))
                                        }
                                    }
                                    if (g.genre.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(g.genre, fontSize = 11.sp, color = TvAccent)
                                    }
                                }
                            }
                            if (g.description.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(g.description, fontSize = 12.sp, lineHeight = 16.sp, color = Color(0xFFD0D6E4))
                            }
                            if (g.director.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text("🎬 Режиссёр: ${g.director}", fontSize = 11.sp, color = Color(0xFFB4BCD0))
                            }
                            if (g.actors.isNotBlank()) {
                                Text("🎭 В ролях: ${g.actors}", fontSize = 11.sp, color = Color(0xFF9EA6B8), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        if (primaryItem != null) {
                            val resumeLabel = if (savedLog != null && savedLog.position > 30_000L) {
                                val epTxt = if (savedLog.fileIndex > 1) "серия #${savedLog.fileIndex} · " else ""
                                "▶ Продолжить ($epTxt${formatResumeMmSs(savedLog.position)})"
                            } else "▶ Смотреть"
                            Button(
                                onClick = { onPlay(primaryItem); onClose() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .focusRequester(playPrimaryFocus)
                                    .tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 10.dp)
                            ) {
                                Text(resumeLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth().focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSearch,
                                modifier = Modifier.weight(1f).height(38.dp).tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text("🔍 Свежие", fontSize = 12.sp, maxLines = 1) }
                            if (onRemoveFromContinue != null) {
                                OutlinedButton(
                                    onClick = onRemoveFromContinue,
                                    modifier = Modifier.height(38.dp).tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8A80)),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) { Text("Скрыть", fontSize = 12.sp, maxLines = 1) }
                            }
                            OutlinedButton(
                                onClick = onClose,
                                modifier = Modifier.weight(1f).height(38.dp).tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) { Text("Закрыть", fontSize = 12.sp, maxLines = 1) }
                        }
                    }

                    // Правая колонка: раздачи для ТВ (без ⬇ и 📺)
                    Column(Modifier.weight(0.58f).fillMaxHeight()) {
                        Text(
                            "Раздачи (${g.count})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            lazyItems(g.items, key = { it.magnet + it.title }) { item ->
                                val isBk = item.magnet in bookmarkedMagnets
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(TvCardSurface)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(buildSpec(item), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TvAccent)
                                        Text(
                                            item.title,
                                            fontSize = 11.sp,
                                            color = Color(0xFFD0D6E4),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = { onPlay(item); onClose() },
                                        modifier = Modifier.height(38.dp).tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp)
                                    ) { Text("▶", fontSize = 14.sp) }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                if (isBk) {
                                                    BookmarkStore.removeByMagnet(ctx, item.magnet)
                                                    ctx.toast("Удалено из закладок")
                                                } else {
                                                    BookmarkStore.addRaw(ctx, item.title, item.magnet)
                                                    ctx.toast("В закладки: ${TitleUtil.cleanTitle(item.title)}")
                                                }
                                                onBookmarkChanged()
                                            }
                                        },
                                        modifier = Modifier.height(38.dp).tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = if (isBk) TvAccent else Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp)
                                    ) { Text(if (isBk) "★" else "🔖", fontSize = 14.sp) }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }

    Dialog(onDismissRequest = onClose) {
        Card(Modifier.fillMaxWidth().padding(8.dp)) {
            LazyColumn(Modifier.fillMaxWidth()) {
                item(key = "hdr") {
                    Box(Modifier.fillMaxWidth().height(210.dp)) {
                        val url = remember(g.poster) { posterUrl(g.poster) }
                        if (url.isNotBlank()) {
                            val req = remember(url) {
                                coil.request.ImageRequest.Builder(ctx)
                                    .data(url)
                                    .size(280, 420)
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
                            Box(Modifier.fillMaxSize(), Alignment.Center) { Text("🎬", fontSize = 64.sp) }
                        }
                    }
                    Column(Modifier.padding(12.dp)) {
                        Text(g.cleanTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (g.rating > 0.0)
                                Text("★ %.1f".format(g.rating), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                            if (g.year.isNotBlank()) { Spacer(Modifier.width(8.dp)); Text(g.year, fontSize = 12.sp) }
                            if (g.genre.isNotBlank()) { Spacer(Modifier.width(8.dp)); Text(g.genre, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        if (g.description.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(g.description, fontSize = 12.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        }
                        if (g.director.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Режиссёр: ${g.director}", fontSize = 11.sp)
                        }
                        if (g.actors.isNotBlank())
                            Text("В ролях: ${g.actors}", fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)

                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Раздачи (${g.count})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = onSearch,
                                modifier = Modifier.tvFocusable(cornerRadius = 8.dp, borderWidth = 2.dp)
                            ) { Text("🔍 Найти свежие") }
                        }
                    }
                }

                lazyItems(g.items, key = { it.magnet + it.title }) { item ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(buildSpec(item), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    item.title,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Button(
                                onClick = { onPlay(item); onClose() },
                                modifier = Modifier.height(36.dp).width(44.dp).tvFocusable(cornerRadius = 8.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) { Text("▶", fontSize = 14.sp) }
                            Spacer(Modifier.width(4.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .height(36.dp)
                                    .width(44.dp)
                                    .tvFocusable(cornerRadius = 8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        enabled = quickCastMagnet == null,
                                        onClick = {
                                            quickCastMagnet = item.magnet
                                            ctx.toast("📺 Запуск на ТВ...")
                                            scope.launch {
                                                val res = TvCastHelper.tryQuickCastSavedTarget(
                                                    ctx, item.magnet, item.title, item.poster, item.description
                                                )
                                                quickCastMagnet = null
                                                if (res != null && res.isSuccess) {
                                                    ctx.toast(res.getOrElse { "▶ Запущено на ТВ" })
                                                    onClose()
                                                } else {
                                                    castTarget = item
                                                }
                                            }
                                        },
                                        onLongClick = { castTarget = item }
                                    )
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (quickCastMagnet == item.magnet) "⏳" else "📺", fontSize = 14.sp)
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        BookmarkStore.addRaw(ctx, item.title, item.magnet)
                                        ctx.toast("В метки: ${item.title}")
                                    }
                                },
                                modifier = Modifier.height(36.dp).width(44.dp).tvFocusable(cornerRadius = 8.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) { Text("🔖", fontSize = 14.sp) }
                            Spacer(Modifier.width(4.dp))
                            Button(
                                onClick = {
                                    pickerFor = item
                                    loadingFiles = true
                                    filesFor = emptyList()
                                    scope.launch {
                                        try {
                                            val h = TorrentRepository.add(item.magnet) ?: MagnetUtil.hashOf(item.magnet)
                                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                                try { TorrentRepository.preload(h, 5, 4) } catch (_: Exception) {}
                                            }
                                            var got: List<TorrentFile> = emptyList()
                                            val deadline = System.currentTimeMillis() + 20000L
                                            while (System.currentTimeMillis() < deadline && got.isEmpty()) {
                                                got = TorrentRepository.getFiles(h)
                                                if (got.isEmpty()) kotlinx.coroutines.delay(1000)
                                            }
                                            filesFor = got
                                            if (got.isEmpty()) {
                                                ctx.toast("TorrServer не отдал файлы (нет пиров?)", android.widget.Toast.LENGTH_LONG)
                                            }
                                        } catch (e: Exception) {
                                            android.util.Log.e("JecWeb", "HomeScreen pickFiles fail: ${e.message}")
                                            ctx.toast("Ошибка: ${e.message?.take(60) ?: "unknown"}", android.widget.Toast.LENGTH_LONG)
                                        } finally {
                                            loadingFiles = false
                                        }
                                    }
                                },
                                modifier = Modifier.height(36.dp).width(44.dp).tvFocusable(cornerRadius = 8.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) { Text("⬇", fontSize = 14.sp) }
                        }
                        HorizontalDivider()
                    }
                }

                item(key = "close") {
                    OutlinedButton(
                        onClick = onClose,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .tvFocusable(cornerRadius = 8.dp)
                    ) {
                        Text("Закрыть")
                    }
                }
            }
        }
    }
}

private fun buildSpec(item: TorrentItem): String {
    val parts = mutableListOf<String>()
    val q = extractQuality(item.title)
    if (q.isNotBlank()) parts.add(q)
    val v = extractVoice(item.title)
    if (v.isNotBlank()) parts.add(v)
    if (item.size.isNotBlank()) parts.add(item.size)
    parts.add("🔼 ${item.seeds}")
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
