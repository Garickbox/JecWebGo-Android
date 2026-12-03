package com.garickbox.jecwebgo.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.garickbox.jecwebgo.data.network.TmdbMovie
import com.garickbox.jecwebgo.data.network.TmdbRepository
import com.garickbox.jecwebgo.ui.common.TvCinema
import com.garickbox.jecwebgo.ui.common.TvSupport
import com.garickbox.jecwebgo.ui.common.tvFocusable
import kotlinx.coroutines.delay

@Composable
fun TmdbDetailsDialog(
    movie: TmdbMovie,
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onActorClick: (Int, String) -> Unit = { _, _ -> }
) {
    val ctx = LocalContext.current
    val isTv = remember(ctx) { TvSupport.isTvUi(ctx) }
    val searchBtnFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { searchBtnFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = !isTv)
    ) {
        Box(
            Modifier
                .then(if (isTv) Modifier.fillMaxSize().background(TvCinema.Bg) else Modifier.fillMaxWidth().padding(8.dp).heightIn(max = 700.dp).clip(RoundedCornerShape(18.dp)).background(TvCinema.Bg))
        ) {
            val posterUrl = remember(movie.id) { TmdbRepository.posterUrl(movie) }
            if (isTv && posterUrl.isNotBlank()) {
                Box(
                    Modifier
                        .fillMaxWidth(0.55f)
                        .height(340.dp)
                        .align(Alignment.TopEnd)
                ) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = movie.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(
                                0.0f to TvCinema.Bg,
                                0.35f to TvCinema.Bg.copy(alpha = 0.92f),
                                0.68f to TvCinema.Bg.copy(alpha = 0.48f),
                                1.0f to TvCinema.Bg.copy(alpha = 0.08f)
                            )
                        )
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.6f to Color.Transparent,
                                1.0f to TvCinema.Bg
                            )
                        )
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isTv) 36.dp else 16.dp, vertical = if (isTv) 24.dp else 16.dp)
            ) {
                if (!isTv && posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = movie.title,
                        modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.height(12.dp))
                }

                Column(Modifier.then(if (isTv) Modifier.fillMaxWidth(0.68f) else Modifier.fillMaxWidth())) {
                    movie.belongs_to_collection?.let { col ->
                        Text(
                            "СЕРИЯ · ${col.name.uppercase()}",
                            color = TvCinema.Gold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(Modifier.height(4.dp))
                    }

                    Text(
                        movie.title,
                        color = Color.White,
                        fontSize = if (isTv) 28.sp else 20.sp,
                        lineHeight = if (isTv) 32.sp else 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    if (movie.original_title.isNotBlank() && movie.original_title != movie.title) {
                        Spacer(Modifier.height(3.dp))
                        Text(movie.original_title, color = TvCinema.Muted, fontSize = 13.sp)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (movie.rating > 0) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TvCinema.Gold)
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text("★ %.1f".format(movie.rating), color = TvCinema.GoldInk, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                        if (movie.year.isNotBlank()) {
                            TmdbPill(movie.year)
                        }
                        if (movie.runtime > 0) {
                            TmdbPill("${movie.runtime} мин")
                        }
                        if (movie.original_language.isNotBlank()) {
                            TmdbPill(movie.original_language.uppercase())
                        }
                    }

                    if (movie.genres.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            movie.genres.take(5).forEach { g ->
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(TvCinema.AccentSoft)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(g, color = Color(0xFFD8CCFF), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    if (movie.tagline.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "«${movie.tagline}»",
                            fontStyle = FontStyle.Italic,
                            color = TvCinema.Gold.copy(alpha = 0.9f),
                            fontSize = 13.sp
                        )
                    }

                    if (movie.overview.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            movie.overview,
                            color = Color(0xFFD5D9E8),
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                    }

                    if (movie.director.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Режиссёр: ${movie.director}", color = TvCinema.Muted, fontSize = 12.sp)
                    }

                    if (movie.budget > 0 || movie.revenue > 0) {
                        Spacer(Modifier.height(4.dp))
                        val parts = mutableListOf<String>()
                        if (movie.budget > 0) parts.add("Бюджет: ${formatMoney(movie.budget)}")
                        if (movie.revenue > 0) parts.add("Сборы: ${formatMoney(movie.revenue)}")
                        Text(parts.joinToString(" · "), color = TvCinema.Muted, fontSize = 12.sp)
                    }
                }

                if (movie.cast_details.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text("В ролях", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        movie.cast_details.take(10).forEach { c ->
                            Column(
                                Modifier
                                    .width(72.dp)
                                    .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 12.dp, borderWidth = 2.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onActorClick(c.id, c.name) }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    Modifier.size(54.dp).clip(CircleShape).background(TvCinema.SurfaceRaised),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val photoUrl = remember(c.id) { TmdbRepository.actorPhotoUrl(c.profile_file) }
                                    if (photoUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = photoUrl,
                                            contentDescription = c.name,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Text("🎭", fontSize = 18.sp)
                                    }
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    c.name,
                                    color = TvCinema.Text,
                                    fontSize = 10.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .focusRequester(searchBtnFocus)
                            .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 14.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.03f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSearch(movie.title); onDismiss() }
                            .padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🔍 Найти раздачи", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 14.dp, borderWidth = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x20FFFFFF))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Закрыть", color = TvCinema.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TmdbPill(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x1EFFFFFF))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = TvCinema.Text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatMoney(v: Long): String = when {
    v >= 1_000_000_000 -> "%.1f млрд".format(v / 1_000_000_000.0)
    v >= 1_000_000 -> "%.0f млн".format(v / 1_000_000.0)
    else -> "$v"
}
