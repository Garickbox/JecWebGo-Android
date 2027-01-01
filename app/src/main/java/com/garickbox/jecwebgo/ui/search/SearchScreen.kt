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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.garickbox.jecwebgo.data.network.TmdbMovie
import com.garickbox.jecwebgo.data.store.PlayLogStore
import com.garickbox.jecwebgo.util.MagnetUtil
import com.garickbox.jecwebgo.data.store.BookmarkStore
import com.garickbox.jecwebgo.data.store.HistoryEntry
import com.garickbox.jecwebgo.data.store.HistoryStore
import com.garickbox.jecwebgo.domain.model.SearchItem
import com.garickbox.jecwebgo.ui.common.DownloadFromMagnetFlow
import com.garickbox.jecwebgo.ui.common.PlayActions
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.TvCinema
import com.garickbox.jecwebgo.ui.common.tvClickable
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.handoff.TvCastDialog
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    // Журнал воспроизведённых торрентов (PlayLogStore) для подсветки «смотрели»
    var playedMagnets by remember { mutableStateOf(setOf<String>()) }
    var playedHashes by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(s.items) {
        // Перезагрузка журнала при каждом новом списке результатов: после просмотра
        // и повторного поиска галочки должны появляться без пересоздания экрана.
        val logs = runCatching { PlayLogStore.list(ctx) }.getOrDefault(emptyList())
        playedMagnets = logs.mapNotNull { it.magnet.takeIf { m -> m.isNotBlank() } }.toSet()
        playedHashes = logs.mapNotNull { it.hash.takeIf { h -> h.isNotBlank() } }.map { it.lowercase() }.toSet()
    }
    fun isWatchedMagnet(m: String): Boolean {
        if (m in playedMagnets) return true
        val h = MagnetUtil.hashOf(m)
        return h.isNotBlank() && h in playedHashes
    }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var showTvInputDialog by remember { mutableStateOf(false) }
    var historyList by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var historyNonce by remember { mutableIntStateOf(0) }
    val localSearchFocus = remember { FocusRequester() }
    val searchAnchorFocus = contentFocusRequester ?: localSearchFocus
    val tvInputFieldFocus = remember { FocusRequester() }

    LaunchedEffect(isTv, resetKey) {
        if (isTv) {
            for (attempt in 0 until 4) {
                delay(if (attempt == 0) 60L else 50L)
                if (runCatching { searchAnchorFocus.requestFocus(); true }.getOrDefault(false)) break
            }
        }
    }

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

    var downloadFor by remember { mutableStateOf<SearchItem?>(null) }
    var castFor by remember { mutableStateOf<SearchItem?>(null) }
    var quickCastingMagnet by remember { mutableStateOf<String?>(null) }
    data class SheetReq(val title: String, val emoji: String, val loadMovies: suspend () -> List<TmdbMovie>)
    var sheetReq by remember { mutableStateOf<SheetReq?>(null) }

    val onPlayPhone: (SearchItem) -> Unit = { item ->
        scope.launch {
            val (p, d) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var poster = ""
                var desc = ""
                try {
                    val clean = com.garickbox.jecwebgo.util.TitleUtil.cleanTitle(item.title)
                    val yr = Regex("""\b(19|20)\d{2}\b""").find(item.title)?.value ?: ""
                    com.garickbox.jecwebgo.data.network.TmdbCache.load(ctx)
                    val localMatch = com.garickbox.jecwebgo.data.network.TmdbCache.findByTitle(item.title)
                        ?: com.garickbox.jecwebgo.data.network.TmdbCache.findByTitle(clean)
                    if (localMatch != null) {
                        poster = com.garickbox.jecwebgo.data.network.TmdbRepository.posterUrl(localMatch)
                        desc = localMatch.overview
                    }
                    if (poster.isBlank() || desc.isBlank()) {
                        val remote = com.garickbox.jecwebgo.data.network.TmdbRepository.searchMovieInfo(clean, yr)
                        if (remote != null) {
                            if (poster.isBlank() && remote.posterUrl.isNotBlank()) poster = remote.posterUrl
                            if (desc.isBlank() && remote.overview.isNotBlank()) desc = remote.overview
                        }
                    }
                } catch (_: Exception) {}
                poster to desc
            }
            PlayActions.playPhone(ctx, scope, item.magnet, item.title, p, d)
        }
    }
    val onDownload: (SearchItem) -> Unit = { item -> downloadFor = item }
    val onBookmark: (SearchItem) -> Unit = { item ->
        scope.launch {
            BookmarkStore.add(ctx, item)
            ctx.toast("В избранное: ${item.title}")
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

    Box(
        Modifier
            .fillMaxSize()
            .then(if (isTv) Modifier.background(TvCinema.Bg) else Modifier)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(
                    top = if (isTv) 68.dp else 8.dp,
                    start = if (isTv) 24.dp else 12.dp,
                    end = if (isTv) 24.dp else 12.dp,
                    bottom = 12.dp
                )
        ) {
            Row(
                Modifier.fillMaxWidth().focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isTv) {
                    // На ТВ — чистая D-pad кнопка вместо ловушки OutlinedTextField:
                    // Влево/Вправо/Вверх/Вниз никогда не застревают в курсоре, OK открывает ввод текста.
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .focusRequester(searchAnchorFocus)
                            .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 16.dp, borderWidth = 3.dp, liteMode = isLowRam)
                            .clip(RoundedCornerShape(16.dp))
                            .background(TvCinema.SurfaceRaised)
                            .tvClickable { showTvInputDialog = true }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = "Поиск",
                            tint = TvCinema.Accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (s.query.isBlank()) "Поиск фильмов, сериалов, озвучек…" else s.query,
                            color = if (s.query.isBlank()) TvCinema.Muted else Color.White,
                            fontSize = 15.sp,
                            fontWeight = if (s.query.isBlank()) FontWeight.Medium else FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvCinema.AccentSoft)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "OK — ввести",
                                color = Color(0xFFD8CCFF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (s.query.isNotBlank() || s.items.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .height(52.dp)
                                .tvFocusable(focusedBorderColor = Color(0xFFFF6B6B), cornerRadius = 16.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x33E53935))
                                .tvClickable { vm.reset() }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕ Сброс", color = Color(0xFFFFC4C4), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = s.query,
                        onValueChange = vm::onQuery,
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                    focusManager.moveFocus(FocusDirection.Down)
                                    true
                                } else false
                            },
                        placeholder = { Text("Поиск фильмов, сериалов, озвучек…") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { vm.search(); keyboard?.hide() }),
                        trailingIcon = {
                            IconButton(onClick = { vm.search(); keyboard?.hide() }) {
                                Icon(Icons.Filled.Search, "search")
                            }
                        },
                        shape = RoundedCornerShape(16.dp)
                    )
                }

                if (isTv && voiceAvailable) {
                    Box(
                        modifier = Modifier
                            .height(52.dp)
                            .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 16.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                            .clip(RoundedCornerShape(16.dp))
                            .background(TvCinema.SurfaceRaised)
                            .tvClickable {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Назовите фильм или сериал")
                                }
                                runCatching { voiceLauncher.launch(intent) }
                                    .onFailure { ctx.toast("Голосовой ввод недоступен") }
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎤 Голос", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (isTv && s.items.isEmpty() && historyList.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(historyList, key = { "hist_${it.query}" }) { h ->
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 17.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                .clip(RoundedCornerShape(17.dp))
                                .background(TvCinema.SurfaceRaised)
                                .tvClickable {
                                    vm.onQuery(h.query)
                                    vm.search()
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🕒 ${h.query}", color = TvCinema.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }
                    item(key = "hist_clear") {
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .tvFocusable(focusedBorderColor = Color(0xFFFF6B6B), cornerRadius = 17.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                .clip(RoundedCornerShape(17.dp))
                                .background(Color(0x33E53935))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    scope.launch {
                                        HistoryStore.clear(ctx)
                                        historyNonce++
                                    }
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🗑 Очистить", color = Color(0xFFFFB4B4), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    s.loading && s.items.isEmpty() -> Box(Modifier.fillMaxWidth().padding(36.dp), Alignment.Center) {
                        CircularProgressIndicator(color = if (isTv) TvCinema.Accent else MaterialTheme.colorScheme.primary)
                    }
                    s.error != null && s.items.isEmpty() -> Text(
                        "Ошибка: ${s.error}",
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.error
                    )
                    s.items.isEmpty() && s.query.isNotBlank() -> Text(
                        "Ничего не найдено по запросу «${s.query}»",
                        modifier = Modifier.padding(12.dp),
                        color = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurface
                    )
                    s.query.isBlank() && s.items.isEmpty() -> GenreGrid(
                        isTv = isTv,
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
                    else -> {
                        val visibleItems = remember(s.items, s.hideZeroSeeds, s.sort) {
                            filterAndSortSearchItems(s.items, s.hideZeroSeeds, s.sort)
                        }
                        val hiddenCount = s.items.size - visibleItems.size
                        Column(Modifier.fillMaxSize()) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth().focusGroup().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item(key = "filter_hide_dead") {
                                    val active = s.hideZeroSeeds
                                    Box(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .tvFocusable(
                                                focusedBorderColor = if (active) TvCinema.Accent else Color.White,
                                                cornerRadius = 17.dp,
                                                borderWidth = 2.5.dp,
                                                liteMode = isLowRam
                                            )
                                            .clip(RoundedCornerShape(17.dp))
                                            .background(
                                                when {
                                                    active -> TvCinema.Accent
                                                    isTv -> TvCinema.SurfaceRaised
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            )
                                            .tvClickable { vm.setHideZeroSeeds(!active) }
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val label = if (active && hiddenCount > 0) "Скрыть 0 сидов (-$hiddenCount)" else "Скрыть 0 сидов"
                                        Text(
                                            text = label,
                                            color = when {
                                                active -> Color.White
                                                isTv -> TvCinema.Text
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                                items(SearchSort.values().toList(), key = { "sort_${it.name}" }) { opt ->
                                    val selectedSort = s.sort == opt
                                    Box(
                                        modifier = Modifier
                                            .height(34.dp)
                                            .tvFocusable(
                                                focusedBorderColor = if (selectedSort) TvCinema.Accent else Color.White,
                                                cornerRadius = 17.dp,
                                                borderWidth = 2.5.dp,
                                                liteMode = isLowRam
                                            )
                                            .clip(RoundedCornerShape(17.dp))
                                            .background(
                                                when {
                                                    selectedSort && isTv -> Color.White
                                                    selectedSort -> MaterialTheme.colorScheme.primaryContainer
                                                    isTv -> TvCinema.Surface
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            )
                                            .tvClickable { vm.setSort(opt) }
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = opt.label,
                                            color = when {
                                                selectedSort && isTv -> Color(0xFF0B0D14)
                                                selectedSort -> MaterialTheme.colorScheme.onPrimaryContainer
                                                isTv -> TvCinema.Muted
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = if (selectedSort) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (visibleItems.isEmpty()) {
                                Box(Modifier.fillMaxWidth().padding(28.dp), Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            "Все раздачи скрыты фильтром «0 сидов»",
                                            color = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .height(36.dp)
                                                .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isTv) TvCinema.AccentSoft else MaterialTheme.colorScheme.secondaryContainer)
                                                .tvClickable { vm.setHideZeroSeeds(false) }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Показать все", color = if (isTv) Color.White else MaterialTheme.colorScheme.onSecondaryContainer, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(bottom = if (isTv) 28.dp else 96.dp)
                                ) {
                                    itemsIndexed(visibleItems, key = { idx, item -> "${item.magnet.hashCode()}_$idx" }) { _, it ->
                                        SearchCard(
                                            item = it,
                                            isTv = isTv,
                                            isLowRam = isLowRam,
                                            isWatched = isWatchedMagnet(it.magnet),
                                            onPlayPhone = onPlayPhone,
                                            onDownload = onDownload,
                                            onBookmark = onBookmark,
                                            isCasting = quickCastingMagnet == it.magnet,
                                            onCastTv = { item ->
                                                quickCastingMagnet = item.magnet
                                                ctx.toast("📺 Запуск на ТВ…")
                                                scope.launch {
                                                    val res = TvCastHelper.tryQuickCastSavedTarget(ctx, item.magnet, item.title)
                                                    quickCastingMagnet = null
                                                    if (res != null && res.isSuccess) {
                                                        ctx.toast(res.getOrElse { "▶ Запущено на ТВ" })
                                                    } else {
                                                        castFor = item
                                                    }
                                                }
                                            },
                                            onCastTvLongClick = { item -> castFor = item }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showTvInputDialog) {
            var draft by remember(showTvInputDialog) { mutableStateOf(s.query) }
            LaunchedEffect(Unit) {
                delay(100)
                runCatching { tvInputFieldFocus.requestFocus() }
                keyboard?.show()
            }
            AlertDialog(
                onDismissRequest = {
                    keyboard?.hide()
                    showTvInputDialog = false
                },
                containerColor = TvCinema.Surface,
                titleContentColor = Color.White,
                textContentColor = TvCinema.Text,
                title = { Text("🔍 Поиск на ТВ", fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(tvInputFieldFocus),
                        placeholder = { Text("Введите название фильма или сериала", color = TvCinema.Muted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = TvCinema.SurfaceRaised,
                            unfocusedContainerColor = TvCinema.BgElev,
                            focusedBorderColor = TvCinema.Accent,
                            unfocusedBorderColor = TvCinema.BorderSubtle,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = TvCinema.Text,
                            cursorColor = TvCinema.Accent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            keyboard?.hide()
                            showTvInputDialog = false
                            vm.onQuery(draft.trim())
                            if (draft.isNotBlank()) vm.search()
                        }),
                        shape = RoundedCornerShape(12.dp)
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            keyboard?.hide()
                            showTvInputDialog = false
                            vm.onQuery(draft.trim())
                            if (draft.isNotBlank()) vm.search()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TvCinema.Accent),
                        modifier = Modifier.tvFocusable(focusedBorderColor = Color.White, cornerRadius = 10.dp, liteMode = isLowRam)
                    ) { Text("Найти", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (draft.isNotBlank()) {
                            OutlinedButton(
                                onClick = { draft = "" },
                                modifier = Modifier.tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp, liteMode = isLowRam),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) { Text("Очистить") }
                        }
                        OutlinedButton(
                            onClick = {
                                keyboard?.hide()
                                showTvInputDialog = false
                            },
                            modifier = Modifier.tvFocusable(focusedBorderColor = Color.White, cornerRadius = 10.dp, liteMode = isLowRam),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) { Text("Отмена") }
                    }
                }
            )
        }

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
    isLowRam: Boolean = false,
    isWatched: Boolean = false,
    onPlayPhone: (SearchItem) -> Unit,
    onDownload: (SearchItem) -> Unit,
    onBookmark: (SearchItem) -> Unit,
    isCasting: Boolean = false,
    onCastTv: (SearchItem) -> Unit = {},
    onCastTvLongClick: (SearchItem) -> Unit = onCastTv
) {
    val cardColors = if (isTv) {
        CardDefaults.cardColors(
            containerColor = if (isWatched) TvCinema.SurfaceRaised else TvCinema.Surface,
            contentColor = TvCinema.Text
        )
    } else {
        CardDefaults.cardColors(
            containerColor = if (isWatched) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface
        )
    }
    val isDead = item.pir <= 0
    Card(
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = if (isDead) 0.68f else 1f },
        shape = RoundedCornerShape(14.dp),
        border = if (isTv) BorderStroke(1.dp, if (isWatched) TvCinema.Accent else TvCinema.BorderSubtle) else null,
        colors = cardColors
    ) {
        if (isTv) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.quality > 0) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(TvCinema.AccentSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("${item.quality}p", color = Color(0xFFD8CCFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (item.videotype.isNotBlank()) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0x1EFFFFFF))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(item.videotype.uppercase(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (item.relased.isNotBlank()) {
                            Text(item.relased, fontSize = 12.sp, color = TvCinema.Muted)
                        }
                        Text(item.sizeName, fontSize = 12.sp, color = TvCinema.Muted)
                        if (isDead) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0x339AA0B2))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("0 сидов", fontSize = 11.sp, color = TvCinema.Muted, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Text("▲ ${item.pir}", fontSize = 12.sp, color = TvCinema.Mint, fontWeight = FontWeight.Bold)
                        }
                        if (isWatched) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(TvCinema.AccentSoft)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("✓", color = Color(0xFFD8CCFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, color = Color.White)
                }

                Row(
                    modifier = Modifier.focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.03f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                            .tvClickable { onPlayPhone(item) }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) { Text("▶ Смотреть", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1) }

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 20.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                            .clip(CircleShape)
                            .background(Color(0x20FFFFFF))
                            .tvClickable { onBookmark(item) },
                        contentAlignment = Alignment.Center
                    ) { Text("🔖", fontSize = 14.sp) }
                }
            }
        } else {
            Column(Modifier.padding(12.dp)) {
                Text((if (isWatched) "✓ " else "") + item.title, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.relased.isNotBlank()) Text("📅 ${item.relased}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (item.quality > 0) Text("${item.quality}p", fontSize = 12.sp, color = TvCinema.Accent)
                    if (item.videotype.isNotBlank()) Text(item.videotype.uppercase(), fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("📦 ${item.sizeName}", fontSize = 12.sp)
                    if (isDead) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text("0 сидов", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        Text("▲ ${item.pir}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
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
