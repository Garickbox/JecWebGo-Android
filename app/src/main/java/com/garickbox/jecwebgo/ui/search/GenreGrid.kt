package com.garickbox.jecwebgo.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.garickbox.jecwebgo.data.network.TMDB_CATEGORIES
import com.garickbox.jecwebgo.data.network.TmdbActor
import com.garickbox.jecwebgo.data.network.TmdbCache
import com.garickbox.jecwebgo.data.network.TmdbCategory
import com.garickbox.jecwebgo.data.network.TmdbGenre
import com.garickbox.jecwebgo.data.network.TmdbRepository
import com.garickbox.jecwebgo.ui.common.TvCinema
import com.garickbox.jecwebgo.ui.common.tvFocusable
import kotlin.random.Random

private val FALLBACK_GENRES = listOf(
    TmdbGenre(28, "Боевик", "💥"),
    TmdbGenre(35, "Комедия", "😂"),
    TmdbGenre(878, "Фантастика", "🚀"),
    TmdbGenre(27, "Ужасы", "👻"),
    TmdbGenre(18, "Драма", "🎭"),
    TmdbGenre(9648, "Детектив", "🕵️"),
    TmdbGenre(10749, "Мелодрама", "💕"),
    TmdbGenre(12, "Приключения", "🗺️"),
    TmdbGenre(14, "Фэнтези", "🏰"),
    TmdbGenre(10752, "Военный", "⚔️"),
    TmdbGenre(16, "Мультфильм", "🎨"),
    TmdbGenre(36, "Исторический", "📜")
)

private const val HERO_ACTORS = 72
private const val HERO_ACTORS_TV = 20
private val TileCardShape = RoundedCornerShape(12.dp)

@Composable
fun GenreGrid(
    onGenreClick: (TmdbGenre) -> Unit,
    onCategoryClick: (TmdbCategory) -> Unit,
    onActorClick: (TmdbActor) -> Unit,
    isTv: Boolean = false,
    isLowRam: Boolean = false
) {
    val ctx = LocalContext.current
    var seed by rememberSaveable { mutableIntStateOf(Random.nextInt()) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var genres by remember { mutableStateOf<List<TmdbGenre>>(FALLBACK_GENRES) }
    var allActors by remember { mutableStateOf<List<TmdbActor>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var progressRead by remember { mutableLongStateOf(0L) }
    var progressTotal by remember { mutableLongStateOf(0L) }
    var showAllActors by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reloadKey) {
        val cached = TmdbCache.peek()
        if (cached != null) {
            genres = if (cached.genres.isNotEmpty()) cached.genres else FALLBACK_GENRES
            allActors = cached.top_actors
            isLoading = false
            return@LaunchedEffect
        }
        isLoading = true
        loadError = null
        try {
            val data = TmdbCache.load(ctx) { read, total ->
                progressRead = read
                progressTotal = total
            }
            if (data != null) {
                genres = if (data.genres.isNotEmpty()) data.genres else FALLBACK_GENRES
                allActors = data.top_actors
            } else {
                loadError = "Не удалось загрузить базу"
            }
        } catch (e: Exception) {
            loadError = e.message
        } finally {
            isLoading = false
        }
    }

    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = if (isTv) TvCinema.Accent else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                if (progressTotal > 0) {
                    val readMb = progressRead / 1048576.0
                    val totalMb = progressTotal / 1048576.0
                    val pct = (progressRead * 100 / progressTotal).toInt()
                    Text("Загрузка базы $pct%",
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = if (isTv) Color.White else MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text("%.1f / %.1f MB".format(readMb, totalMb),
                        fontSize = 11.sp, color = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Загрузка базы...",
                        fontSize = 13.sp, color = if (isTv) TvCinema.Muted else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }

    if (loadError != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("⚠️", fontSize = 48.sp)
                Spacer(Modifier.height(8.dp))
                Text(loadError ?: "Ошибка", color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        TmdbCache.invalidate()
                        reloadKey++
                    },
                    modifier = Modifier.tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 10.dp)
                ) { Text("Сбросить кэш") }
            }
        }
        return
    }

    val actorLimit = if (isTv || isLowRam) HERO_ACTORS_TV else HERO_ACTORS
    val heroActors = remember(allActors, seed, actorLimit) {
        if (allActors.isEmpty()) emptyList()
        else allActors.shuffled(Random(seed)).take(actorLimit)
    }
    val tileCols = if (isTv) 4 else 6
    val actorCols = if (isTv) 5 else 6

    LazyColumn(
        Modifier.fillMaxSize().padding(vertical = 4.dp),
        contentPadding = PaddingValues(bottom = if (isTv) 32.dp else 80.dp),
        verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 8.dp)
    ) {
        item(key = "hdr_genres") { SectionHeader("Жанры", isTv = isTv) }
        val genreRows = genres.chunked(tileCols)
        genreRows.forEachIndexed { rIdx, rowGenres ->
            item(key = "g_row_$rIdx") {
                Row(
                    Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 6.dp)
                ) {
                    rowGenres.forEach { g ->
                        TileCard(emoji = g.emoji, name = g.name, isTv = isTv, isLowRam = isLowRam, modifier = Modifier.weight(1f)) {
                            onGenreClick(g)
                        }
                    }
                    repeat(tileCols - rowGenres.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        item(key = "hdr_cats") {
            Spacer(Modifier.height(6.dp))
            SectionHeader("Категории и подборки", isTv = isTv)
        }
        val catRows = TMDB_CATEGORIES.chunked(tileCols)
        catRows.forEachIndexed { rIdx, rowCats ->
            item(key = "c_row_$rIdx") {
                Row(
                    Modifier.fillMaxWidth().focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 6.dp)
                ) {
                    rowCats.forEach { c ->
                        TileCard(emoji = c.emoji, name = c.name, isTv = isTv, isLowRam = isLowRam, modifier = Modifier.weight(1f)) {
                            onCategoryClick(c)
                        }
                    }
                    repeat(tileCols - rowCats.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (heroActors.isNotEmpty()) {
            item(key = "hdr_actors") {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth().focusGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "🎭 Актёры · ${heroActors.size} из ${allActors.size}",
                        fontSize = if (isTv) 16.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isTv) Color.White else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 10.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isTv) TvCinema.SurfaceRaised else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showAllActors = true }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔍 Все", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (isTv) Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 10.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isTv) TvCinema.SurfaceRaised else MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { seed = Random.nextInt() }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎲 Ещё", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (isTv) Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            val rows = heroActors.chunked(actorCols)
            rows.forEachIndexed { rIdx, rowActors ->
                item(key = "a_row_${seed}_$rIdx") {
                    Row(
                        Modifier.fillMaxWidth().focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 6.dp)
                    ) {
                        rowActors.forEach { actor ->
                            ActorTile(
                                actor = actor,
                                isTv = isTv,
                                isLowRam = isLowRam,
                                modifier = Modifier.weight(1f),
                                onClick = { onActorClick(actor) }
                            )
                        }
                        repeat(actorCols - rowActors.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    if (showAllActors) {
        AllActorsDialog(
            actors = allActors,
            onActorClick = { a ->
                showAllActors = false
                onActorClick(a)
            },
            onDismiss = { showAllActors = false }
        )
    }
}

@Composable
private fun SectionHeader(text: String, isTv: Boolean) {
    Text(
        text = text,
        fontSize = if (isTv) 16.sp else 14.sp,
        fontWeight = FontWeight.Bold,
        color = if (isTv) TvCinema.Text else MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun TileCard(
    emoji: String,
    name: String,
    isTv: Boolean,
    isLowRam: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    if (isTv) {
        Surface(
            modifier = modifier
                .height(58.dp)
                .onFocusChanged { focused = it.hasFocus }
                .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 12.dp, borderWidth = 3.dp, liteMode = isLowRam)
                .clip(TileCardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                ),
            shape = TileCardShape,
            color = if (focused) TvCinema.SurfaceRaised else TvCinema.Surface,
            border = BorderStroke(1.dp, if (focused) Color.White else TvCinema.BorderSubtle)
        ) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(emoji, fontSize = 22.sp)
                Text(
                    name,
                    fontSize = 13.sp,
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = Color.White
                )
            }
        }
    } else {
        Box(
            modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(TileCardShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .tvFocusable(cornerRadius = 10.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        ) {
            Column(
                Modifier.fillMaxSize().padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(emoji, fontSize = 20.sp)
                Spacer(Modifier.height(2.dp))
                Text(name, fontSize = 9.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun ActorTile(
    actor: TmdbActor,
    isTv: Boolean,
    isLowRam: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val url = remember(actor.id, actor.profile_file) { TmdbRepository.actorPhotoUrl(actor.profile_file) }
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier
            .onFocusChanged { focused = it.hasFocus }
            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 12.dp, borderWidth = 2.5.dp, liteMode = isLowRam)
            .clip(TileCardShape)
            .background(if (isTv) (if (focused) TvCinema.SurfaceRaised else TvCinema.Surface) else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(if (isTv) 8.dp else 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth(if (isTv) 0.72f else 1f)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(if (isTv) TvCinema.BgElev else MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (url.isNotBlank()) {
                val actCtx = LocalContext.current
                val req = remember(url) {
                    coil.request.ImageRequest.Builder(actCtx)
                        .data(url)
                        .size(160, 160)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = actor.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text("🎭", fontSize = 22.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            actor.name,
            fontSize = if (isTv) 11.sp else 8.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = if (isTv) (if (focused) Color.White else TvCinema.Text) else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
