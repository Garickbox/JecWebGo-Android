package com.garickbox.jecwebgo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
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

private val TvTopBg = Color(0xFF0E1118)
private val TvAccent = Color(0xFF00D4FF)
private val TvTabShape = RoundedCornerShape(8.dp)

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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(TvTopBg)
            .focusGroup()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                    onMoveDown()
                    true
                } else false
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "JecWeb TV",
            color = TvAccent,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(end = 6.dp)
        )

        items.forEach { item ->
            val selected = item.id == selectedId
            val bg = if (selected) Color(0xFF1E3A4C) else Color(0xFF171B26)
            val tint = if (selected) Color.White else Color(0xFFB4BCD0)
            Row(
                modifier = Modifier
                    .height(32.dp)
                    .tvFocusable(
                        focusedBorderColor = TvAccent,
                        cornerRadius = 8.dp,
                        borderWidth = 2.5.dp
                    )
                    .clip(TvTabShape)
                    .background(bg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(item) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = if (selected) TvAccent else tint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = item.label,
                    color = tint,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // Единый умный индикатор состояния (подробные пробы — в Настройках)
        val (dotColor, statusText, clickableRestart) = when {
            tsAlive == false -> Triple(Color(0xFFE53935), "TS ✕", true)
            netAlive == false -> Triple(Color(0xFFFFB300), "Офлайн", false)
            tsAlive == true -> Triple(Color(0xFF4CAF50), "Готово", false)
            else -> Triple(Color(0xFF788090), "Запуск...", false)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(TvTabShape)
                .then(
                    if (clickableRestart) {
                        Modifier
                            .background(Color(0xFF2B171A))
                            .tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 8.dp, borderWidth = 2.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                ctx.toast("Перезапуск TorrServer...")
                                scope.launch {
                                    val ok = kotlinx.coroutines.withContext(Dispatchers.IO) {
                                        TorrServerLauncher.start(ctx.applicationContext)
                                        delay(2000)
                                        TorrentRepository.isAlive()
                                    }
                                    tsAlive = ok
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    } else {
                        Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    }
                )
        ) {
            Box(Modifier.size(7.dp).background(dotColor, CircleShape))
            Text(statusText, fontSize = 11.sp, color = Color(0xFFB4BCD0), fontWeight = FontWeight.Medium)
        }

        Spacer(Modifier.width(2.dp))

        Box(
            modifier = Modifier
                .height(32.dp)
                .tvFocusable(
                    focusedBorderColor = TvAccent,
                    cornerRadius = 8.dp,
                    borderWidth = 2.5.dp
                )
                .clip(TvTabShape)
                .background(Color(0xFF171B26))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onRefresh
                )
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("🔄 Обновить", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }

        if (onOpenSettings != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .tvFocusable(
                        focusedBorderColor = TvAccent,
                        cornerRadius = 8.dp,
                        borderWidth = 2.5.dp
                    )
                    .clip(TvTabShape)
                    .background(if (settingsSelected) Color(0xFF1E3A4C) else Color(0xFF171B26))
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
                    tint = if (settingsSelected) TvAccent else Color(0xFFB4BCD0),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
