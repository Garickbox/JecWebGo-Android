package com.garickbox.jecwebgo.ui.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.garickbox.jecwebgo.data.download.DownloadRepository
import com.garickbox.jecwebgo.data.download.DownloadRequest
import com.garickbox.jecwebgo.data.model.GroupedTorrent
import com.garickbox.jecwebgo.data.network.TorrentItem
import com.garickbox.jecwebgo.domain.TorrentFile
import com.garickbox.jecwebgo.domain.TorrentRepository
import com.garickbox.jecwebgo.ui.common.PlayActions
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.handoff.TvCastDialog
import com.garickbox.jecwebgo.util.MagnetUtil
import com.garickbox.jecwebgo.util.TitleUtil
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.launch
import java.net.URLEncoder

private val PosterCardShape = RoundedCornerShape(10.dp)
private val PosterBadgeShape = RoundedCornerShape(6.dp)
private val PosterCardBg = Color(0xFF181A22)
private val PosterRatingBg = Color(0xFFFFC107)
private val PosterScrimBrush = Brush.verticalGradient(
    listOf(Color.Transparent, Color(0xE0000000))
)

private fun posterUrl(poster: String): String {
    if (poster.isBlank()) return ""
    if (poster.startsWith("posters/"))
        return "https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/" + poster
    return "https://ai-jecweb.garickwot.workers.dev/img?url=" + URLEncoder.encode(poster, "UTF-8")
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
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val localContentFocus = remember { FocusRequester() }
    val firstPosterFocus = contentFocusRequester ?: localContentFocus
    var didAutoFocusTv by remember { mutableStateOf(false) }

    LaunchedEffect(tvRefreshNonce) {
        if (tvRefreshNonce > 0) vm.refresh()
    }
    LaunchedEffect(isTv, s.loading, s.items.isNotEmpty()) {
        if (isTv && !s.loading && s.items.isNotEmpty() && !didAutoFocusTv) {
            didAutoFocusTv = true
            kotlinx.coroutines.delay(80)
            runCatching { firstPosterFocus.requestFocus() }
        }
    }
    var selected by remember { mutableStateOf<GroupedTorrent?>(null) }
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
            }
        }
        homeLifecycle.lifecycle.addObserver(obs)
        onDispose { homeLifecycle.lifecycle.removeObserver(obs) }
    }

    val content: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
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
                else -> LazyVerticalGrid(
                    columns = if (isTv) GridCells.Fixed(5) else GridCells.Adaptive(minSize = 140.dp),
                    modifier = Modifier.fillMaxSize().padding(horizontal = if (isTv) 12.dp else 8.dp),
                    contentPadding = PaddingValues(
                        top = if (isTv) 8.dp else 44.dp,
                        bottom = if (isTv) 18.dp else 96.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 8.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 8.dp)
                ) {
                    itemsIndexed(s.items, key = { idx, g -> "${g.cleanTitle}|${g.year}|$idx" }) { idx, g ->
                        val cardMod = if (idx == 0) Modifier.focusRequester(firstPosterFocus) else Modifier
                        GroupCard(g, isLowRam = isLowRam || isTv, modifier = cardMod) { selected = g }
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
            title = { Text("Нет интернета") },
            text = { Text("Проверьте подключение и попробуйте снова.") },
            confirmButton = { TextButton(onClick = { netCheckKey++ }) { Text("Повторить") } },
            dismissButton = { TextButton(onClick = { noNet = false }) { Text("Позже") } }
        )
    }

    selected?.let { g ->
        DetailsDialog(
            g = g,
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
                        .padding(6.dp)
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
        if (g.count > 1) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(PosterBadgeShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    "${g.count} разд.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onPrimary,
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
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) {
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
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailsDialog(
    g: GroupedTorrent,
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
                                        com.garickbox.jecwebgo.data.store.BookmarkStore.addRaw(ctx, item.title, item.magnet)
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
