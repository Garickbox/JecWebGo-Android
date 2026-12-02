package com.garickbox.jecwebgo.ui.download

import android.content.Context
import com.garickbox.jecwebgo.data.download.DownloadItem
import com.garickbox.jecwebgo.data.download.DownloadedItem
import com.garickbox.jecwebgo.data.store.Bookmark
import com.garickbox.jecwebgo.data.store.PlayLogEntry
import com.garickbox.jecwebgo.ui.common.PlayActions
import com.garickbox.jecwebgo.ui.common.win95.Win95ContextMenuItem
import com.garickbox.jecwebgo.ui.common.win95.copyMagnetToClipboard
import com.garickbox.jecwebgo.ui.common.win95.openDownloadsFolder
import com.garickbox.jecwebgo.ui.common.win95.openFile
import com.garickbox.jecwebgo.ui.common.win95.shareMagnet
import kotlinx.coroutines.CoroutineScope

internal fun buildPlayLogMenu(
    ctx: Context,
    scope: CoroutineScope,
    entry: PlayLogEntry
): List<Win95ContextMenuItem> = buildList {
    val effMagnet = entry.magnet.ifBlank {
        if (entry.hash.isNotBlank()) "magnet:?xt=urn:btih:${entry.hash}" else ""
    }
    add(Win95ContextMenuItem("▶", "Воспроизвести", disabled = effMagnet.isBlank()) {
        if (effMagnet.isNotBlank()) PlayActions.playPhone(ctx, scope, effMagnet, entry.title)
    })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("🔗", "Копировать magnet", disabled = effMagnet.isBlank()) {
        copyMagnetToClipboard(ctx, effMagnet)
    })
    add(Win95ContextMenuItem("📤", "Поделиться magnet", disabled = effMagnet.isBlank()) {
        shareMagnet(ctx, effMagnet, entry.title)
    })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("📂", "Открыть папку") {
        openDownloadsFolder(ctx)
    })
}

internal fun buildBookmarkMenu(
    ctx: Context,
    scope: CoroutineScope,
    b: Bookmark
): List<Win95ContextMenuItem> = buildList {
    add(Win95ContextMenuItem("▶", "Воспроизвести", disabled = b.magnet.isBlank()) {
        if (b.magnet.isNotBlank()) PlayActions.playPhone(ctx, scope, b.magnet, b.title)
    })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("🔗", "Копировать magnet", disabled = b.magnet.isBlank()) {
        copyMagnetToClipboard(ctx, b.magnet)
    })
    add(Win95ContextMenuItem("📤", "Поделиться magnet", disabled = b.magnet.isBlank()) {
        shareMagnet(ctx, b.magnet, b.title)
    })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("📂", "Открыть папку") {
        openDownloadsFolder(ctx)
    })
}

internal fun buildActiveMenu(
    vm: DownloadViewModel,
    ctx: Context,
    a: DownloadItem
): List<Win95ContextMenuItem> = buildList {
    val isPaused = a.status == DownloadItem.Status.PAUSED
    if (isPaused) {
        add(Win95ContextMenuItem("\u25B6", "Возобновить") { vm.resumeActive() })
    } else {
        add(Win95ContextMenuItem("\u23F8", "Пауза") { vm.pauseActive() })
    }
    add(Win95ContextMenuItem("\u23F9", "Стоп") { vm.stopActive() })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("\u25B6", "Смотреть (стрим)") { vm.watchActive(ctx) })
    add(Win95ContextMenuItem.sep())
    val magnet = a.request.magnet
    add(Win95ContextMenuItem("\uD83D\uDD17", "Копировать magnet", disabled = magnet.isBlank()) {
        copyMagnetToClipboard(ctx, magnet)
    })
    add(Win95ContextMenuItem("\uD83D\uDCE4", "Поделиться magnet", disabled = magnet.isBlank()) {
        shareMagnet(ctx, magnet, a.request.title)
    })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("\uD83D\uDCCB", "Свойства") {
        vm.showProps(DownloadUiState.PropsTarget("active", a.id, a.request.title))
    })
}

internal fun buildGroupMenu(
    vm: DownloadViewModel,
    ctx: Context,
    group: QueueGroup,
    canMoveUp: Boolean,
    canMoveDown: Boolean
): List<Win95ContextMenuItem> = buildList {
    val first = group.items.firstOrNull()
    val magnet = first?.request?.magnet ?: ""
    if (group.isPaused) {
        add(Win95ContextMenuItem("\u25B6", "Возобновить") { vm.resumeGroup(group.key) })
    } else {
        add(Win95ContextMenuItem("\u23F8", "Пауза") { vm.pauseGroup(group.key) })
    }
    add(Win95ContextMenuItem.sep())
    if (group.isFolder) {
        add(Win95ContextMenuItem("\uD83D\uDCC2", "Развернуть / Свернуть") { vm.toggleFolder(group.key) })
        add(Win95ContextMenuItem.sep())
    }
    add(Win95ContextMenuItem("\uD83D\uDD17", "Копировать magnet", disabled = magnet.isBlank()) {
        copyMagnetToClipboard(ctx, magnet)
    })
    add(Win95ContextMenuItem("\uD83D\uDCE4", "Поделиться magnet", disabled = magnet.isBlank()) {
        shareMagnet(ctx, magnet, group.title)
    })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("\u2191", "Вверх", disabled = !canMoveUp) { vm.moveGroupUp(group.key) })
    add(Win95ContextMenuItem("\u2193", "Вниз", disabled = !canMoveDown) { vm.moveGroupDown(group.key) })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("\uD83D\uDCCB", "Свойства") {
        vm.showProps(DownloadUiState.PropsTarget("group", group.key, group.title))
    })
    add(Win95ContextMenuItem("\uD83D\uDDD1", "Удалить из очереди", danger = true) {
        vm.removeGroup(group.key)
    })
}

internal fun buildHistoryMenu(
    vm: DownloadViewModel,
    ctx: Context,
    h: DownloadedItem
): List<Win95ContextMenuItem> = buildList {
    add(Win95ContextMenuItem("\u25B6", "Воспроизвести", disabled = !h.fileExists) { vm.openItem(ctx, h) })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("\uD83D\uDCC2", "Открыть папку") { openDownloadsFolder(ctx) })
    add(Win95ContextMenuItem("\uD83D\uDCC4", "Открыть файл", disabled = !h.fileExists) { openFile(ctx, h.uri) })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("\uD83D\uDD17", "Копировать magnet", disabled = h.magnet.isBlank()) {
        copyMagnetToClipboard(ctx, h.magnet)
    })
    add(Win95ContextMenuItem("\uD83D\uDCE4", "Поделиться magnet", disabled = h.magnet.isBlank()) {
        shareMagnet(ctx, h.magnet, h.title)
    })
    add(Win95ContextMenuItem.sep())
    add(Win95ContextMenuItem("\uD83D\uDCCB", "Свойства") {
        vm.showProps(DownloadUiState.PropsTarget("history", h.id, h.fileName))
    })
    add(Win95ContextMenuItem("\uD83D\uDDD1", "Убрать из истории") { vm.removeFromList(ctx, h) })
    add(Win95ContextMenuItem("\uD83D\uDDD1", "Удалить файл", danger = true) { vm.showDeleteDialog(h) })
}
