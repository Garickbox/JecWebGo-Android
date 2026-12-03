package com.garickbox.jecwebgo.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.garickbox.jecwebgo.data.download.DownloadItem
import com.garickbox.jecwebgo.ui.common.tvFocusable
import com.garickbox.jecwebgo.ui.common.win95.Win95Button
import com.garickbox.jecwebgo.ui.common.win95.Win95Text
import com.garickbox.jecwebgo.ui.common.win95.Win95TitleBar
import com.garickbox.jecwebgo.ui.common.win95.win95Bevel
import com.garickbox.jecwebgo.ui.common.win95.win95Border
import com.garickbox.jecwebgo.ui.theme.Win95Colors

@Composable
internal fun HelpDialogWin95(onClose: () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .width(340.dp)
                .background(Win95Colors.Face)
                .win95Bevel(raised = true, thickness = 2.dp)
                .padding(2.dp)
        ) {
            Win95TitleBar(title = "Справка — JecWeb Загрузки", icon = "❓")
            Spacer(Modifier.height(10.dp))
            Column(Modifier.padding(horizontal = 12.dp)) {
                Win95Text("Долгое нажатие", bold = true, fontSize = 11)
                Win95Text("Контекстное меню (magnet, поделиться, свойства)", fontSize = 10, color = Win95Colors.TextDim)
                Spacer(Modifier.height(8.dp))
                Win95Text("Скачанные файлы", bold = true, fontSize = 11)
                Win95Text("Видны все файлы из Download/JecWeb", fontSize = 10, color = Win95Colors.TextDim)
                Spacer(Modifier.height(8.dp))
                Win95Text("Очередь", bold = true, fontSize = 11)
                Win95Text("Кнопки Пауза / Возобновить на группах", fontSize = 10, color = Win95Colors.TextDim)
                Spacer(Modifier.height(8.dp))
                Win95Text("Алфавит по умолчанию", bold = true, fontSize = 11)
                Win95Text("Можно изменить в меню Вид → Сортировка", fontSize = 10, color = Win95Colors.TextDim)
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Win95Button(onClick = onClose, modifier = Modifier.width(90.dp).height(24.dp)) {
                    Text("OK", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
internal fun Win95MenuBar(
    state: DownloadUiState,
    onOpenFolder: () -> Unit,
    onSettings: () -> Unit,
    onRefresh: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onClearCompleted: () -> Unit,
    onExpandAll: () -> Unit,
    onCollapseAll: () -> Unit,
    onSort: (DownloadUiState.Sort) -> Unit,
    onAbout: () -> Unit,
    onHelp: () -> Unit
) {
    var openMenu by remember { mutableStateOf<String?>(null) }
    var menuX by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Win95Colors.Face)
                .win95Border(raised = true)
                .padding(horizontal = 2.dp)
        ) {
            MenuItem("Файл", openMenu == "file") { menuX = 4; openMenu = "file" }
            MenuItem("Правка", openMenu == "edit") { menuX = 56; openMenu = "edit" }
            MenuItem("Вид", openMenu == "view") { menuX = 116; openMenu = "view" }
            MenuItem("Справка", openMenu == "help") { menuX = 164; openMenu = "help" }
        }

        if (openMenu != null) {
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(menuX, 24),
                onDismissRequest = { openMenu = null },
                properties = PopupProperties(focusable = true)
            ) {
                Win95DropdownMenu {
                    when (openMenu) {
                        "file" -> {
                            DropdownOption("📂 Открыть папку", "Ctrl+O") { openMenu = null; onOpenFolder() }
                            DropdownOption("⚙ Настройки", "Ctrl+,") { openMenu = null; onSettings() }
                            DropdownSep()
                            DropdownOption("🔄 Обновить список", "F5") { openMenu = null; onRefresh() }
                        }
                        "edit" -> {
                            val canPause = state.active != null || state.queue.any { it.status != DownloadItem.Status.PAUSED }
                            val canResume = state.active?.status == DownloadItem.Status.PAUSED || state.queue.any { it.status == DownloadItem.Status.PAUSED }
                            DropdownOption("⏸ Пауза всех", "", disabled = !canPause) { openMenu = null; onPauseAll() }
                            DropdownOption("▶ Возобновить всех", "", disabled = !canResume) { openMenu = null; onResumeAll() }
                            DropdownSep()
                            DropdownOption("☑ Выбрать всё", "Ctrl+A", disabled = state.queueGroups.isEmpty() && state.history.isEmpty()) { openMenu = null; onSelectAll() }
                            DropdownOption("✕ Снять выбор", "", disabled = state.selection.isEmpty()) { openMenu = null; onClearSelection() }
                            DropdownSep()
                            DropdownOption("🗑 Очистить завершённые", "", disabled = state.history.isEmpty()) { openMenu = null; onClearCompleted() }
                        }
                        "view" -> {
                            DropdownOption("📂 Развернуть все папки", "", disabled = state.queueGroups.isEmpty() || state.queueGroups.all { it.key in state.expandedFolders }) { openMenu = null; onExpandAll() }
                            DropdownOption("📁 Свернуть все папки", "", disabled = state.expandedFolders.isEmpty()) { openMenu = null; onCollapseAll() }
                            DropdownSep()
                            DropdownOption("🔤 Сортировать по имени", "") { openMenu = null; onSort(DownloadUiState.Sort.NAME) }
                            DropdownOption("📏 По размеру", "") { openMenu = null; onSort(DownloadUiState.Sort.SIZE) }
                            DropdownOption("📅 По дате", "") { openMenu = null; onSort(DownloadUiState.Sort.DATE) }
                            DropdownOption("↺ По умолчанию", "") { openMenu = null; onSort(DownloadUiState.Sort.DEFAULT) }
                        }
                        "help" -> {
                            DropdownOption("ℹ О программе JecWeb", "") { openMenu = null; onAbout() }
                            DropdownOption("❓ Справка", "") { openMenu = null; onHelp() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(label: String, isOpen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (isOpen) Win95Colors.Navy else Win95Colors.Face)
            .tvFocusable(focusedBorderColor = Win95Colors.Navy, cornerRadius = 0.dp, borderWidth = 2.dp, liteMode = true)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = if (isOpen) Win95Colors.TextLight else Win95Colors.Text
        )
    }
}

@Composable
private fun Win95DropdownMenu(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .widthIn(min = 200.dp)
            .background(Win95Colors.Face)
            .win95Bevel(raised = true, thickness = 2.dp)
            .padding(2.dp),
        content = content
    )
}

@Composable
private fun DropdownOption(
    label: String,
    shortcut: String,
    disabled: Boolean = false,
    onClick: () -> Unit
) {
    val labelColor = if (disabled) Win95Colors.TextDisabled else Win95Colors.Text
    val shortcutColor = if (disabled) Win95Colors.TextDisabled else Win95Colors.TextDim
    Row(
        Modifier
            .fillMaxWidth()
            .background(Win95Colors.Face)
            .tvFocusable(focusedBorderColor = Win95Colors.Navy, cornerRadius = 0.dp, borderWidth = 2.dp, enabled = !disabled)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !disabled,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = labelColor,
            modifier = Modifier.weight(1f)
        )
        if (shortcut.isNotBlank()) {
            Text(
                shortcut,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = shortcutColor
            )
        }
    }
}

@Composable
private fun DropdownSep() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp, horizontal = 3.dp)
            .height(2.dp)
            .background(Win95Colors.Gray)
    )
}

@Composable
internal fun Win95Toolbar(
    search: String,
    onSearchChange: (String) -> Unit,
    filter: DownloadUiState.Filter,
    onFilterChange: (DownloadUiState.Filter) -> Unit
) {
    val focusManager = LocalFocusManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(Win95Colors.Face)
            .win95Border(raised = true)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(22.dp)
                .background(Win95Colors.White)
                .win95Bevel(raised = false, thickness = 2.dp)
                .tvFocusable(focusedBorderColor = Win95Colors.Navy, cornerRadius = 0.dp, borderWidth = 2.dp)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (search.isEmpty()) {
                Text(
                    "Поиск...",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Win95Colors.TextDisabled
                )
            }
            BasicTextField(
                value = search,
                onValueChange = onSearchChange,
                textStyle = TextStyle(
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Win95Colors.Text
                ),
                singleLine = true,
                cursorBrush = SolidColor(Win95Colors.Text),
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown) {
                            when (ev.key) {
                                Key.DirectionDown -> {
                                    focusManager.moveFocus(FocusDirection.Down)
                                    true
                                }
                                Key.DirectionUp -> {
                                    focusManager.moveFocus(FocusDirection.Up)
                                    true
                                }
                                else -> false
                            }
                        } else false
                    }
            )
        }
        FilterDropdownWin95(filter, onFilterChange)
    }
}

@Composable
private fun FilterDropdownWin95(current: DownloadUiState.Filter, onSelect: (DownloadUiState.Filter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = when (current) {
        DownloadUiState.Filter.ALL -> "Всё"
        DownloadUiState.Filter.ACTIVE -> "Активные"
        DownloadUiState.Filter.QUEUE -> "Очередь"
        DownloadUiState.Filter.PAUSED -> "Отложенные"
        DownloadUiState.Filter.DONE -> "Скачано"
    }
    Box {
        Box(
            Modifier
                .height(22.dp)
                .background(Win95Colors.Face)
                .win95Bevel(raised = true, thickness = 2.dp)
                .tvFocusable(focusedBorderColor = Win95Colors.Navy, cornerRadius = 0.dp, borderWidth = 2.dp, liteMode = true)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { open = !open }
                )
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.width(4.dp))
                Text("▼", fontSize = 8.sp, fontFamily = FontFamily.Monospace)
            }
        }
        if (open) {
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, 24),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true)
            ) {
                Win95DropdownMenu {
                    listOf(
                        "Всё" to DownloadUiState.Filter.ALL,
                        "Активные" to DownloadUiState.Filter.ACTIVE,
                        "Очередь" to DownloadUiState.Filter.QUEUE,
                        "Отложенные" to DownloadUiState.Filter.PAUSED,
                        "Скачано" to DownloadUiState.Filter.DONE
                    ).forEach { (lbl, f) ->
                        DropdownOption(
                            (if (current == f) "✓ " else "  ") + lbl, ""
                        ) { open = false; onSelect(f) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Win95SelectionPanel(
    count: Int,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Win95Colors.Navy)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "$count",
            fontSize = 11.sp, fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace, color = Win95Colors.TextLight
        )
        Text("выбрано", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextLight)
        Spacer(Modifier.weight(1f))
        Win95SmallBtn("⏸", onPause)
        Win95SmallBtn("▶", onResume)
        Win95SmallBtn("✕", onRemove)
        Win95SmallBtn("Снять", onClear)
    }
}

@Composable
private fun Win95SmallBtn(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(18.dp)
            .background(Win95Colors.Face)
            .win95Bevel(raised = true, thickness = 1.dp)
            .tvFocusable(focusedBorderColor = Win95Colors.Navy, cornerRadius = 0.dp, borderWidth = 2.dp, liteMode = true)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.Text)
    }
}

@Composable
internal fun Win95StatusBar(left: String, right: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Win95Colors.Face)
            .win95Border(raised = true)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        StatusSegment(left, Modifier.weight(2f))
        StatusSegment(right, Modifier.weight(1f))
    }
}

@Composable
private fun StatusSegment(text: String, modifier: Modifier) {
    Box(
        modifier
            .height(18.dp)
            .background(Win95Colors.Face)
            .win95Bevel(raised = false, thickness = 1.dp)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(text, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.Text, maxLines = 1)
    }
}

@Composable
internal fun HorizontalDividerWin95() {
    Box(
        Modifier.fillMaxWidth().height(1.dp).background(Win95Colors.Gray)
    )
}

internal fun formatDlDate(ms: Long): String {
    val sdf = java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault())
    return sdf.format(java.util.Date(ms))
}
