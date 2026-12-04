package com.garickbox.jecwebgo.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.domain.TorrentRepository
import com.garickbox.jecwebgo.torrent.TorrServerLauncher
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Request

data class TvNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val TopBarScrim = Brush.verticalGradient(
    0.0f to Color(0xEB07080D),
    0.65f to Color(0x9A07080D),
    1.0f to Color.Transparent
)

@Composable
fun TvTopBar(
    items: List<TvNavItem>,
    selectedId: String,
    onSelect: (TvNavItem) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    settingsSelected: Boolean = false,
    onMoveDown: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tsAlive by remember { mutableStateOf<Boolean?>(null) }
    var netAlive by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            coroutineScope {
                val tsDef = async(Dispatchers.IO) { TorrentRepository.isAlive() }
                val netDef = async(Dispatchers.IO) {
                    runCatching {
                        val req = Request.Builder()
                            .url("https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/torrents.json")
                            .head()
                            .build()
                        HttpClient.probeClient.newCall(req).execute().use { it.code in 200..299 }
                    }.getOrDefault(false)
                }
                tsAlive = tsDef.await()
                netAlive = netDef.await()
            }
            delay(30_000)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(TopBarScrim)
            .focusGroup()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                    onMoveDown()
                    true
                } else false
            }
            .padding(horizontal = 24.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(
                        Brush.linearGradient(listOf(TvCinema.Accent, TvCinema.AccentRose)),
                        CircleShape
                    )
            )
            Text(
                text = "JecWeb",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp
            )
        }

        Surface(
            modifier = Modifier.align(Alignment.Center),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xCC10121C),
            border = BorderStroke(1.dp, TvCinema.BorderSubtle)
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items.forEach { item ->
                    val selected = item.id == selectedId
                    var tabFocused by remember { mutableStateOf(false) }
                    val pillBg = when {
                        selected -> Color.White
                        tabFocused -> TvCinema.SurfaceRaised
                        else -> Color.Transparent
                    }
                    val pillText = when {
                        selected -> Color(0xFF0B0D14)
                        tabFocused -> Color.White
                        else -> Color(0xFFC2C7D6)
                    }
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .onFocusChanged { tabFocused = it.hasFocus }
                            .tvFocusable(
                                focusedBorderColor = if (selected) TvCinema.Accent else Color.White,
                                cornerRadius = 20.dp,
                                borderWidth = 3.dp,
                                scaleOnFocus = 1.04f
                            )
                            .clip(RoundedCornerShape(20.dp))
                            .background(pillBg)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(item) }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = pillText,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = item.label,
                            color = pillText,
                            fontSize = 13.sp,
                            fontWeight = if (selected || tabFocused) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val (dotColor, statusText, clickableRestart) = when {
                tsAlive == false -> Triple(Color(0xFFFF6B6B), "TS ✕", true)
                netAlive == false -> Triple(TvCinema.Gold, "Офлайн", false)
                tsAlive == true -> Triple(TvCinema.Mint, "Готово", false)
                else -> Triple(TvCinema.Muted, "Запуск…", false)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .then(
                        if (clickableRestart) {
                            Modifier
                                .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 16.dp, borderWidth = 2.5.dp)
                                .background(Color(0xCC2C1519))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    ctx.toast("Перезапуск TorrServer…")
                                    scope.launch {
                                        val ok = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                            TorrServerLauncher.start(ctx.applicationContext)
                                            delay(2000)
                                            TorrentRepository.isAlive()
                                        }
                                        tsAlive = ok
                                    }
                                }
                                .padding(horizontal = 10.dp)
                        } else {
                            Modifier
                                .background(Color(0x8810131C))
                                .padding(horizontal = 10.dp)
                        }
                    )
            ) {
                Box(Modifier.size(7.dp).background(dotColor, CircleShape))
                Text(
                    statusText,
                    fontSize = 11.sp,
                    color = Color(0xFFD2D7E5),
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 17.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.06f)
                    .clip(CircleShape)
                    .background(Color(0xCC141824))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onRefresh
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Обновить",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }

            if (onOpenSettings != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .tvFocusable(focusedBorderColor = TvCinema.Accent, cornerRadius = 17.dp, borderWidth = 2.5.dp, scaleOnFocus = 1.06f)
                        .clip(CircleShape)
                        .background(if (settingsSelected) Color.White else Color(0xCC141824))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenSettings
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Настройки",
                        tint = if (settingsSelected) Color(0xFF0B0D14) else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
