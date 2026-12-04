package com.garickbox.jecwebgo.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.garickbox.jecwebgo.data.network.TmdbMovie
import com.garickbox.jecwebgo.data.network.TmdbRepository
import com.garickbox.jecwebgo.ui.common.TvCinema
import com.garickbox.jecwebgo.ui.common.TvSupport
import com.garickbox.jecwebgo.ui.common.tvFocusable

@Composable
fun GenreMoviesSheet(
    title: String,
    emoji: String,
    loadMovies: suspend () -> List<TmdbMovie>,
    onDismiss: () -> Unit,
    onSearch: (title: String) -> Unit,
    onActorClick: (Int, String) -> Unit = { _, _ -> }
) {
    val ctx = LocalContext.current
    val isTv = remember(ctx) { TvSupport.isTvUi(ctx) }
    var movies by remember { mutableStateOf<List<TmdbMovie>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var detailsMovie by remember(title) { mutableStateOf<TmdbMovie?>(null) }

    LaunchedEffect(title) {
        loading = true
        movies = try { loadMovies() } catch (_: Exception) { emptyList() }
        loading = false
    }

    detailsMovie?.let { m ->
        TmdbDetailsDialog(m, onDismiss = { detailsMovie = null }, onSearch = onSearch, onActorClick = onActorClick)
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogWindowProvider = androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider
        androidx.compose.runtime.DisposableEffect(Unit) {
            dialogWindowProvider?.window?.let { w ->
                try {
                    w.statusBarColor = android.graphics.Color.TRANSPARENT
                    w.navigationBarColor = android.graphics.Color.TRANSPARENT
                    w.setLayout(
                        android.view.WindowManager.LayoutParams.MATCH_PARENT,
                        android.view.WindowManager.LayoutParams.MATCH_PARENT
                    )
                    androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
                    if (android.os.Build.VERSION.SDK_INT >= 28) {
                        w.attributes = w.attributes.apply {
                            layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    }
                } catch (_: Exception) {}
                val wic = androidx.core.view.WindowCompat.getInsetsController(w, w.decorView)
                wic.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                wic.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            onDispose { }
        }
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (isTv) TvCinema.Bg else MaterialTheme.colorScheme.background
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = if (isTv) 24.dp else 12.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(top = if (isTv) 12.dp else 6.dp, bottom = 8.dp),
                    color = if (isTv) TvCinema.Surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (isTv) TvCinema.BorderSubtle else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$emoji $title", style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold, color = if (isTv) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(36.dp).tvFocusable(focusedBorderColor = Color.White, cornerRadius = 10.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.05f)
                        ) {
                            Text("✕", fontSize = 18.sp, color = if (isTv) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))

                when {
                    loading -> Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    movies.isEmpty() -> Box(Modifier.fillMaxWidth().height(200.dp), Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            Text("Попробуйте другую категорию", fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 130.dp),
                        modifier = Modifier.fillMaxSize(),
                        // contentPadding(78) = NavBar (56) + margin (6) + зазор (8) + padding (8)
                        // НЕ navigationBarsPadding — наша панель это overlay, не системная
                        contentPadding = PaddingValues(bottom = 78.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(movies, key = { idx, m -> "m_${m.id}_$idx" }) { _, movie ->
                            MovieCard(movie) { detailsMovie = movie }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MovieCard(movie: TmdbMovie, onClick: () -> Unit) {
    val mctx = LocalContext.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusable(cornerRadius = 10.dp, scaleOnFocus = 1.03f)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp)
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            val url = remember(movie.id, movie.poster_file) { TmdbRepository.posterUrl(movie) }
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text("🎬", fontSize = 32.sp)
            }
            if (url.isNotBlank()) {
                val req = remember(url) {
                    coil.request.ImageRequest.Builder(mctx).data(url).size(400, 600).crossfade(false).build()
                }
                AsyncImage(model = req, contentDescription = movie.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop)
            }
            if (movie.rating > 0.0) {
                Box(Modifier.align(Alignment.TopStart).padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFFFFC107).copy(alpha = 0.95f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Text("★ ${"%.1f".format(movie.rating)}", fontSize = 10.sp,
                        color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
            if (movie.belongs_to_collection != null) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.92f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Text("📚", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            val scrimBrush = remember { Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))) }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp).background(scrimBrush))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp)) {
                if (movie.year.isNotBlank()) {
                    Text(movie.year, fontSize = 10.sp, color = Color.White.copy(alpha = 0.75f),
                        fontWeight = FontWeight.Bold)
                }
                Text(movie.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White)
            }
        }
    }
}
