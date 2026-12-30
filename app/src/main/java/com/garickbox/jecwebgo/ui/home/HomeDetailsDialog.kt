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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DetailsDialog(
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

