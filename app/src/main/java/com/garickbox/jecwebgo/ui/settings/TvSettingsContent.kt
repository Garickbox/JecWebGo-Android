package com.garickbox.jecwebgo.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.data.store.SettingsStore
import com.garickbox.jecwebgo.domain.model.Settings
import com.garickbox.jecwebgo.ui.common.TvSupport
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.common.win95.Win95Button
import com.garickbox.jecwebgo.ui.common.win95.Win95Checkbox
import com.garickbox.jecwebgo.ui.common.win95.Win95Radio
import com.garickbox.jecwebgo.ui.common.win95.Win95TextField
import com.garickbox.jecwebgo.ui.common.win95.Win95TitleBar
import com.garickbox.jecwebgo.ui.common.win95.win95Bevel
import com.garickbox.jecwebgo.ui.theme.Win95Colors
import com.garickbox.jecwebgo.util.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay

private val TvBg = Color(0xFF07080D)
private val TvCardBg = Color(0xFF121520)
private val TvAccent = Color(0xFF7C5CFF)
private val TvRowShape = RoundedCornerShape(14.dp)

private enum class TvEditField { HISTORY_LIMIT, PLAY_LOG_LIMIT, TV_IP }

@Composable
internal fun TvSettingsContent(
    s: Settings,
    onUpdate: (Settings) -> Unit,
    historyLimitText: String,
    onHistoryLimitChange: (String) -> Unit,
    playLogLimitText: String,
    onPlayLogLimitChange: (String) -> Unit,
    tvIpText: String,
    onTvIpChange: (String) -> Unit,
    localIp: String?,
    dbCount: Int,
    dbLastUpdate: String,
    dbRefreshing: Boolean,
    onRefreshDb: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    val ctx = LocalContext.current
    val listState = rememberLazyListState()
    var editDialog by remember { mutableStateOf<TvEditField?>(null) }
    val saveFocus = remember { FocusRequester() }
    var diagTs by remember { mutableStateOf<Boolean?>(null) }
    var diagJr by remember { mutableStateOf<Boolean?>(null) }
    var diagImg by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { saveFocus.requestFocus() }
        withContext(Dispatchers.IO) {
            diagTs = runCatching { com.garickbox.jecwebgo.domain.TorrentRepository.isAlive() }.getOrDefault(false)
            diagJr = run {
                val st = runCatching { com.garickbox.jecwebgo.data.store.SettingsStore.load(ctx) }.getOrNull()
                com.garickbox.jecwebgo.domain.SearchRepository.probeJacred(
                    baseUrl = st?.jacred_base_url ?: "https://jac.red",
                    apiKey = st?.jacred_api_key.orEmpty()
                )
            }
            diagImg = runCatching {
                val req = okhttp3.Request.Builder()
                    .url("https://raw.githubusercontent.com/Garickbox/JecWebGo-Android/data/torrents.json")
                    .head()
                    .build()
                com.garickbox.jecwebgo.data.network.HttpClient.probeClient.newCall(req).execute().use { it.code in 200..299 }
            }.getOrDefault(false)
        }
    }

    BackHandler(onBack = onCancel)

    Column(
        Modifier
            .fillMaxSize()
            .background(TvBg)
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "⚙ Настройки ТВ",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onSave,
                modifier = Modifier.height(40.dp).focusRequester(saveFocus).tvFocusable(cornerRadius = 8.dp)
            ) {
                Text("💾 Сохранить", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.height(40.dp).tvFocusable(cornerRadius = 8.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Text("Назад", fontSize = 13.sp)
            }
        }

        // Компактная строка диагностики служб (перенесена с главного экрана)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .clip(TvRowShape)
                .background(TvCardBg)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TvDiagChip("TorrServer", diagTs)
            TvDiagChip("JacRed", diagJr)
            TvDiagChip("Постеры", diagImg)
            TvDiagChip("База", dbCount > 0)
            Spacer(Modifier.weight(1f))
            if (!localIp.isNullOrBlank()) {
                Text("LAN: $localIp:8099", fontSize = 11.sp, color = Color(0xFF9EA6B8))
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "hdr_db") { TvSectionHeader("📀 База данных") }
            item(key = "db_refresh") {
                TvActionRow(
                    title = if (dbRefreshing) "⏳ Обновление базы..." else "🔄 Обновить базу торрентов",
                    subtitle = if (dbCount > 0) "В базе: $dbCount · $dbLastUpdate" else "База ещё не загружена",
                    trailing = if (dbRefreshing) "Ждите" else "Обновить",
                    enabled = !dbRefreshing,
                    onClick = onRefreshDb
                )
            }

            item(key = "hdr_playback") { TvSectionHeader("🎬 Воспроизведение и дорожки") }
            item(key = "hw_mode") {
                val nextMode = when (s.hw_mode) {
                    "auto" -> "full"
                    "full" -> "sw"
                    else -> "auto"
                }
                val label = when (s.hw_mode) {
                    "full" -> "Full (HW+DR)"
                    "sw" -> "SW (программный)"
                    else -> "Auto (HW→SW)"
                }
                TvActionRow(
                    title = "Аппаратное декодирование",
                    subtitle = "Нажмите OK для переключения режима",
                    trailing = label,
                    onClick = { onUpdate(s.copy(hw_mode = nextMode)) }
                )
            }
            item(key = "ru_audio") {
                TvToggleRow(
                    title = "Авто-русская аудиодорожка",
                    checked = s.auto_russian_audio,
                    onToggle = { onUpdate(s.copy(auto_russian_audio = !s.auto_russian_audio)) }
                )
            }
            item(key = "ru_subs") {
                TvToggleRow(
                    title = "Авто-русские субтитры",
                    checked = s.auto_russian_subs,
                    onToggle = { onUpdate(s.copy(auto_russian_subs = !s.auto_russian_subs)) }
                )
            }

            item(key = "hdr_tv") { TvSectionHeader("📺 Экран и приёмник ТВ") }
            item(key = "ui_mode") {
                val nextUi = when (s.tv_ui_mode) {
                    "auto" -> "tv"
                    "tv" -> "phone"
                    else -> "auto"
                }
                val label = when (s.tv_ui_mode) {
                    "tv" -> "ТВ (верхнее меню)"
                    "phone" -> "Телефон (нижнее меню)"
                    else -> "Auto (по устройству)"
                }
                TvActionRow(
                    title = "Режим интерфейса",
                    subtitle = "Нажмите OK для переключения",
                    trailing = label,
                    onClick = { onUpdate(s.copy(tv_ui_mode = nextUi)) }
                )
            }
            item(key = "overscan") {
                val nextOverscan = if (s.tv_overscan_pct >= 6) 0 else s.tv_overscan_pct + 1
                TvActionRow(
                    title = "Отступ краёв экрана (Overscan)",
                    subtitle = "Нажмите OK (0% → 6%)",
                    trailing = "${s.tv_overscan_pct}%",
                    onClick = { onUpdate(s.copy(tv_overscan_pct = nextOverscan)) }
                )
            }
            item(key = "lite_focus") {
                TvToggleRow(
                    title = "Lite-режим (экономия памяти на слабом ТВ)",
                    checked = s.tv_lite_mode,
                    onToggle = { onUpdate(s.copy(tv_lite_mode = !s.tv_lite_mode)) }
                )
            }

            item(key = "hdr_behavior") { TvSectionHeader("⚙ Память и история") }
            item(key = "bk_toggle") {
                TvToggleRow(
                    title = "Закладки включены",
                    checked = s.enable_bookmarks,
                    onToggle = { onUpdate(s.copy(enable_bookmarks = !s.enable_bookmarks)) }
                )
            }
            item(key = "pl_toggle") {
                TvToggleRow(
                    title = "История просмотров и продолжение",
                    checked = s.enable_play_log,
                    onToggle = { onUpdate(s.copy(enable_play_log = !s.enable_play_log)) }
                )
            }
            item(key = "hist_limit") {
                TvActionRow(
                    title = "Лимит истории поиска",
                    subtitle = "Нажмите OK, чтобы изменить",
                    trailing = "$historyLimitText  ✎",
                    onClick = { editDialog = TvEditField.HISTORY_LIMIT }
                )
            }
            item(key = "log_limit") {
                TvActionRow(
                    title = "Лимит истории просмотров",
                    subtitle = "Нажмите OK, чтобы изменить",
                    trailing = "$playLogLimitText  ✎",
                    onClick = { editDialog = TvEditField.PLAY_LOG_LIMIT }
                )
            }
            item(key = "tv_ip") {
                TvActionRow(
                    title = "IP приёмника ТВ",
                    subtitle = localIp?.let { "IP этого ТВ: $it:8099" } ?: "Нажмите OK, чтобы ввести IP",
                    trailing = "${tvIpText.ifBlank { "не задан" }}  ✎",
                    onClick = { editDialog = TvEditField.TV_IP }
                )
            }
        }
    }

    editDialog?.let { field ->
        val (title, initial, isNum) = when (field) {
            TvEditField.HISTORY_LIMIT -> Triple("Лимит истории поиска", historyLimitText, true)
            TvEditField.PLAY_LOG_LIMIT -> Triple("Лимит истории просмотров", playLogLimitText, true)
            TvEditField.TV_IP -> Triple("IP телевизора", tvIpText, false)
        }
        var draft by remember(field) { mutableStateOf(initial) }
        AlertDialog(
            onDismissRequest = { editDialog = null },
            containerColor = TvCardBg,
            titleContentColor = Color.White,
            textContentColor = Color(0xFFD6DCE8),
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { v ->
                        draft = if (isNum) v.filter { it.isDigit() }.take(4) else v.trim().take(45)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isNum) KeyboardType.Number else KeyboardType.Text
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        when (field) {
                            TvEditField.HISTORY_LIMIT -> onHistoryLimitChange(draft)
                            TvEditField.PLAY_LOG_LIMIT -> onPlayLogLimitChange(draft)
                            TvEditField.TV_IP -> onTvIpChange(draft)
                        }
                        editDialog = null
                    },
                    modifier = Modifier.tvFocusable(cornerRadius = 8.dp)
                ) { Text("Применить") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { editDialog = null },
                    modifier = Modifier.tvFocusable(cornerRadius = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun TvDiagChip(label: String, state: Boolean?) {
    val color = when (state) {
        true -> Color(0xFF7CFFB0)
        false -> Color(0xFFE53935)
        null -> Color(0xFF788090)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).background(color, androidx.compose.foundation.shape.CircleShape))
        Text(label, color = Color(0xFFD0D6E4), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TvSectionHeader(title: String) {
    Text(
        text = title,
        color = TvAccent,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun TvToggleRow(
    title: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 10.dp, borderWidth = 3.dp)
            .clip(TvRowShape)
            .background(TvCardBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) TvAccent.copy(alpha = 0.25f) else Color(0xFF232836))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(
                text = if (checked) "ВКЛ" else "ВЫКЛ",
                color = if (checked) TvAccent else Color(0xFF9EA6B8),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TvActionRow(
    title: String,
    subtitle: String,
    trailing: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .tvFocusable(focusedBorderColor = TvAccent, cornerRadius = 10.dp, borderWidth = 3.dp, enabled = enabled)
            .clip(TvRowShape)
            .background(TvCardBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = Color(0xFF9EA6B8),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = trailing,
            color = TvAccent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

