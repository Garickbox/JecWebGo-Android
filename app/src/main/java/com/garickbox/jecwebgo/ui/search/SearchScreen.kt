package com.garickbox.jecwebgo.ui.search

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.garickbox.jecwebgo.data.network.TmdbMovie
import com.garickbox.jecwebgo.data.store.BookmarkStore
import com.garickbox.jecwebgo.data.store.HistoryEntry
import com.garickbox.jecwebgo.data.store.HistoryStore
import com.garickbox.jecwebgo.domain.model.SearchItem
import com.garickbox.jecwebgo.ui.ai.AiSheet
import com.garickbox.jecwebgo.ui.common.DownloadFromMagnetFlow
import com.garickbox.jecwebgo.ui.common.PlayActions
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.handoff.TvCastDialog
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.launch

private val TvSearchAccent = Color(0xFF00D4FF)
private val TvSearchCardBg = Color(0xFF151923)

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

    var historyList by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var historyNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(isTv, s.loading, historyNonce) {
        if (isTv && !s.loading) {
            historyList = runCatching { HistoryStore.list(ctx).take(10) }.getOrDefault(emptyList())
        }
    }

    val voiceAvailable = remember(ctx) {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        runCatching { i.resolveActivity(ctx.packageManager) != null }.getOrDefault(false)
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            if (!spoken.isNullOrBlank()) {
                vm.onQuery(spoken)
                vm.search()
            }
        }
    }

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
                Modifier.fillMaxWidth().focusGroup(),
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
                if (isTv && voiceAvailable) {
                    Button(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Назовите фильм или сериал")
                            }
                            runCatching { voiceLauncher.launch(intent) }
                                .onFailure { ctx.toast("Голосовой ввод недоступен") }
                        },
                        modifier = Modifier.height(52.dp).tvFocusable(focusedBorderColor = TvSearchAccent, cornerRadius = 12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("🎤 Голос", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (isTv) {
                    Button(
                        onClick = { showAi = true },
                        modifier = Modifier.height(52.dp).tvFocusable(focusedBorderColor = TvSearchAccent, cornerRadius = 12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("🤖 ИИ", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (isTv && s.items.isEmpty() && historyList.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(historyList, key = { "hist_${it.query}" }) { h ->
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .tvFocusable(focusedBorderColor = TvSearchAccent, cornerRadius = 8.dp, borderWidth = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvSearchCardBg)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    vm.onQuery(h.query)
                                    vm.search()
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🕒 ${h.query}", color = Color(0xFFD6DCE8), fontSize = 12.sp, maxLines = 1)
                        }
                    }
                    item(key = "hist_clear") {
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .tvFocusable(focusedBorderColor = TvSearchAccent, cornerRadius = 8.dp, borderWidth = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF23181D))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    scope.launch {
                                        HistoryStore.clear(ctx)
                                        historyNonce++
                                    }
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🗑 Очистить", color = Color(0xFFFF8A80), fontSize = 11.sp, maxLines = 1)
                        }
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
                                isTv = isTv,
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
    isTv: Boolean = false,
    onPlayPhone: (SearchItem) -> Unit,
    onDownload: (SearchItem) -> Unit,
    onBookmark: (SearchItem) -> Unit,
    isCasting: Boolean = false,
    onCastTv: (SearchItem) -> Unit = {},
    onCastTvLongClick: (SearchItem) -> Unit = onCastTv
) {
    val cardColors = if (isTv) {
        CardDefaults.cardColors(containerColor = TvSearchCardBg, contentColor = Color.White)
    } else {
        CardDefaults.cardColors()
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = if (isTv) BorderStroke(1.dp, Color(0xFF263044)) else null,
        colors = cardColors
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 2, color = if (isTv) Color.White else Color.Unspecified)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.relased.isNotBlank()) Text("📅 ${item.relased}", fontSize = 12.sp, color = if (isTv) Color(0xFF9EA6B8) else MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.quality > 0) Text("${item.quality}p", fontSize = 12.sp, color = TvSearchAccent)
                if (item.videotype.isNotBlank()) Text(item.videotype.uppercase(), fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("📦 ${item.sizeName}", fontSize = 12.sp)
                Text("🔼 ${item.sid}", fontSize = 12.sp, color = if (isTv) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary)
                Text("🔽 ${item.pir}", fontSize = 12.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isTv) {
                    Button(
                        onClick = { onPlayPhone(item) },
                        modifier = Modifier.weight(2f).height(42.dp).tvFocusable(focusedBorderColor = TvSearchAccent, cornerRadius = 8.dp, scaleOnFocus = 1.03f),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) { Text("▶ Смотреть", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    OutlinedButton(
                        onClick = { onBookmark(item) },
                        modifier = Modifier.weight(1f).height(42.dp).tvFocusable(focusedBorderColor = TvSearchAccent, cornerRadius = 8.dp, scaleOnFocus = 1.03f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) { Text("🔖 В закладки", fontSize = 13.sp, maxLines = 1) }
                } else {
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
                        color = Color.Transparent,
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
}
