package com.garickbox.jecwebgo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.garickbox.jecwebgo.data.network.DataRepository
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.domain.TorrentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import okhttp3.Request
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings

data class TvNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector
)

private val TvTopBg = Color(0xFF0E1118)
private val TvAccent = Color(0xFF00D4FF)
private val TvTabShape = RoundedCornerShape(8.dp)

/**
 * Компактная верхняя TV-панель: не крадёт ширину экрана,
 * объединяет навигацию, мини-индикаторы состояния и кнопку обновления.
 */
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
    var tsAlive by remember { mutableStateOf<Boolean?>(null) }
    var jacAlive by remember { mutableStateOf<Boolean?>(null) }
    var posterAlive by remember { mutableStateOf<Boolean?>(null) }
    var baseFresh by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            coroutineScope {
                val tsDef = async(Dispatchers.IO) { TorrentRepository.isAlive() }
                val jacDef = async(Dispatchers.IO) {
                    runCatching {
                        val req = Request.Builder()
                            .url("https://jac.red/api/v1.0/torrents?search=jecwebprobe99")
                            .build()
                        HttpClient.probeClient.newCall(req).execute().use { it.code in 200..299 }
                    }.getOrDefault(false)
                }
                val posterDef = async(Dispatchers.IO) {
                    runCatching {
                        val req = Request.Builder()
                            .url("https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/torrents.json")
                            .head()
                            .build()
                        HttpClient.probeClient.newCall(req).execute().use { it.code in 200..299 }
                    }.getOrDefault(false)
                }
                val ageDef = async(Dispatchers.IO) {
                    runCatching {
                        val ms = DataRepository.cacheAge(ctx)
                        if (ms == Long.MAX_VALUE) null else ms < 24L * 60L * 60L * 1000L
                    }.getOrNull()
                }
                tsAlive = tsDef.await()
                jacAlive = jacDef.await()
                posterAlive = posterDef.await()
                baseFresh = ageDef.await()
            }
            delay(30_000)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .background(TvTopBg)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                    onMoveDown()
                    true
                } else false
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "JecWeb",
            color = TvAccent,
            fontSize = 14.sp,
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
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = if (selected) TvAccent else tint,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = item.label,
                    color = tint,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.weight(1f))

        MiniDot("TS", tsAlive)
        MiniDot("JR", jacAlive)
        MiniDot("Img", posterAlive)
        MiniDot("DB", baseFresh)

        Spacer(Modifier.width(4.dp))

        Box(
            modifier = Modifier
                .height(30.dp)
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
            Text("🔄 Обновить", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }

        if (onOpenSettings != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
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
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniDot(label: String, state: Boolean?) {
    val color = when (state) {
        true -> Color(0xFF4CAF50)
        false -> Color(0xFFE53935)
        null -> Color(0xFF788090)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier.padding(horizontal = 2.dp)
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(label, fontSize = 10.sp, color = Color(0xFF9EA6B8))
    }
}
