package com.garickbox.jecwebgo.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.garickbox.jecwebgo.ui.common.win95.Win95ContextMenu
import com.garickbox.jecwebgo.ui.common.win95.Win95ContextMenuItem
import com.garickbox.jecwebgo.ui.common.win95.Win95SubTab
import com.garickbox.jecwebgo.ui.common.win95.Win95TabsStrip
import com.garickbox.jecwebgo.ui.common.win95.Win95TitleBar
import com.garickbox.jecwebgo.ui.common.win95.openDownloadsFolder
import com.garickbox.jecwebgo.ui.common.win95.win95Bevel
import com.garickbox.jecwebgo.ui.theme.Win95Colors

data class CtxMenuState(
    val anchor: IntOffset,
    val items: List<Win95ContextMenuItem>
)

@Composable
fun DownloadScreenWin95(
    vm: DownloadViewModel = viewModel(),
    onNavigate: (String) -> Unit = {},
    bottomBarHeight: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp(0f)
) {
    val state by vm.state.collectAsState()
    val ctx = LocalContext.current
    var helpDialog by remember { mutableStateOf(false) }
    var currentTab by remember { mutableStateOf("downloads") }
    var ctxMenu by remember { mutableStateOf<CtxMenuState?>(null) }
    val scope = rememberCoroutineScope()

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
            val activePct = state.active?.let { (it.progress * 100).toInt() }
            Win95TitleBar(
                title = if (activePct != null) "Загрузки [$activePct%] — JecWeb" else "Загрузки — JecWeb",
                icon = "📥"
            )

            Win95MenuBar(
                state = state,
                onOpenFolder = { openDownloadsFolder(ctx) },
                onSettings = { onNavigate("settings") },
                onRefresh = { vm.rescanHistory(ctx) },
                onPauseAll = { vm.pauseAll() },
                onResumeAll = { vm.resumeAll() },
                onSelectAll = { vm.selectAll() },
                onClearSelection = { vm.clearSelection() },
                onClearCompleted = { vm.clearHistory(ctx) },
                onExpandAll = { vm.expandAllFolders() },
                onCollapseAll = { vm.collapseAllFolders() },
                onSort = { vm.onSort(it) },
                onAbout = { onNavigate("about") },
                onHelp = { helpDialog = true }
            )

            Win95TabsStrip(
                tabs = listOf(
                    Win95SubTab("downloads", "Загрузки"),
                    Win95SubTab("history", "История"),
                    Win95SubTab("marks", "Метки")
                ),
                selectedId = currentTab,
                onSelect = { currentTab = it }
            )

            if (currentTab == "downloads") {
                Win95Toolbar(
                    search = state.search,
                    onSearchChange = { vm.onSearch(it) },
                    filter = state.filter,
                    onFilterChange = { vm.onFilter(it) }
                )
            }

            if (state.selection.isNotEmpty()) {
                Win95SelectionPanel(
                    count = state.selection.size,
                    onPause = { vm.pauseSelected() },
                    onResume = { vm.resumeSelected() },
                    onRemove = { vm.removeSelected(ctx) },
                    onClear = { vm.clearSelection() }
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (currentTab) {
                    "downloads" -> DownloadContentWin95(
                        state = state,
                        vm = vm,
                        ctx = ctx,
                        onActiveLongPress = { pos, a ->
                            ctxMenu = CtxMenuState(pos, buildActiveMenu(vm, ctx, a))
                        },
                        onGroupLongPress = { pos, g, up, down ->
                            ctxMenu = CtxMenuState(pos, buildGroupMenu(vm, ctx, g, up, down))
                        },
                        onHistoryLongPress = { pos, h ->
                            ctxMenu = CtxMenuState(pos, buildHistoryMenu(vm, ctx, h))
                        }
                    )
                    "history" -> HistoryTabWin95(
                        onLongPress = { pos, entry ->
                            ctxMenu = CtxMenuState(pos, buildPlayLogMenu(ctx, scope, entry))
                        }
                    )
                    "marks" -> MarksTabWin95(
                        onLongPress = { pos, b ->
                            ctxMenu = CtxMenuState(pos, buildBookmarkMenu(ctx, scope, b))
                        }
                    )
                    else -> DownloadContentWin95(state, vm, ctx)
                }
            }

            Win95StatusBar(
                left = "C:\\Downloads\\JecWeb\\",
                right = "${state.queueGroups.size + (if (state.active != null) 1 else 0)} в очереди · ${state.history.size} готово"
            )
        }
    }

    state.deleteDialogFor?.let { target ->
        DeleteHistoryDialogWin95(
            item = target,
            onCancel = { vm.hideDeleteDialog() },
            onRemoveFromList = { vm.removeFromList(ctx, target) },
            onDeleteFile = { vm.deleteHistoryAndFile(ctx, target) }
        )
    }
    state.propsFor?.let { target ->
        PropertiesDialogWin95(
            target = target,
            state = state,
            onClose = { vm.hideProps() }
        )
    }

    if (helpDialog) {
        HelpDialogWin95(onClose = { helpDialog = false })
    }

    ctxMenu?.let { cm ->
        Win95ContextMenu(
            items = cm.items,
            anchor = cm.anchor,
            onDismiss = { ctxMenu = null }
        )
    }
}
