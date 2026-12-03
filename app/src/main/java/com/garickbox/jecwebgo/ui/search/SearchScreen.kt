package com.garickbox.jecwebgo.ui.search
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import android.widget.Toast
import androidx.compose.runtime.*
import com.garickbox.jecwebgo.ui.common.PlayActions
import com.garickbox.jecwebgo.data.store.BookmarkStore
import com.garickbox.jecwebgo.ui.ai.AiSheet
import com.garickbox.jecwebgo.data.network.TmdbGenre
import com.garickbox.jecwebgo.data.network.TmdbCategory
import com.garickbox.jecwebgo.data.network.TmdbMovie
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import com.garickbox.jecwebgo.ui.common.DownloadFromMagnetFlow
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.handoff.TvCastDialog
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.garickbox.jecwebgo.domain.model.SearchItem
import com.garickbox.jecwebgo.util.toast

@Composable
fun SearchScreen(
    pendingQuery: String? = null,
    onQueryConsumed: () -> Unit = {},
    resetKey: Int = 0,
    isTv: Boolean = false,
    isLowRam: Boolean = false,
    contentFocusRequester: FocusRequester? = null,
    vm: SearchViewModel = viewModel()
) {
    val s by vm.state.collectAsState()
    LaunchedEffect(pendingQuery) {
        pendingQuery?.let {
            vm.onQuery(it)
            vm.search()
            onQueryConsumed()
        }
    }

    LaunchedEffect(resetKey) {
        if (resetKey > 0) vm.reset()
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var showAi by remember { mutableStateOf(false) }
    // SheetReq — универсальный запрос: жанр/категория/актёр
    data class SheetReq(
        val title: String,
        val emoji: String,
        val loadMovies: suspend () -> List<TmdbMovie>
    )
    var sheetReq by remember { mutableStateOf<SheetReq?>(null) }
    var downloadFor by remember { mutableStateOf<SearchItem?>(null) }
    var castFor by remember { mutableStateOf<SearchItem?>(null) }
    var quickCastMagnet by remember { mutableStateOf<String?>(null) }
    val onPlayPhone: (SearchItem) -> Unit = { item ->
        scope.launch {
            val (p, d) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val hash = com.garickbox.jecwebgo.util.MagnetUtil.hashOf(item.magnet)
                val fromBase = try { com.garickbox.jecwebgo.domain.TorrentRepository.posterInfoByHash(ctx, hash) } catch (_: Exception) { null }
                val tmdbMatch = try { com.garickbox.jecwebgo.data.network.TmdbCache.findByTitle(item.title) } catch (_: Exception) { null }
                val tmdbPoster = tmdbMatch?.let {
                    if (it.poster_file.isNotBlank())
                        "https://cdn.jsdelivr.net/gh/Garickbox/JecWebGo-Android@data/posters_tmdb/${it.poster_file}"
                    else ""
                } ?: ""
                val tmdbDesc = tmdbMatch?.overview?.takeIf { it.isNotBlank() } ?: ""
                val poster = fromBase?.poster?.takeIf { it.isNotBlank() }
                    ?: tmdbPoster.takeIf { it.isNotBlank() }
                    ?: ""
                val desc = fromBase?.description?.takeIf { it.isNotBlank() }
                    ?: tmdbDesc.takeIf { it.isNotBlank() }
                    ?: ""
                android.util.Log.d("JecWeb", "onPlayPhone: hash=${hash.take(8)} base=${fromBase != null} tmdb=${tmdbMatch != null} poster=$poster descLen=${desc.length}")
                poster to desc
            }
            PlayActions.playPhone(ctx, scope, item.magnet, item.title, p, d)
        }
    }
    val onDownload: (SearchItem) -> Unit = { item -> downloadFor = item }
    val onBookmark: (SearchItem) -> Unit = { item ->
        scope.launch {
            BookmarkStore.add(ctx, item)
            ctx.toast("В закладки: ${item.title}")
        }
    }

    downloadFor?.let { item ->
        DownloadFromMagnetFlow(
            magnet = item.magnet,
            title = item.title,
            onDismiss = { downloadFor = null }
        )
    }
    castFor?.let { item ->
        TvCastDialog(
            magnet = item.magnet,
            title = item.title,
            onDismiss = { castFor = null }
        )
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(top = 8.dp, start = 12.dp, end = 12.dp, bottom = 12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = s.query,
                onValueChange = vm::onQuery,
                modifier = Modifier
                    .weight(1f)
                    .then(if (contentFocusRequester != null) Modifier.focusRequester(contentFocusRequester) else Modifier)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                            focusManager.moveFocus(FocusDirection.Down)
                            true
                        } else false
                    },
                placeholder = { Text("Поиск фильмов и сериалов…") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search(); keyboard?.hide() }),
                trailingIcon = {
                    IconButton(
                        onClick = { vm.search(); keyboard?.hide() },
                        modifier = Modifier.tvFocusable(cornerRadius = 8.dp, borderWidth = 2.dp)
                    ) { Icon(Icons.Filled.Search, "search") }
                },
                shape = RoundedCornerShape(12.dp)
            )
            if (isTv) {
                Button(
                    onClick = { showAi = true },
                    modifier = Modifier.height(52.dp).tvFocusable(cornerRadius = 12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Text("🤖 ИИ", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                s.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() }
                s.error != null -> Text("Ошибка: ${s.error}", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
                s.items.isEmpty() && s.query.isNotBlank() -> Text("Ничего не найдено", Modifier.padding(12.dp))
                s.query.isBlank() && s.items.isEmpty() -> GenreGrid(
                    isLowRam = isLowRam || isTv,
                    onGenreClick = { g ->
                        sheetReq = SheetReq(g.name, g.emoji) {
                            com.garickbox.jecwebgo.data.network.TmdbCache.byGenre(ctx, g.id)
                        }
                    },
                    onCategoryClick = { c ->
                        sheetReq = SheetReq(c.name, c.emoji) {
                            com.garickbox.jecwebgo.data.network.TmdbCache.load(ctx)?.byCategory(c.key) ?: emptyList()
                        }
                    },
                    onActorClick = { actor ->
                        sheetReq = SheetReq(actor.name, "🎭") {
                            com.garickbox.jecwebgo.data.network.TmdbCache.byActorId(ctx, actor.id)
                        }
                    }
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 72.dp)
                ) {
                    itemsIndexed(s.items, key = { idx, item -> "${item.magnet}_$idx" }) { _, item ->
                        SearchCard(
                            item = item,
                            onPlayPhone = onPlayPhone,
                            onDownload = onDownload,
                            onBookmark = onBookmark,
                            isCasting = quickCastMagnet == item.magnet,
                            onCastTv = { targetItem ->
                                if (quickCastMagnet == null) {
                                    quickCastMagnet = targetItem.magnet
                                    ctx.toast("📺 Запуск на ТВ...")
                                    scope.launch {
                                        val res = TvCastHelper.tryQuickCastSavedTarget(
                                            ctx, targetItem.magnet, targetItem.title
                                        )
                                        quickCastMagnet = null
                                        if (res != null && res.isSuccess) {
                                            ctx.toast(res.getOrElse { "▶ Запущено на ТВ" })
                                        } else {
                                            castFor = targetItem
                                        }
                                    }
                                }
                            },
                            onCastTvLongClick = { castFor = it }
                        )
                    }
                }
            }
        }
    }
        if (!isTv) {
            FloatingActionButton(
                onClick = { showAi = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .tvFocusable(cornerRadius = 16.dp)
            ) { Text("🤖", fontSize = 20.sp) }
        }
        if (showAi) AiSheet(
            onDismiss = { showAi = false },
            onSearch = { q, _ -> vm.onQuery(q); vm.search(); showAi = false }
        )
        sheetReq?.let { req ->
            GenreMoviesSheet(
                title = req.title,
                emoji = req.emoji,
                loadMovies = req.loadMovies,
                onDismiss = { sheetReq = null },
                onSearch = { title -> vm.onQuery(title); vm.search(); sheetReq = null },
                onActorClick = { personId, personName ->
                    // Переключаем Sheet на фильмографию актёра
                    // (detailsMovie внутри GenreMoviesSheet сбросится через remember(title))
                    sheetReq = SheetReq(personName, "🎭") {
                        com.garickbox.jecwebgo.data.network.TmdbCache.byActorId(ctx, personId)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchCard(
    item: SearchItem,
    onPlayPhone: (SearchItem) -> Unit,
    onDownload: (SearchItem) -> Unit,
    onBookmark: (SearchItem) -> Unit,
    isCasting: Boolean = false,
    onCastTv: (SearchItem) -> Unit = {},
    onCastTvLongClick: (SearchItem) -> Unit = onCastTv
) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.relased.isNotBlank()) Text("📅 ${item.relased}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.quality > 0) Text("${item.quality}p", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                if (item.videotype.isNotBlank()) Text(item.videotype.uppercase(), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("📦 ${item.sizeName}", fontSize = 12.sp)
                Text("🔼 ${item.sid}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                Text("🔽 ${item.pir}", fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onPlayPhone(item) },
                    modifier = Modifier.weight(1f).height(40.dp).tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.03f),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("▶", fontSize = 16.sp, maxLines = 1) }
                Button(
                    onClick = { onDownload(item) },
                    modifier = Modifier.weight(1f).height(40.dp).tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.03f),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                ) { Text("⬇", fontSize = 16.sp, maxLines = 1) }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.03f)
                        .combinedClickable(
                            enabled = !isCasting,
                            onClick = { onCastTv(item) },
                            onLongClick = { onCastTvLongClick(item) }
                        )
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (isCasting) "⏳" else "📺", fontSize = 16.sp, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = { onBookmark(item) },
                    modifier = Modifier.weight(1f).height(40.dp).tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.03f),
                    contentPadding = PaddingValues(0.dp)
                ) { Text("🔖", fontSize = 16.sp, maxLines = 1) }
            }
        }
    }
}
