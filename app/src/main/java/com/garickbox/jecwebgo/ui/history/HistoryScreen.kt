package com.garickbox.jecwebgo.ui.history

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.garickbox.jecwebgo.ui.common.SubScreenTopBar
import com.garickbox.jecwebgo.data.store.BookmarkStore
import com.garickbox.jecwebgo.data.store.HistoryEntry
import com.garickbox.jecwebgo.data.store.HistoryStore
import com.garickbox.jecwebgo.data.store.PlayLogEntry
import com.garickbox.jecwebgo.data.store.PlayLogStore
import com.garickbox.jecwebgo.ui.common.DownloadFromMagnetFlow
import com.garickbox.jecwebgo.ui.common.PlayActions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.garickbox.jecwebgo.util.toast

@Composable
fun HistoryScreen(onBack: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        SubScreenTopBar("История", onBack)
        HistoryScreenBody()
    }
}

@Composable
private fun HistoryScreenBody() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cfg = LocalConfiguration.current
    val isLandscape = cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var searches by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var playlog by remember { mutableStateOf<List<PlayLogEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var downloadMagnet by remember { mutableStateOf<String?>(null) }
    var downloadTitle by remember { mutableStateOf("") }

    suspend fun reload() {
        loading = true
        searches = HistoryStore.list(ctx)
        playlog = PlayLogStore.list(ctx).reversed()
        loading = false
    }
    LaunchedEffect(Unit) { reload() }

    downloadMagnet?.let { m ->
        DownloadFromMagnetFlow(m, downloadTitle, onDismiss = { downloadMagnet = null })
    }

    if (loading) { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }; return }

    val fmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(Modifier.fillMaxWidth().widthIn(max = if (isLandscape) 480.dp else 700.dp).padding(12.dp), contentPadding = PaddingValues(bottom = 72.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (searches.isNotEmpty()) {
            item { Text("Запросы", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            itemsIndexed(searches) { idx, h ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.query, fontWeight = FontWeight.SemiBold)
                            Text(fmt.format(Date(h.time * 1000)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = {
                            scope.launch { HistoryStore.removeAt(ctx, idx); reload() }
                        }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("✕") }
                    }
                }
            }
        }
        if (playlog.isNotEmpty()) {
            item { Spacer(Modifier.height(8.dp)); Text("Просмотры", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
            itemsIndexed(playlog) { idx, p ->
                val effectiveMagnet = p.magnet.ifBlank {
                    if (p.hash.isNotBlank()) "magnet:?xt=urn:btih:${p.hash}" else ""
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("▶ " + p.title, fontWeight = FontWeight.SemiBold, maxLines = 2)
                        Text(fmt.format(Date(p.time * 1000)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = {
                                if (effectiveMagnet.isBlank()) ctx.toast("Нет magnet-ссылки")
                                else PlayActions.playPhone(ctx, scope, effectiveMagnet, p.title)
                            },
                                modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(0.dp)) { Text("▶", fontSize = 15.sp) }
                            Button(onClick = {
                                if (effectiveMagnet.isBlank()) ctx.toast("Нет magnet-ссылки")
                                else {
                                    downloadMagnet = effectiveMagnet
                                    downloadTitle = p.title
                                }
                            }, modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(0.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)) { Text("⬇", fontSize = 15.sp) }
                            OutlinedButton(onClick = {
                                if (effectiveMagnet.isBlank()) {
                                    ctx.toast("Нет magnet-ссылки")
                                } else {
                                    scope.launch {
                                        BookmarkStore.addRaw(ctx, p.title, effectiveMagnet)
                                        ctx.toast("В закладки: ${p.title}")
                                    }
                                }
                            }, modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(0.dp)) { Text("🔖", fontSize = 15.sp) }
                            OutlinedButton(onClick = { scope.launch { PlayLogStore.removeAt(ctx, playlog.size - 1 - idx); reload() } },
                                modifier = Modifier.weight(1f).height(38.dp), contentPadding = PaddingValues(0.dp)) { Text("✕", fontSize = 15.sp) }
                        }
                    }
                }
            }
        }
        if (searches.isEmpty() && playlog.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Text("История пуста", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        }
    }
    }  // Box
}
