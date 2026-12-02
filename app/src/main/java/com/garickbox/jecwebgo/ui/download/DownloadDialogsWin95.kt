package com.garickbox.jecwebgo.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.garickbox.jecwebgo.data.download.DownloadItem
import com.garickbox.jecwebgo.data.download.DownloadedItem
import com.garickbox.jecwebgo.ui.common.win95.Win95Button
import com.garickbox.jecwebgo.ui.common.win95.Win95Text
import com.garickbox.jecwebgo.ui.common.win95.Win95TitleBar
import com.garickbox.jecwebgo.ui.common.win95.win95Bevel
import com.garickbox.jecwebgo.ui.common.win95.win95Border
import com.garickbox.jecwebgo.ui.theme.Win95Colors
import com.garickbox.jecwebgo.util.Helpers

@Composable
internal fun DeleteHistoryDialogWin95(
    item: DownloadedItem,
    onCancel: () -> Unit,
    onRemoveFromList: () -> Unit,
    onDeleteFile: () -> Unit
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .width(300.dp)
                .background(Win95Colors.Face)
                .win95Bevel(raised = true, thickness = 2.dp)
                .padding(2.dp)
        ) {
            Win95TitleBar(title = "Удалить файл?", icon = "🗑")
            Spacer(Modifier.height(10.dp))
            Row(Modifier.padding(horizontal = 12.dp)) {
                Text("❓", fontSize = 24.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Win95Text(item.fileName, bold = true, maxLines = 2)
                    Spacer(Modifier.height(6.dp))
                    Win95Text(
                        "Файл: ${Helpers.formatSize(item.sizeBytes)}",
                        fontSize = 10, color = Win95Colors.TextDim
                    )
                    Spacer(Modifier.height(6.dp))
                    Win95Text(
                        "Удалить только из списка или стереть файл с диска?",
                        fontSize = 10, color = Win95Colors.TextDim, maxLines = 3
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Win95Button(onClick = onDeleteFile, modifier = Modifier.weight(1f).height(24.dp)) {
                    Text("🗑 Файл", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
                Win95Button(onClick = onRemoveFromList, modifier = Modifier.weight(1f).height(24.dp)) {
                    Text("📋 Список", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
                Win95Button(onClick = onCancel, modifier = Modifier.weight(1f).height(24.dp)) {
                    Text("Отмена", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
internal fun PropertiesDialogWin95(
    target: DownloadUiState.PropsTarget,
    state: DownloadUiState,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .width(340.dp)
                .heightIn(max = 500.dp)
                .background(Win95Colors.Face)
                .win95Bevel(raised = true, thickness = 2.dp)
                .padding(2.dp)
        ) {
            Win95TitleBar(
                title = "Свойства: ${target.title}",
                icon = "📋",
                onClose = onClose
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                when (target.type) {
                    "active" -> {
                        val a = state.active
                        if (a != null) {
                            PropsHeaderWin95(icon = "📥", title = a.request.title, sub = a.request.fileName)
                            PropsRow("Статус:", if (a.status == DownloadItem.Status.PAUSED) "⏸ Пауза" else "⬇ Загрузка")
                            PropsRow("Прогресс:", "${(a.progress * 100).toInt()}%")
                            PropsRow("Скачано:", Helpers.formatSize(a.downloadedBytes))
                            PropsRow("Всего:", Helpers.formatSize(a.totalBytes))
                            PropsRow("Скорость:", if (a.status == DownloadItem.Status.PAUSED) "—" else Helpers.formatSpeed(a.speedBps))
                            PropsRow("Hash:", a.request.hash.take(16) + "...")
                            PropsRow("Magnet:", a.request.magnet.take(40) + "...")
                        }
                    }
                    "group" -> {
                        val group = state.queueGroups.firstOrNull { it.key == target.key }
                        if (group != null) {
                            val isFolder = group.isFolder
                            PropsHeaderWin95(
                                icon = if (isFolder) "📁" else "📄",
                                title = group.title,
                                sub = if (isFolder) "${group.fileCount} файлов" else "Одиночный файл"
                            )
                            PropsRow("Размер:", Helpers.formatSize(group.totalBytes))
                            PropsRow("Статус:", if (group.isPaused) "⏸ Отложено" else "⏳ В очереди")
                            if (group.parentDir.isNotBlank()) {
                                PropsRow("Папка:", group.parentDir.substringAfterLast("/"))
                            }
                            Spacer(Modifier.height(8.dp))
                            HorizontalDividerWin95()
                            Spacer(Modifier.height(6.dp))
                            Win95Text("Файлы (${group.fileCount}):", bold = true, fontSize = 11)
                            Spacer(Modifier.height(4.dp))
                            group.items.forEach { f ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    Text(if (f.request.fileName.endsWith(".srt")) "📄" else "🎬", fontSize = 11.sp)
                                    Spacer(Modifier.width(4.dp))
                                    Column(Modifier.weight(1f)) {
                                        Win95Text(f.request.fileName, fontSize = 10)
                                        Win95Text(
                                            Helpers.formatSize(f.request.totalBytes),
                                            fontSize = 9, color = Win95Colors.TextDim
                                        )
                                    }
                                }
                            }
                        }
                    }
                    "history" -> {
                        val h = state.history.firstOrNull { it.id == target.key }
                        if (h != null) {
                            PropsHeaderWin95(icon = "💾", title = h.fileName, sub = "Скачано ${formatDlDate(h.completedAt)}")
                            PropsRow("Размер:", Helpers.formatSize(h.sizeBytes))
                            PropsRow("Дата:", formatDlDate(h.completedAt))
                            PropsRow("Title:", h.title)
                            PropsRow("URI:", h.uri.take(50) + "...")
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Win95Button(onClick = onClose, modifier = Modifier.width(80.dp).height(24.dp)) {
                    Text("OK", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PropsHeaderWin95(icon: String, title: String, sub: String) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(Win95Colors.FaceLight)
                .win95Border(raised = true),
            contentAlignment = Alignment.Center
        ) {
            Text(icon, fontSize = 28.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Win95Text(title, bold = true, fontSize = 12, maxLines = 3)
            if (sub.isNotBlank()) {
                Win95Text(sub, fontSize = 10, color = Win95Colors.TextDim, maxLines = 2)
            }
        }
    }
    HorizontalDividerWin95()
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun PropsRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Win95Text(label, fontSize = 10, color = Win95Colors.TextDim, modifier = Modifier.width(80.dp))
        Spacer(Modifier.width(4.dp))
        Win95Text(value, fontSize = 10, maxLines = 2, modifier = Modifier.weight(1f))
    }
}
