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
import com.garickbox.jecwebgo.ui.common.DiscoveredTvHost
import com.garickbox.jecwebgo.ui.common.TvCastHelper
import com.garickbox.jecwebgo.ui.common.TvSupport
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
    var scanning by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var discovered by remember { mutableStateOf<List<DiscoveredTvHost>>(emptyList()) }
    var statusText by remember { mutableStateOf<String?>(null) }
    val localIp = remember { TvSupport.localLanIp() }

    Dialog(onDismissRequest = { if (!sending) onDismiss() }) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("📺 Отправить на Android TV", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    title,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!localIp.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "IP этого устройства: $localIp",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = tvIp,
                    onValueChange = { tvIp = it.trim() },
                    label = { Text("IP адрес ТВ (JecWeb TV / TorrServer)") },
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
                            scanning = true
                            statusText = "Поиск ТВ в локальной сети..."
                            scope.launch {
                                val found = TvCastHelper.discoverTvHosts()
                                discovered = found
                                scanning = false
                                if (found.isNotEmpty()) {
                                    tvIp = found.first().ip
                                    statusText = "Найдено устройств: ${found.size}"
                                } else {
                                    statusText = "Устройства с :8099/:8090 не найдены. Убедитесь, что ТВ в той же Wi-Fi сети."
                                }
                            }
                        },
                        enabled = !scanning && !sending,
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.02f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(if (scanning) "⏳ Поиск..." else "🔍 Найти ТВ", fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            if (sending || scanning) return@Button
                            sending = true
                            statusText = "Отправка на $tvIp..."
                            scope.launch {
                                val cur = SettingsStore.load(ctx)
                                if (tvIp.isNotBlank() && cur.tv_ip != tvIp) {
                                    SettingsStore.save(ctx, cur.copy(tv_ip = tvIp))
                                }
                                val res = TvCastHelper.sendToTv(tvIp, magnet, title, poster, description)
                                sending = false
                                res.onSuccess { msg ->
                                    ctx.toast(msg)
                                    onDismiss()
                                }.onFailure { err ->
                                    statusText = err.message ?: "Ошибка отправки на ТВ"
                                }
                            }
                        },
                        enabled = !sending,
                        modifier = Modifier
                            .weight(1f)
                            .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.02f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("📺 На ТВ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (discovered.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Найдено в сети:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    discovered.take(4).forEach { host ->
                        val badge = when {
                            host.isJecWebTv -> "JecWeb TV (:8099)"
                            host.hasTorrServer -> "TorrServer (:8090)"
                            else -> "LAN"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (host.ip == tvIp) Color(0xFF00A0D0).copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .tvFocusable(cornerRadius = 8.dp, scaleOnFocus = 1.01f)
                                .clickable { tvIp = host.ip }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(host.ip, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(badge, fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (sending) return@Button
                        sending = true
                        statusText = "Подготовка LAN-потока..."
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
                    Text("📡 Передать через DLNA / Web Video Caster / VLC", fontSize = 11.sp)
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
