package com.garickbox.jecwebgo.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.data.network.HttpClient
import com.garickbox.jecwebgo.domain.TorrentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Request

@Composable
fun StatusBar() {
    val ctx = LocalContext.current
    var tsAlive by remember { mutableStateOf<Boolean?>(null) }
    var jacAlive by remember { mutableStateOf<Boolean?>(null) }
    var posterAlive by remember { mutableStateOf<Boolean?>(null) }

    var baseAgeHours by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.coroutineScope {
                val tsDef = kotlinx.coroutines.async(Dispatchers.IO) { TorrentRepository.isAlive() }
                val jacDef = kotlinx.coroutines.async(Dispatchers.IO) {
                    runCatching {
                        val req = Request.Builder()
                            .url("https://jac.red/api/v1.0/torrents?search=jecwebprobe99")
                            .build()
                        HttpClient.probeClient.newCall(req).execute().use { it.code in 200..299 }
                    }.getOrDefault(false)
                }
                val posterDef = kotlinx.coroutines.async(Dispatchers.IO) {
                    runCatching {
                        val req = Request.Builder()
                            .url("https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/torrents.json")
                            .head()
                            .build()
                        HttpClient.probeClient.newCall(req).execute().use { it.code in 200..299 }
                    }.getOrDefault(false)
                }
                val ageDef = kotlinx.coroutines.async(Dispatchers.IO) {
                    try {
                        val ms = com.garickbox.jecwebgo.data.network.DataRepository.cacheAge(ctx)
                        if (ms == Long.MAX_VALUE) null else ms / (1000L * 60 * 60)
                    } catch (_: Exception) { null }
                }
                tsAlive = tsDef.await()
                jacAlive = jacDef.await()
                posterAlive = posterDef.await()
                baseAgeHours = ageDef.await()
            }
            delay(30_000)
        }
    }

    Row(
        Modifier.fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 2 слева: TorrServer + JacRed
        Dot("TorrServer", tsAlive)
        Spacer(Modifier.width(10.dp))
        Dot("JacRed", jacAlive)
        // Разрыв
        Spacer(Modifier.weight(1f))
        // 2 справа: Постеры + База
        Dot("Постеры", posterAlive)
        Spacer(Modifier.width(10.dp))
        BaseDot(baseAgeHours)
    }
}

@Composable
private fun BaseDot(ageHours: Long?) {
    val color = when {
        ageHours == null -> Color(0xFF9E9E9E)
        ageHours < 24 -> Color(0xFF4CAF50)
        ageHours < 24 * 7 -> Color(0xFFFFC107)
        else -> Color(0xFFE53935)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text("База", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Dot(label: String, state: Boolean?) {
    val color = when (state) {
        true -> Color(0xFF4CAF50)
        false -> Color(0xFFE53935)
        null -> Color(0xFF9E9E9E)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
