package com.garickbox.jecwebgo.ui.download

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.garickbox.jecwebgo.data.download.DownloadItem
import com.garickbox.jecwebgo.data.download.DownloadedItem
import com.garickbox.jecwebgo.ui.common.win95.Win95Button
import com.garickbox.jecwebgo.ui.common.win95.Win95Checkbox
import com.garickbox.jecwebgo.ui.common.win95.Win95Progress
import com.garickbox.jecwebgo.ui.common.win95.Win95Text
import com.garickbox.jecwebgo.ui.common.win95.win95Bevel
import com.garickbox.jecwebgo.ui.common.win95.win95Border
import com.garickbox.jecwebgo.ui.theme.Win95Colors
import com.garickbox.jecwebgo.util.Helpers

@Composable
internal fun DownloadContentWin95(
    state: DownloadUiState,
    vm: DownloadViewModel,
    ctx: Context,
    onActiveLongPress: (IntOffset, DownloadItem) -> Unit = { _, _ -> },
    onGroupLongPress: (IntOffset, QueueGroup, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onHistoryLongPress: (IntOffset, DownloadedItem) -> Unit = { _, _ -> }
) {
    val listState = rememberLazyListState()
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(Win95Colors.Face).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (state.showActiveSection) {
            item(key = "hdr_active") {
                SectionHeaderWin95(
                    title = "Сейчас качается",
                    count = if (state.active != null) "1" else "0",
                    extra = state.active?.let {
                        if (it.status == DownloadItem.Status.PAUSED) "⏸"
                        else {
                            val sp = Helpers.formatSpeed(it.speedBps)
                            val rem = it.totalBytes - it.downloadedBytes
                            if (it.speedBps > 0L && rem > 0L) {
                                val sec = rem / it.speedBps
                                val eta = when {
                                    sec >= 3600 -> "~${sec / 3600}ч"
                                    sec >= 60 -> "~${sec / 60}мин"
                                    else -> "~${sec}с"
                                }
                                "$sp · $eta"
                            } else sp
                        }
                    } ?: "",
                    collapsed = "active" in state.collapsedSections,
                    onClick = { vm.toggleSection("active") }
                )
            }
            if ("active" !in state.collapsedSections) {
                item(key = "active_card") {
                    val a = state.active
                    if (a != null) {
                        ActiveCardWin95(
                            item = a,
                            onPause = { vm.pauseActive() },
                            onResume = { vm.resumeActive() },
                            onStop = { vm.stopActive() },
                            onWatch = { vm.watchActive(ctx) },
                            onProps = { vm.showProps(DownloadUiState.PropsTarget("active", a.id, a.request.title)) },
                            onLongPress = { pos -> onActiveLongPress(pos, a) }
                        )
                    }
                }
            }
        }

        val groups = state.queueGroups
        val activeGroups = groups.filter { !it.isPaused }
        val pausedGroups = groups.filter { it.isPaused }

        if (activeGroups.isNotEmpty()) {
            item(key = "hdr_queue") {
                SectionHeaderWin95(
                    title = "В очереди",
                    count = "(${activeGroups.size} ${if (activeGroups.size == 1) "группа" else "групп"})",
                    extra = "",
                    collapsed = "queue" in state.collapsedSections,
                    onClick = { vm.toggleSection("queue") }
                )
            }
            if ("queue" !in state.collapsedSections) {
                itemsIndexed(activeGroups, key = { idx, g -> "q_${g.key}_$idx" }) { idx, group ->
                    FolderCardWin95(
                        group = group,
                        isExpanded = group.key in state.expandedFolders,
                        isSelected = group.key in state.selection,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < activeGroups.size - 1,
                        onToggleExpand = { vm.toggleFolder(group.key) },
                        onToggleSelect = { vm.toggleSelection(group.key) },
                        onMoveUp = { vm.moveGroupUp(group.key) },
                        onMoveDown = { vm.moveGroupDown(group.key) },
                        onPause = { vm.pauseGroup(group.key) },
                        onResume = { vm.resumeGroup(group.key) },
                        onRemove = { vm.removeGroup(group.key) },
                        onFilePause = { vm.pauseFile(it) },
                        onFileResume = { vm.resumeFile(it) },
                        onFileRemove = { vm.removeFile(it) },
                        onProps = { vm.showProps(DownloadUiState.PropsTarget("group", group.key, group.title)) },
                        onLongPress = { pos -> onGroupLongPress(pos, group, idx > 0, idx < activeGroups.size - 1) }
                    )
                }
            }
        }

        if (pausedGroups.isNotEmpty()) {
            item(key = "hdr_paused") {
                SectionHeaderWin95(
                    title = "Отложенные",
                    count = "(${pausedGroups.size})",
                    extra = "",
                    collapsed = "paused" in state.collapsedSections,
                    onClick = { vm.toggleSection("paused") }
                )
            }
            if ("paused" !in state.collapsedSections) {
                itemsIndexed(pausedGroups, key = { idx, g -> "p_${g.key}_$idx" }) { _, group ->
                    FolderCardWin95(
                        group = group,
                        isExpanded = group.key in state.expandedFolders,
                        isSelected = group.key in state.selection,
                        canMoveUp = false,
                        canMoveDown = false,
                        onToggleExpand = { vm.toggleFolder(group.key) },
                        onToggleSelect = { vm.toggleSelection(group.key) },
                        onMoveUp = {},
                        onMoveDown = {},
                        onPause = { vm.pauseGroup(group.key) },
                        onResume = { vm.resumeGroup(group.key) },
                        onRemove = { vm.removeGroup(group.key) },
                        onFilePause = { vm.pauseFile(it) },
                        onFileResume = { vm.resumeFile(it) },
                        onFileRemove = { vm.removeFile(it) },
                        onProps = { vm.showProps(DownloadUiState.PropsTarget("group", group.key, group.title)) },
                        onLongPress = { pos -> onGroupLongPress(pos, group, false, false) }
                    )
                }
            }
        }

        val hist = state.filteredHistory
        if (state.filter == DownloadUiState.Filter.ALL || state.filter == DownloadUiState.Filter.DONE) {
            item(key = "hdr_history") {
                SectionHeaderWin95(
                    title = "Скачано",
                    count = "(${hist.size})",
                    extra = if (hist.isNotEmpty()) "Очистить" else "",
                    collapsed = "history" in state.collapsedSections,
                    onClick = { vm.toggleSection("history") },
                    onExtraClick = { if (hist.isNotEmpty()) confirmClear = true }
                )
            }
            if ("history" !in state.collapsedSections) {
                if (hist.isNotEmpty()) {
                    val groupsH = state.historyGroups
                    groupsH.forEach { g ->
                        if (g.isFolder) {
                            item(key = "hgrp_${g.key}") {
                                HistoryFolderRowWin95(
                                    group = g,
                                    isExpanded = g.key in state.expandedHistoryFolders,
                                    onToggle = { vm.toggleHistoryFolder(g.key) }
                                )
                            }
                            if (g.key in state.expandedHistoryFolders) {
                                itemsIndexed(g.items, key = { idx, h -> "hfg_${g.key}_${h.id}_$idx" }) { _, item ->
                                    HistoryRowWin95(
                                        item = item,
                                        isSelected = item.id in state.selection,
                                        onToggleSelect = { vm.toggleSelection(item.id) },
                                        onPlay = { vm.openItem(ctx, item) },
                                        onDelete = { vm.showDeleteDialog(item) },
                                        onProps = { vm.showProps(DownloadUiState.PropsTarget("history", item.id, item.fileName)) },
                                        onLongPress = { pos -> onHistoryLongPress(pos, item) }
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(g.items, key = { idx, h -> "hroot_${h.id}_$idx" }) { _, item ->
                                HistoryRowWin95(
                                    item = item,
                                    isSelected = item.id in state.selection,
                                    onToggleSelect = { vm.toggleSelection(item.id) },
                                    onPlay = { vm.openItem(ctx, item) },
                                    onDelete = { vm.showDeleteDialog(item) },
                                    onProps = { vm.showProps(DownloadUiState.PropsTarget("history", item.id, item.fileName)) },
                                    onLongPress = { pos -> onHistoryLongPress(pos, item) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.active == null && groups.isEmpty() && hist.isEmpty()) {
            item(key = "all_empty") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📥", fontSize = 36.sp)
                        Spacer(Modifier.height(6.dp))
                        Win95Text("Здесь появятся загрузки", bold = true)
                        Spacer(Modifier.height(4.dp))
                        Win95Text("Открой фильм → ⬇ Скачать", fontSize = 10, color = Win95Colors.TextDim)
                    }
                }
            }
        }

        item(key = "spacer") { Spacer(Modifier.height(8.dp)) }
    }

    if (confirmClear) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { confirmClear = false }) {
            androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = Win95Colors.Face) {
                Column(Modifier.padding(16.dp)) {
                    Text("Очистить историю скачанного?", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Win95Colors.Text)
                    Spacer(Modifier.height(8.dp))
                    Text("Файлы на диске не удаляются — очистится только список «Скачано».", fontSize = 12.sp, color = Win95Colors.TextDim)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.OutlinedButton(onClick = { confirmClear = false }, modifier = Modifier.weight(1f)) { Text("Отмена") }
                        androidx.compose.material3.Button(onClick = { confirmClear = false; vm.clearHistory(ctx) }, modifier = Modifier.weight(1f)) { Text("Очистить") }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderWin95(
    title: String,
    count: String = "",
    extra: String = "",
    collapsed: Boolean = false,
    onClick: () -> Unit,
    onExtraClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 3.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (collapsed) "▶" else "▼",
            fontSize = 9.sp, color = Win95Colors.Text,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.width(12.dp)
        )
        Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace, color = Win95Colors.Text)
        if (count.isNotBlank()) {
            Spacer(Modifier.width(4.dp))
            Text(count, fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.Navy)
        }
        Spacer(Modifier.weight(1f))
        if (extra.isNotBlank()) {
            Text(
                extra, fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                color = Win95Colors.Navy,
                modifier = if (onExtraClick != null) Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onExtraClick
                    ) else Modifier
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActiveCardWin95(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onWatch: () -> Unit,
    onProps: () -> Unit,
    onLongPress: (IntOffset) -> Unit = {}
) {
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    Column(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { posInRoot = it.positionInRoot() }
            .pointerInput(item.id) {
                detectTapGestures(
                    onLongPress = { local ->
                        val abs = posInRoot + local
                        onLongPress(IntOffset(abs.x.toInt(), abs.y.toInt()))
                    }
                )
            }
            .background(Win95Colors.Face)
            .win95Bevel(raised = true, thickness = 2.dp)
            .padding(5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("📥", fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Text(
                item.request.title,
                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, color = Win95Colors.Text,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                Modifier
                    .size(16.dp, 14.dp)
                    .background(Win95Colors.Face)
                    .win95Bevel(raised = true, thickness = 1.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onProps
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("⋯", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            item.request.fileName,
            fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Win95Progress(progress = item.progress, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${(item.progress * 100).toInt()}%", fontSize = 10.sp,
                fontFamily = FontFamily.Monospace, color = Win95Colors.Text)
            Spacer(Modifier.weight(1f))
            Text(
                "${Helpers.formatSize(item.downloadedBytes)} / ${Helpers.formatSize(item.totalBytes)}",
                fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.Text
            )
            Spacer(Modifier.width(8.dp))
            if (item.status == DownloadItem.Status.PAUSED) {
                Text("⏸", fontSize = 10.sp, color = Win95Colors.Olive, fontFamily = FontFamily.Monospace)
            } else {
                Text(Helpers.formatSpeed(item.speedBps),
                    fontSize = 10.sp, color = Win95Colors.Green,
                    fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Win95Button(onClick = if (item.status == DownloadItem.Status.PAUSED) onResume else onPause,
                modifier = Modifier.weight(1f).height(24.dp)) {
                Text(if (item.status == DownloadItem.Status.PAUSED) "▶ Дальше" else "⏸ Пауза",
                    fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
            Win95Button(onClick = onStop, modifier = Modifier.weight(1f).height(24.dp)) {
                Text("⏹ Стоп", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
            if (item.downloadedBytes > 5L * 1024 * 1024) {
                Win95Button(onClick = onWatch, modifier = Modifier.weight(1f).height(24.dp)) {
                    Text("▶ Смотреть", fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderCardWin95(
    group: QueueGroup,
    isExpanded: Boolean,
    isSelected: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
    onFilePause: (String) -> Unit,
    onFileResume: (String) -> Unit,
    onFileRemove: (String) -> Unit,
    onProps: () -> Unit,
    onLongPress: (IntOffset) -> Unit = {}
) {
    val isFolder = group.isFolder
    var posInRoot by remember { mutableStateOf(Offset.Zero) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(if (isSelected) Win95Colors.Navy.copy(alpha = 0.15f) else Win95Colors.Face)
            .win95Border(raised = true)
            .padding(0.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { posInRoot = it.positionInRoot() }
                .pointerInput(group.key) {
                    detectTapGestures(
                        onTap = { if (isFolder) onToggleExpand() else onProps() },
                        onLongPress = { local ->
                            val abs = posInRoot + local
                            onLongPress(IntOffset(abs.x.toInt(), abs.y.toInt()))
                        }
                    )
                }
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Win95Checkbox(
                checked = isSelected,
                onToggle = onToggleSelect
            )
            Spacer(Modifier.width(4.dp))
            if (isFolder) {
                Text(if (isExpanded) "▼" else "▶",
                    fontSize = 8.sp, color = Win95Colors.Text,
                    fontFamily = FontFamily.Monospace, modifier = Modifier.width(10.dp))
                Text("📁", fontSize = 14.sp)
            } else {
                Spacer(Modifier.width(10.dp))
                Text("📄", fontSize = 14.sp)
            }
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        group.title,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace, color = Win95Colors.Text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFolder) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "(${group.fileCount} ${if (group.fileCount == 1) "файл" else if (group.fileCount < 5) "файла" else "файлов"})",
                            fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim
                        )
                    }
                }
                if (group.parentDir.isNotBlank()) {
                    Text(group.parentDir.substringAfterLast("/"),
                        fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val err = group.items.firstNotNullOfOrNull { it.error }
                if (err != null) {
                    Text("⚠ $err",
                        fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.Red,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(4.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Helpers.formatSize(group.totalBytes),
                    fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim
                )
                if (group.isPaused) {
                    Text("⏸", fontSize = 9.sp, color = Win95Colors.Olive, fontFamily = FontFamily.Monospace)
                }
            }
        }

        if (isFolder && isExpanded) {
            HorizontalDividerWin95()
            group.items.forEach { f ->
                val fPaused = f.status == DownloadItem.Status.PAUSED
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Win95Colors.FaceLight)
                        .padding(start = 26.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (f.request.fileName.endsWith(".srt") || f.request.fileName.endsWith(".ass")) "📄" else "🎬",
                        fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(f.request.fileName,
                            fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.Text,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alpha(if (fPaused) 0.6f else 1f))
                        Text(Helpers.formatSize(f.request.totalBytes),
                            fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim)
                    }
                    Win95SmallBtn4(if (fPaused) "▶" else "⏸") { if (fPaused) onFileResume(f.id) else onFilePause(f.id) }
                    Win95SmallBtn4("✕") { onFileRemove(f.id) }
                }
            }
        }

        if (!isExpanded || !isFolder) {
            HorizontalDividerWin95()
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Win95Colors.Face)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Win95SmallBtn4("↑") { if (canMoveUp) onMoveUp() }
                Win95SmallBtn4("↓") { if (canMoveDown) onMoveDown() }
                Win95SmallBtn4(if (group.isPaused) "▶" else "⏸") {
                    if (group.isPaused) onResume() else onPause()
                }
                Win95SmallBtn4("⋯") { onProps() }
                Spacer(Modifier.weight(1f))
                Win95SmallBtn4("✕") { onRemove() }
            }
        }
    }
}

@Composable
private fun Win95SmallBtn4(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(22.dp, 18.dp)
            .background(Win95Colors.Face)
            .win95Bevel(raised = true, thickness = 1.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryFolderRowWin95(
    group: HistoryGroup,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Win95Colors.Face)
            .win95Bevel(raised = true, thickness = 2.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (isExpanded) "▼" else "▶",
            fontSize = 8.sp, color = Win95Colors.Text,
            fontFamily = FontFamily.Monospace, modifier = Modifier.width(10.dp))
        Text("📁", fontSize = 14.sp)
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    group.name,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace, color = Win95Colors.Text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "(${group.fileCount} ${if (group.fileCount == 1) "файл" else if (group.fileCount < 5) "файла" else "файлов"})",
                    fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(
            Helpers.formatSize(group.totalBytes),
            fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim
        )
    }
}

@Composable
private fun HistoryRowWin95(
    item: DownloadedItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onProps: () -> Unit,
    onLongPress: (IntOffset) -> Unit = {}
) {
    var posInRoot by remember { mutableStateOf(Offset.Zero) }
    Row(
        Modifier
            .fillMaxWidth()
            .onGloballyPositioned { posInRoot = it.positionInRoot() }
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onProps() },
                    onLongPress = { local ->
                        val abs = posInRoot + local
                        onLongPress(IntOffset(abs.x.toInt(), abs.y.toInt()))
                    }
                )
            }
            .background(if (isSelected) Win95Colors.Navy.copy(alpha = 0.15f) else Win95Colors.Face)
            .win95Border(raised = true)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Win95Checkbox(
            checked = isSelected,
            onToggle = onToggleSelect
        )
        Spacer(Modifier.width(4.dp))
        Text("💾", fontSize = 12.sp)
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.fileName,
                fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                "${Helpers.formatSize(item.sizeBytes)} · ${formatDlDate(item.completedAt)}",
                fontSize = 9.sp, fontFamily = FontFamily.Monospace, color = Win95Colors.TextDim
            )
        }
        Spacer(Modifier.width(4.dp))
        Win95SmallBtn4("▶") { onPlay() }
        Win95SmallBtn4("⋯") { onProps() }
        Win95SmallBtn4("✕") { onDelete() }
    }
}
