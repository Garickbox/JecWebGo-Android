package com.garickbox.jecwebgo.ui.handoff

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.garickbox.jecwebgo.data.store.SettingsStore
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.TvTarget
import com.garickbox.jecwebgo.ui.common.TvTargetKind
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.launch

@Composable
fun TvCastDialog(
    magnet: String,
    title: String,
    poster: String = "",
    description: String = "",
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = remember { SettingsStore.load(ctx) }
    var tvIp by remember { mutableStateOf(saved.tv_ip) }
    var scanning by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var targets by remember { mutableStateOf<List<TvTarget>>(emptyList()) }
    var statusText by remember { mutableStateOf<String?>("Поиск ТВ и DLNA-устройств в Wi-Fi...") }

    suspend fun runScan() {
        scanning = true
        statusText = "Поиск JecWeb TV, DLNA и Kodi в сети..."
        val found = TvCastHelper.discoverTargets()
        targets = found
        scanning = false
        statusText = if (found.isNotEmpty()) {
            "Нажмите на устройство — воспроизведение начнётся сразу"
        } else {
            "ТВ не найдены автоматически. Укажите IP с JecWeb TV / DLNA / Kodi или используйте системный Cast."
        }
    }

    LaunchedEffect(Unit) {
        runScan()
    }

    Dialog(onDismissRequest = { if (!sending) onDismiss() }) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("📺 Смотреть сразу на ТВ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    title,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (targets.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Доступные ТВ (нажмите для мгновенного запуска):", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    targets.take(6).forEach { target ->
                        val badge = when (target.kind) {
                            TvTargetKind.JECWEB -> "JecWeb TV · сразу в плеер"
                            TvTargetKind.DLNA -> "DLNA · сразу на экран ТВ"
                            TvTargetKind.KODI -> "Kodi · сразу в плеер"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF00A0D0).copy(alpha = 0.16f))
                                .tvFocusable(cornerRadius = 10.dp, scaleOnFocus = 1.02f)
                                .clickable(enabled = !sending) {
                                    sending = true
                                    tvIp = target.ip
                                    statusText = "Запускаем поток на ${target.name}..."
                                    scope.launch {
                                        val res = TvCastHelper.castToTarget(
                                            ctx, target, magnet, title, poster, description
                                        )
                                        sending = false
                                        res.onSuccess { msg ->
                                            ctx.toast(msg)
                                            onDismiss()
                                        }.onFailure { err ->
                                            statusText = err.message ?: "Ошибка запуска на ТВ"
                                        }
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("▶ ${target.name}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("${target.ip} · $badge", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = tvIp,
                    onValueChange = { tvIp = it.trim() },
                    label = { Text("IP телевизора вручную") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            if (scanning || sending) return@OutlinedButton
                            scope.launch { runScan() }
                        },
                        enabled = !scanning && !sending,
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.02f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(if (scanning) "⏳ Поиск..." else "🔄 Найти ТВ", fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            if (sending || scanning) return@Button
                            sending = true
                            statusText = "Подключение и запуск на $tvIp..."
                            scope.launch {
                                val res = TvCastHelper.castByIp(
                                    ctx, tvIp, magnet, title, poster, description
                                )
                                sending = false
                                res.onSuccess { msg ->
                                    ctx.toast(msg)
                                    onDismiss()
                                }.onFailure { err ->
                                    statusText = err.message ?: "Ошибка запуска на ТВ"
                                }
                            }
                        },
                        enabled = !sending,
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.02f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("▶ На ТВ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (sending) return@Button
                        sending = true
                        statusText = "Подготовка HTTP-потока с телефона..."
                        scope.launch {
                            val res = TvCastHelper.openExternalCast(ctx, magnet, title)
                            sending = false
                            res.onSuccess {
                                onDismiss()
                            }.onFailure { err ->
                                statusText = err.message ?: "Не удалось открыть внешний Cast"
                            }
                        }
                    },
                    enabled = !sending,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.02f)
                ) {
                    Text("📡 Системный Cast / Web Video Caster / VLC", fontSize = 11.sp)
                }

                if (sending || scanning) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(statusText ?: "Работа...", fontSize = 11.sp)
                    }
                } else if (!statusText.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(statusText ?: "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !sending,
                    modifier = Modifier
                        .fillMaxWidth()
                        .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.01f)
                ) {
                    Text("Закрыть")
                }
            }
        }
    }
}
