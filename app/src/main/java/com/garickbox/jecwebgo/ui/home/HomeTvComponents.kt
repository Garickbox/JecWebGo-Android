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

@Composable
internal fun TvCinemaHeroBanner(
    g: GroupedTorrent,
    savedLog: PlayLogEntry?,
    isBookmarked: Boolean,
    isLowRam: Boolean,
    totalCatalogCount: Int,
    primaryFocusRequester: FocusRequester,
    downFocusRequester: FocusRequester?,
    onPlayNow: () -> Unit,
    onOpenDetails: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenCatalogGrid: () -> Unit
) {
    val ctx = LocalContext.current
    val bestItem = remember(g) { g.items.maxByOrNull { it.seeds } ?: g.items.firstOrNull() }
    val bestQuality = remember(bestItem) { bestItem?.let { extractQuality(it.title) }.orEmpty() }
    val typeLabel = remember(g.mediaType) { mediaTypeLabel(g.mediaType) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(330.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth()
                .align(Alignment.CenterEnd)
        ) {
            val artUrl = remember(g.poster, g.backdrop) {
                backdropUrl(g.backdrop).ifBlank { posterUrl(g.poster) }
            }
            if (isLowRam) {
                if (artUrl.isNotBlank()) {
                    val req = remember(artUrl) {
                        coil.request.ImageRequest.Builder(ctx)
                            .data(artUrl)
                            .size(360, 540)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = g.cleanTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            } else {
                Crossfade(
                    targetState = artUrl,
                    animationSpec = tween(220),
                    label = "heroArt"
                ) { url ->
                    if (url.isNotBlank()) {
                        val req = remember(url) {
                            coil.request.ImageRequest.Builder(ctx)
                                .data(url)
                                .size(480, 720)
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
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.radialGradient(
                                        listOf(TvCinema.AccentSoft, TvCinema.Bg)
                                    )
                                )
                        )
                    }
                }
            }
            Box(Modifier.fillMaxSize().background(HeroHorizontalMelt))
            Box(Modifier.fillMaxSize().background(HeroVerticalMelt))
            if (g.bestQuality.isNotBlank() || g.hasHdr) {
                Row(
                    Modifier.align(Alignment.BottomStart).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (g.bestQuality.isNotBlank()) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(TvCinema.Gold)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(g.bestQuality, color = Color(0xFF1A1400), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (g.hasHdr) {
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF7C5CFF))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text("HDR", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Poster-wall: информация — парящая стеклянная карточка снизу-слева поверх арта на всю ширину
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.58f)
                .padding(start = 24.dp, end = 12.dp, bottom = 18.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(TvCinema.PanelGlass)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                val kicker = buildString {
                    when {
                        savedLog != null && savedLog.position > 20_000L -> append("▶ ПРОДОЛЖИТЬ · ${formatResumeMmSs(savedLog.position)}")
                        isBookmarked -> append("🔖 В ИЗБРАННОМ")
                        else -> append("В ФОКУСЕ")
                    }
                    if (typeLabel.isNotBlank()) append(" · $typeLabel")
                }
                Text(
                    text = kicker,
                    color = TvCinema.Gold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.4.sp,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = g.cleanTitle,
                    color = Color.White,
                    fontSize = 30.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (g.rating > 0.0) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvCinema.Gold)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "★ %.1f".format(g.rating),
                                color = TvCinema.GoldInk,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    if (g.year.isNotBlank()) {
                        HeroMetaChip(g.year)
                    }
                    if (bestQuality.isNotBlank()) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(TvCinema.AccentSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                bestQuality,
                                color = Color(0xFFD8CCFF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (g.genre.isNotBlank()) {
                        Text(
                            text = g.genre,
                            color = Color(0xFFD2D7E5),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    Text(
                        text = "▲ ${g.maxSeeds}",
                        color = TvCinema.Mint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (g.description.isNotBlank()) {
                    Spacer(Modifier.height(7.dp))
                    Text(
                        text = g.description,
                        color = Color(0xFFC3C7D6),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                KpMetaChips(g)
            }

            val downPropMod = if (downFocusRequester != null) {
                Modifier.focusProperties { down = downFocusRequester }
            } else Modifier

            Row(
                modifier = Modifier.focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val watchLabel = if (savedLog != null && savedLog.position > 20_000L) {
                    "▶ Продолжить ${formatResumeMmSs(savedLog.position)}"
                } else {
                    "▶ Смотреть"
                }
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .focusRequester(primaryFocusRequester)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, borderWidth = 3.dp, liteMode = isLowRam, scaleOnFocus = 1.04f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onPlayNow
                        )
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(watchLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.03f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvCinema.SurfaceRaised)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenDetails
                        )
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Подробнее · ${g.count}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 20.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.05f)
                        .clip(CircleShape)
                        .background(if (isBookmarked) TvCinema.Accent else TvCinema.SurfaceRaised)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleBookmark
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (isBookmarked) "✓" else "🔖", color = Color.White, fontSize = 14.sp)
                }

                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .then(downPropMod)
                        .tvFocusable(focusedBorderColor = Color.White, cornerRadius = 12.dp, borderWidth = 2.5.dp, liteMode = isLowRam, scaleOnFocus = 1.03f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(TvCinema.SurfaceRaised)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenCatalogGrid
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "⊞ Каталог ($totalCatalogCount)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetaChip(text: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x22FFFFFF))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, color = Color(0xFFE6E9F2), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun TvCinemaPosterCard(
    g: GroupedTorrent,
    isLowRam: Boolean = false,
    progressFraction: Float = 0f,
    isBookmarked: Boolean = false,
    resumeBadge: String? = null,
    fillWidth: Boolean = false,
    modifier: Modifier = Modifier,
    onFocusChangedState: (Boolean) -> Unit = {},
    onClick: () -> Unit
) {
    val ctx2 = LocalContext.current
    val url = remember(g.poster) { posterUrl(g.poster) }
    val req = remember(url, isLowRam) {
        if (url.isBlank()) null
        else coil.request.ImageRequest.Builder(ctx2)
            .data(url)
            .size(if (isLowRam) 180 else 280, if (isLowRam) 270 else 420)
            .crossfade(false)
            .build()
    }
    val typeTag = remember(g.mediaType) { mediaTypeLabel(g.mediaType) }
    var cardFocused by remember { mutableStateOf(false) }

    val scaleMod = if (!isLowRam) {
        val sc by animateFloatAsState(
            targetValue = if (cardFocused) 1.055f else 1f,
            animationSpec = tween(durationMillis = 130),
            label = "posterScale"
        )
        Modifier.graphicsLayer { scaleX = sc; scaleY = sc }
    } else Modifier

    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(148.dp))
            .then(scaleMod)
            .onFocusChanged { st ->
                val f = st.hasFocus
                if (cardFocused != f) {
                    cardFocused = f
                    onFocusChangedState(f)
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(PosterCardShape)
                .background(PosterCardBg)
                .drawWithContent {
                    drawContent()
                    if (cardFocused) {
                        val accentPx = 4.2.dp.toPx()
                        val half = accentPx / 2f
                        val r = (14.dp.toPx() - half).coerceAtLeast(0f)
                        drawRoundRect(
                            color = TvCinema.Accent,
                            topLeft = Offset(half, half),
                            size = Size(
                                (size.width - accentPx).coerceAtLeast(0f),
                                (size.height - accentPx).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = accentPx)
                        )
                        val rimPx = 1.7.dp.toPx()
                        val rHalf = rimPx / 2f
                        val rCorner = (14.dp.toPx() - rHalf).coerceAtLeast(0f)
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(rHalf, rHalf),
                            size = Size(
                                (size.width - rimPx).coerceAtLeast(0f),
                                (size.height - rimPx).coerceAtLeast(0f)
                            ),
                            cornerRadius = CornerRadius(rCorner, rCorner),
                            style = Stroke(width = rimPx)
                        )
                    }
                }
        ) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text("🎬", fontSize = 26.sp)
            }
            if (req != null) {
                AsyncImage(
                    model = req,
                    contentDescription = g.cleanTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            Box(Modifier.fillMaxSize().background(PosterScrimBrush))

            // Просмотрено до конца (progress ≥ 92%): серая плашка + «✓»
            if (progressFraction >= 0.92f) {
                Box(Modifier.fillMaxSize().background(Color(0x5940465C)))
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(PosterBadgeShape)
                        .background(Color(0xFF3A4152))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text("✓", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (g.rating > 0.0) {
                val ratingStr = remember(g.rating) { "★ %.1f".format(g.rating) }
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(PosterBadgeShape)
                        .background(TvCinema.Gold)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(ratingStr, fontSize = 10.sp, color = TvCinema.GoldInk, fontWeight = FontWeight.ExtraBold)
                }
            }

            if (isBookmarked || g.count > 1) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(PosterBadgeShape)
                        .background(if (isBookmarked) TvCinema.Accent else Color(0xCC121520))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    val txt = when {
                        isBookmarked && g.count > 1 -> "🔖${g.count}"
                        isBookmarked -> "🔖"
                        else -> "${g.count}"
                    }
                    Text(txt, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (resumeBadge != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = 10.dp)
                        .clip(PosterBadgeShape)
                        .background(Color(0xDC0B0D14))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("▶ $resumeBadge", fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (typeTag.isNotBlank() && g.mediaType != "movie") {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 10.dp)
                        .clip(PosterBadgeShape)
                        .background(Color(0xBA121520))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(typeTag, fontSize = 9.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            if (progressFraction > 0f) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.5.dp)
                        .background(Color(0x55FFFFFF))
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(Brush.horizontalGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)))
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = g.cleanTitle,
            color = if (cardFocused) Color.White else TvCinema.Text,
            fontSize = 13.sp,
                    fontWeight = if (cardFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val subLine = remember(g.year, g.maxSeeds) {
            listOfNotNull(
                g.year.takeIf { it.isNotBlank() },
                if (g.maxSeeds > 0) "▲ ${g.maxSeeds}" else null
            ).joinToString(" · ")
        }
        if (subLine.isNotBlank()) {
            Text(
                text = subLine,
                color = if (cardFocused) TvCinema.Text else TvCinema.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

