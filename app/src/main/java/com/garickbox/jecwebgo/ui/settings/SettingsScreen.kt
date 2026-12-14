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

@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    onSettingsChanged: () -> Unit = {},
    bottomBarHeight: Dp = 0.dp,
    isTv: Boolean = false
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf(SettingsStore.load(ctx)) }
    var historyLimitText by remember { mutableStateOf(s.history_limit.toString()) }
    var playLogLimitText by remember { mutableStateOf(s.play_log_limit.toString()) }
    var tvIpText by remember { mutableStateOf(s.tv_ip) }
    var jacredBaseText by remember { mutableStateOf(s.jacred_base_url) }
    var jacredKeyText by remember { mutableStateOf(s.jacred_api_key) }
    val localIp = remember { TvSupport.localLanIp() }
    var dbCount by remember { mutableIntStateOf(0) }
    var dbLastUpdate by remember { mutableStateOf("—") }
    var dbRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            val items = withContext(Dispatchers.IO) { com.garickbox.jecwebgo.data.network.DataRepository.loadCached(ctx) }
            dbCount = items.size
            val age = withContext(Dispatchers.IO) { com.garickbox.jecwebgo.data.network.DataRepository.cacheAge(ctx) }
            if (age < Long.MAX_VALUE / 2) {
                dbLastUpdate = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date(System.currentTimeMillis() - age))
            }
        } catch (_: Exception) {}
    }

    val saveAndClose: () -> Unit = {
        val updated = s.copy(
            history_limit = historyLimitText.toIntOrNull()?.coerceIn(1, 500) ?: s.history_limit,
            play_log_limit = playLogLimitText.toIntOrNull()?.coerceIn(1, 500) ?: s.play_log_limit,
            tv_ip = tvIpText.ifBlank { s.tv_ip },
            jacred_base_url = jacredBaseText.trim().trimEnd('/').ifBlank { s.jacred_base_url },
            jacred_api_key = jacredKeyText.trim()
        )
        SettingsStore.save(ctx, updated)
        ctx.toast("Сохранено")
        onSettingsChanged()
        onBack()
    }

    val refreshDb: () -> Unit = {
        if (!dbRefreshing) {
            dbRefreshing = true
            scope.launch {
                try {
                    val items = withContext(Dispatchers.IO) {
                        com.garickbox.jecwebgo.data.network.DataRepository.refresh(ctx)
                    }
                    dbCount = items.size
                    val age2 = withContext(Dispatchers.IO) { com.garickbox.jecwebgo.data.network.DataRepository.cacheAge(ctx) }
                    if (age2 < Long.MAX_VALUE / 2) {
                        dbLastUpdate = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault())
                            .format(java.util.Date(System.currentTimeMillis() - age2))
                    }
                    dbRefreshing = false
                    ctx.toast("Обновлено: ${items.size}")
                } catch (e: Exception) {
                    dbRefreshing = false
                    ctx.toast("Ошибка: ${e.message}")
                }
            }
        }
    }

    if (isTv) {
        TvSettingsContent(
            s = s,
            onUpdate = { s = it },
            historyLimitText = historyLimitText,
            onHistoryLimitChange = { historyLimitText = it },
            playLogLimitText = playLogLimitText,
            onPlayLogLimitChange = { playLogLimitText = it },
            tvIpText = tvIpText,
            onTvIpChange = { tvIpText = it },
            localIp = localIp,
            dbCount = dbCount,
            dbLastUpdate = dbLastUpdate,
            dbRefreshing = dbRefreshing,
            onRefreshDb = refreshDb,
            onSave = saveAndClose,
            onCancel = onBack
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Win95Colors.Teal)
            .navigationBarsPadding()
            .padding(4.dp)
            .padding(bottom = bottomBarHeight)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Win95Colors.Face)
                .win95Bevel(raised = true, thickness = 2.dp)
                .padding(2.dp)
        ) {
            Win95TitleBar(
                title = "Настройки — JecWeb",
                icon = "⚙",
                showClose = false
            )

            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {
                item(key = "sec_db") {
                    SettingSection(
                        "📀 База данных",
                        trailing = if (dbCount > 0) "$dbCount · $dbLastUpdate" else "не загружена"
                    ) {
                        Win95Button(
                            onClick = refreshDb,
                            enabled = !dbRefreshing,
                            modifier = Modifier.fillMaxWidth().height(26.dp)
                        ) {
                            Text(
                                if (dbRefreshing) "⏳ Обновление..." else "🔄 Обновить",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                item(key = "sec_behavior") {
                    SettingSection("⚙ Поведение") {
                        ToggleSettingRow(
                            checked = s.enable_bookmarks,
                            label = "Закладки включены",
                            onToggle = { s = s.copy(enable_bookmarks = !s.enable_bookmarks) }
                        )
                        ToggleSettingRow(
                            checked = s.enable_play_log,
                            label = "История просмотров включена",
                            onToggle = { s = s.copy(enable_play_log = !s.enable_play_log) }
                        )
                        SettingRow {
                            Box(Modifier.width(140.dp)) {
                                SettingLabel("Лимит истории поиска")
                            }
                            Win95TextField(
                                value = historyLimitText,
                                onValueChange = { v -> historyLimitText = v.filter { it.isDigit() }.take(4) },
                                keyboardType = KeyboardType.Number,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SettingRow {
                            Box(Modifier.width(140.dp)) {
                                SettingLabel("Лимит истории просмотров")
                            }
                            Win95TextField(
                                value = playLogLimitText,
                                onValueChange = { v -> playLogLimitText = v.filter { it.isDigit() }.take(4) },
                                keyboardType = KeyboardType.Number,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item(key = "sec_jacred") {
                    SettingSection("🔍 JacRed (поиск торрентов)") {
                        SettingRow {
                            Box(Modifier.width(140.dp)) {
                                SettingLabel("Инстанс JacRed")
                            }
                            Win95TextField(
                                value = jacredBaseText,
                                onValueChange = { jacredBaseText = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SettingRow {
                            Box(Modifier.width(140.dp)) {
                                SettingLabel("API-ключ JacRed")
                            }
                            Win95TextField(
                                value = jacredKeyText,
                                onValueChange = { jacredKeyText = it },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        SettingLabel("Публичный jac.red с v4 требует ключ администратора инстанса. Поднимите свой JacRed (Docker, sync базы) и укажите адрес и свой ключ. Если инстанс недоступен, поиск подстрахуется открытым apibay.org.")
                    }
                }

                item(key = "sec_playback") {
                    SettingSection("🎬 Воспроизведение") {
                        SettingLabel("Аппаратное декодирование")
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(
                                Triple("auto", "Auto", "HW→SW"),
                                Triple("full", "Full", "HW+DR"),
                                Triple("sw", "SW", "только SW")
                            ).forEach { (id, label, hint) ->
                                val selected = s.hw_mode == id
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .background(if (selected) Win95Colors.FaceDark else Win95Colors.Face)
                                        .then(if (selected) Modifier.win95Bevel(raised = false, thickness = 2.dp) else Modifier.win95Bevel(raised = true, thickness = 2.dp))
                                        .tvFocusable(
                                            focusedBorderColor = Win95Colors.Navy,
                                            cornerRadius = 0.dp,
                                            borderWidth = 2.dp,
                                            liteMode = true
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { s = s.copy(hw_mode = id) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Win95Radio(selected = selected, onSelect = {}, focusable = false)
                                    Spacer(Modifier.width(4.dp))
                                    Column {
                                        Text(
                                            label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            color = Win95Colors.Text
                                        )
                                        Text(
                                            hint,
                                            fontSize = 8.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Win95Colors.TextDim
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "sec_tracks") {
                    SettingSection("🔊 Авто-выбор дорожек") {
                        ToggleSettingRow(
                            checked = s.auto_russian_audio,
                            label = "Авто-русская аудиодорожка",
                            onToggle = { s = s.copy(auto_russian_audio = !s.auto_russian_audio) }
                        )
                        ToggleSettingRow(
                            checked = s.auto_russian_subs,
                            label = "Авто-русские субтитры",
                            onToggle = { s = s.copy(auto_russian_subs = !s.auto_russian_subs) }
                        )
                    }
                }

                item(key = "sec_tv") {
                    SettingSection("📺 Android TV") {
                        SettingLabel("Режим интерфейса")
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(
                                Triple("auto", "Auto", "по устройству"),
                                Triple("tv", "ТВ", "верхняя панель"),
                                Triple("phone", "Телефон", "нижнее меню")
                            ).forEach { (id, label, hint) ->
                                val selected = s.tv_ui_mode == id
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .background(if (selected) Win95Colors.FaceDark else Win95Colors.Face)
                                        .then(if (selected) Modifier.win95Bevel(raised = false, thickness = 2.dp) else Modifier.win95Bevel(raised = true, thickness = 2.dp))
                                        .tvFocusable(
                                            focusedBorderColor = Win95Colors.Navy,
                                            cornerRadius = 0.dp,
                                            borderWidth = 2.dp,
                                            liteMode = true
                                        )
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { s = s.copy(tv_ui_mode = id) }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Win95Radio(selected = selected, onSelect = {}, focusable = false)
                                    Spacer(Modifier.width(4.dp))
                                    Column {
                                        Text(
                                            label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            color = Win95Colors.Text
                                        )
                                        Text(
                                            hint,
                                            fontSize = 8.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = Win95Colors.TextDim
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        SettingRow {
                            Box(Modifier.width(140.dp)) {
                                SettingLabel("Отступ края (Overscan)")
                            }
                            Win95Button(
                                onClick = { s = s.copy(tv_overscan_pct = (s.tv_overscan_pct - 1).coerceIn(0, 6)) },
                                modifier = Modifier.width(34.dp).height(24.dp)
                            ) { Text("-", fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${s.tv_overscan_pct}%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = Win95Colors.Text
                            )
                            Spacer(Modifier.width(6.dp))
                            Win95Button(
                                onClick = { s = s.copy(tv_overscan_pct = (s.tv_overscan_pct + 1).coerceIn(0, 6)) },
                                modifier = Modifier.width(34.dp).height(24.dp)
                            ) { Text("+", fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
                        }
                        ToggleSettingRow(
                            checked = s.tv_lite_mode,
                            label = "Lite фокус (без анимаций на слабом ТВ)",
                            onToggle = { s = s.copy(tv_lite_mode = !s.tv_lite_mode) }
                        )
                        ToggleSettingRow(
                            checked = s.tv_instant_cast,
                            label = "1-клик запуск на запомненный ТВ",
                            onToggle = { s = s.copy(tv_instant_cast = !s.tv_instant_cast) }
                        )
                        if (s.tv_cast_kind.isNotBlank() || s.tv_dlna_name.isNotBlank()) {
                            SettingRow {
                                Text(
                                    "Запомнен ТВ: ${s.tv_dlna_name.ifBlank { s.tv_ip }} (${s.tv_cast_kind.uppercase()})",
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = Win95Colors.Navy,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                Win95Button(
                                    onClick = {
                                        s = s.copy(tv_cast_kind = "", tv_dlna_control_url = "", tv_dlna_name = "")
                                    },
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Text("Сбросить ТВ", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                        SettingRow {
                            Box(Modifier.width(140.dp)) {
                                SettingLabel("IP телевизора")
                            }
                            Win95TextField(
                                value = tvIpText,
                                onValueChange = { tvIpText = it.trim().take(45) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (!localIp.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Приёмник этого устройства: $localIp:8099 (TorrServer :${com.garickbox.jecwebgo.torrent.TorrServerLauncher.port})",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Win95Colors.Navy
                            )
                        }
                    }
                }

                item(key = "sec_bottom_pad") {
                    Spacer(Modifier.height(6.dp))
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Win95Button(
                    onClick = saveAndClose,
                    modifier = Modifier.weight(1f).height(32.dp)
                ) {
                    Text("OK", fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
                Win95Button(
                    onClick = onBack,
                    modifier = Modifier.weight(1f).height(32.dp)
                ) {
                    Text("Отмена", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                SettingsStatusSeg("C:\\JecWeb\\config\\", Modifier.weight(2f))
                SettingsStatusSeg("Настройки", Modifier.weight(1f))
            }
        }
    }
}

private enum class TvEditField { HISTORY_LIMIT, PLAY_LOG_LIMIT, TV_IP }

@Composable
private fun TvSettingsContent(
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
            diagJr = runCatching {
                // Достижимость != авторизация: 401 от живого jac.red без ключа — не «мёртв»
                val st = runCatching { com.garickbox.jecwebgo.data.store.SettingsStore.load(ctx) }.getOrNull()
                val base = st?.jacred_base_url?.trim()?.trimEnd('/')?.ifBlank { "https://jac.red" } ?: "https://jac.red"
                val key = st?.jacred_api_key.orEmpty()
                val url = "$base/api/v1.0/torrents?search=jecwebprobe99" + if (key.isNotBlank()) "&apikey=$key" else ""
                val req = okhttp3.Request.Builder().url(url).build()
                com.garickbox.jecwebgo.data.network.HttpClient.probeClient.newCall(req).execute().use { it.code < 500 }
            }.getOrDefault(false)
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

@Composable
private fun SettingSection(
    title: String,
    trailing: String = "",
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Win95Colors.Face)
            .win95Bevel(raised = true, thickness = 2.dp)
            .padding(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = Win95Colors.Text
            )
            if (trailing.isNotBlank()) {
                Spacer(Modifier.weight(1f))
                Text(
                    trailing,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Win95Colors.TextDim
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Win95Colors.Gray)
        )
        Spacer(Modifier.height(6.dp))
        content()
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun ToggleSettingRow(
    checked: Boolean,
    label: String,
    onToggle: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvFocusable(
                focusedBorderColor = Win95Colors.Navy,
                cornerRadius = 0.dp,
                borderWidth = 2.dp,
                liteMode = true
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Win95Checkbox(checked = checked, onToggle = onToggle, focusable = false)
        Spacer(Modifier.width(6.dp))
        SettingLabel(label)
    }
}

@Composable
private fun SettingRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        color = Win95Colors.Text,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun SettingsStatusSeg(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(Win95Colors.Face)
            .win95Bevel(raised = false, thickness = 1.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            color = Win95Colors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
