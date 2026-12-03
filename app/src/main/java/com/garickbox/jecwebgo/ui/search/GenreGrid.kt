package com.garickbox.jecwebgo.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
private const val HERO_ACTORS_TV = 24
private val TileCardShape = RoundedCornerShape(10.dp)

@Composable
fun GenreGrid(
    onGenreClick: (TmdbGenre) -> Unit,
    onCategoryClick: (TmdbCategory) -> Unit,
    onActorClick: (TmdbActor) -> Unit,
    isLowRam: Boolean = false
) {
    val ctx = LocalContext.current
    // Seed для рандома — rememberSaveable, стабилен при пересоздании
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
        // Если TmdbCache уже в памяти — мгновенно (0 сек)
        val cached = TmdbCache.peek()
        if (cached != null) {
            genres = if (cached.genres.isNotEmpty()) cached.genres else FALLBACK_GENRES
            allActors = cached.top_actors
            isLoading = false
            android.util.Log.d("JecWeb", "GenreGrid: from cache ${cached.movies.size} movies")
            return@LaunchedEffect
        }
        // Первый раз — загрузка с прогрессом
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
            android.util.Log.e("JecWeb", "GenreGrid load fail: ${e.message}")
            loadError = e.message
        } finally {
            isLoading = false
        }
    }

    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                if (progressTotal > 0) {
                    val readMb = progressRead / 1048576.0
                    val totalMb = progressTotal / 1048576.0
                    val pct = (progressRead * 100 / progressTotal).toInt()
                    Text("Загрузка базы $pct%",
                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text("%.1f / %.1f MB".format(readMb, totalMb),
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Загрузка базы...",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Text("Первый запуск — потом мгновенно",
                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    modifier = Modifier.tvFocusable(cornerRadius = 10.dp)
                ) { Text("Сбросить кэш") }
            }
        }
        return
    }

    val actorLimit = if (isLowRam) HERO_ACTORS_TV else HERO_ACTORS
    // heroActors — стабильны пока seed и allActors не меняются
    val heroActors = remember(allActors, seed, actorLimit) {
        if (allActors.isEmpty()) emptyList()
        else allActors.shuffled(Random(seed)).take(actorLimit)
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(vertical = 4.dp),
        contentPadding = PaddingValues(bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "hdr_genres") { SectionHeader("Жанры") }
        val genreRows = genres.chunked(6)
        genreRows.forEachIndexed { rIdx, rowGenres ->
            item(key = "g_row_$rIdx") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowGenres.forEach { g ->
                        TileCard(emoji = g.emoji, name = g.name, modifier = Modifier.weight(1f)) { onGenreClick(g) }
                    }
                    repeat(6 - rowGenres.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        item(key = "hdr_cats") {
            Spacer(Modifier.height(4.dp))
            SectionHeader("Категории")
        }
        val catRows = TMDB_CATEGORIES.chunked(6)
        catRows.forEachIndexed { rIdx, rowCats ->
            item(key = "c_row_$rIdx") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rowCats.forEach { c ->
                        TileCard(emoji = c.emoji, name = c.name, modifier = Modifier.weight(1f)) { onCategoryClick(c) }
                    }
                    repeat(6 - rowCats.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        if (heroActors.isNotEmpty()) {
            item(key = "hdr_actors") {
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🎭 Актёры · ${heroActors.size} из ${allActors.size}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { showAllActors = true },
                        modifier = Modifier.tvFocusable(cornerRadius = 8.dp, borderWidth = 2.dp, scaleOnFocus = 1.04f)
                    ) {
                        Text("🔍 Все", fontSize = 11.sp)
                    }
                    TextButton(
                        onClick = { seed = Random.nextInt() },
                        modifier = Modifier.tvFocusable(cornerRadius = 8.dp, borderWidth = 2.dp, scaleOnFocus = 1.04f)
                    ) {
                        Text("🎲", fontSize = 11.sp)
                    }
                }
            }
            val rows = heroActors.chunked(6)
            rows.forEachIndexed { rIdx, rowActors ->
                item(key = "a_row_${seed}_$rIdx") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowActors.forEach { actor ->
                            ActorTile(
                                actor = actor,
                                modifier = Modifier.weight(1f),
                                onClick = { onActorClick(actor) }
                            )
                        }
                        repeat(6 - rowActors.size) { Spacer(Modifier.weight(1f)) }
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
private fun SectionHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
}

@Composable
private fun TileCard(emoji: String, name: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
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

@Composable
private fun ActorTile(actor: TmdbActor, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val url = remember(actor.id, actor.profile_file) { TmdbRepository.actorPhotoUrl(actor.profile_file) }
    Column(
        modifier
            .aspectRatio(0.7f)
            .tvFocusable(cornerRadius = 10.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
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
                Text("🎭", fontSize = 20.sp)
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(actor.name,
            fontSize = 8.sp, fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 1.dp))
    }
}
