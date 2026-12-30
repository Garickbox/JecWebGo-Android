package com.garickbox.jecwebgo

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.garickbox.jecwebgo.data.store.SettingsStore
import com.garickbox.jecwebgo.service.TorrServerService
import com.garickbox.jecwebgo.ui.about.AboutScreen
import com.garickbox.jecwebgo.ui.download.DownloadScreenWin95
import com.garickbox.jecwebgo.ui.download.DownloadViewModel
import com.garickbox.jecwebgo.ui.common.TvNavItem
import com.garickbox.jecwebgo.ui.common.TvSupport
import com.garickbox.jecwebgo.ui.common.TvTopBar
import com.garickbox.jecwebgo.ui.common.win95.Win95BottomBar
import com.garickbox.jecwebgo.ui.common.win95.Win95Tab
import com.garickbox.jecwebgo.ui.handoff.HandoffDialog
import com.garickbox.jecwebgo.ui.home.HomeScreen
import com.garickbox.jecwebgo.ui.home.HomeViewModel
import com.garickbox.jecwebgo.ui.player.PendingPlayer
import com.garickbox.jecwebgo.ui.player.ErrorView
import com.garickbox.jecwebgo.ui.player.LoadingView
import com.garickbox.jecwebgo.ui.player.PlayerScreen
import com.garickbox.jecwebgo.ui.search.SearchScreen
import com.garickbox.jecwebgo.ui.search.SearchViewModel
import com.garickbox.jecwebgo.ui.settings.SettingsScreen
import com.garickbox.jecwebgo.ui.status.StatusBar
import com.garickbox.jecwebgo.ui.theme.JecWebTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.garickbox.jecwebgo.data.network.TmdbCache
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.sp

data class Tab(val route: String, val label: String, val icon: ImageVector)
val tabs = listOf(
    Tab("home", "Главная", Icons.Filled.Home),
    Tab("search", "Поиск", Icons.Filled.Search),
    Tab("downloads", "Загрузки", Icons.Filled.Download)
)

private val moreRoutes = setOf("settings", "about")

object MainState {
    @Volatile var currentRoute: String = "home"
}

class MainActivity : ComponentActivity() {
    private var handoffMagnet by mutableStateOf<String?>(null)
    private var handoffTorrent by mutableStateOf<ByteArray?>(null)
    private var handoffTitle by mutableStateOf("")

    private var wasInPip = false
    private val pipReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action == "com.garickbox.jecwebgo.PIP_TOGGLE") {
                com.garickbox.jecwebgo.ui.player.PipState.command.value = "toggle"
            }
        }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        try {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val wic = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            wic.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            wic.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } catch (_: Exception) {}
        // On TV hardware defer the heavyweight TorrServer (+cast HTTP server)
        // past the UI's first seconds: cold start competes with the poster
        // wall for CPU/RAM. Playback paths start it on demand anyway.
        if (com.garickbox.jecwebgo.ui.common.TvSupport.isTvHardware(this)) {
            window.decorView.postDelayed({
                runCatching { TorrServerService.start(this) }
            }, 8_000L)
        } else {
            TorrServerService.start(this)
        }
        com.garickbox.jecwebgo.data.download.DownloadRepository.init(this)
        handleIntent(intent)
        requestRuntimePermissions()
        setupPip()
        try {
            val pipFilter = android.content.IntentFilter("com.garickbox.jecwebgo.PIP_TOGGLE")
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                registerReceiver(pipReceiver, pipFilter, android.content.Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(pipReceiver, pipFilter)
            }
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "pip receiver fail: ${e.message}")
        }
        // Warmup: фоновая загрузка tmdb_movies.json (~52 MB) только на устройствах с достаточной RAM
        // (на 32-bit Android TV с 1 ГБ RAM парсинг 52 МБ JSON при старте вызывает фризы главной ленты).
        if (!TvSupport.isTvHardware(this) && !TvSupport.isLowRam(this)) {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    kotlinx.coroutines.delay(10_000L)
                    val t0 = System.currentTimeMillis()
                    val data = TmdbCache.load(applicationContext)
                    val ms = System.currentTimeMillis() - t0
                    android.util.Log.d("JecWeb", "warmup: ${data?.movies?.size ?: 0} movies, ${data?.top_actors?.size ?: 0} actors in ${ms}ms")
                    if (com.garickbox.jecwebgo.data.network.TmdbRepository.shouldAutoRefresh(applicationContext, data)) {
                        com.garickbox.jecwebgo.data.network.TmdbRepository.refresh(applicationContext)
                    }
                } catch (e: Exception) {
                    android.util.Log.e("JecWeb", "warmup fail: ${e.message}")
                }
            }
        }
        setContent {
            JecWebTheme {
                HandoffDialog(
                    magnet = handoffMagnet,
                    torrentBytes = handoffTorrent,
                    title = handoffTitle,
                    onDismiss = { handoffMagnet = null; handoffTorrent = null; handoffTitle = "" }
                )
                if (needBatteryOptRequest) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { needBatteryOptRequest = false },
                        title = { androidx.compose.material3.Text("⚡ Разрешение энергосбережения") },
                        text = { androidx.compose.material3.Text(
                            "На MIUI/POCO система может убивать TorrServer в фоне через 1-2 минуты. " +
                            "Чтобы Play и Download работали стабильно — отключите оптимизацию батареи для JecWeb Go."
                        ) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                needBatteryOptRequest = false
                                try {
                                    val i = android.content.Intent(
                                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        android.net.Uri.parse("package:$packageName")
                                    )
                                    startActivity(i)
                                } catch (_: Exception) {
                                    try {
                                        startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                    } catch (_: Exception) {}
                                }
                            }) { androidx.compose.material3.Text("Открыть настройки") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { needBatteryOptRequest = false }) {
                                androidx.compose.material3.Text("Позже")
                            }
                        }
                    )
                }
                if (needAdminRequest) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { needAdminRequest = false },
                        title = { androidx.compose.material3.Text("🔐 Управление экраном") },
                        text = { androidx.compose.material3.Text(
                            "Разрешите JecWeb Go управление экраном для:\n" +
                            "• Полной блокировки касаний (System Lock)\n" +
                            "• Мгновенного гашения экрана по таймеру сна\n\n" +
                            "Разрешение запрашивается один раз. Отозвать можно в Настройки → Безопасность → Администрирование."
                        ) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                needAdminRequest = false
                                try {
                                    val i = android.content.Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                                    i.putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                                        com.garickbox.jecwebgo.admin.AdminReceiver.componentName(this@MainActivity))
                                    i.putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                        "System Lock + блокировка экрана по таймеру")
                                    startActivity(i)
                                } catch (_: Exception) {}
                            }) { androidx.compose.material3.Text("Активировать") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { needAdminRequest = false }) {
                                androidx.compose.material3.Text("Позже")
                            }
                        }
                    )
                }
                if (needAllFilesRequest) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { needAllFilesRequest = false },
                        title = { androidx.compose.material3.Text("📂 Доступ ко всем файлам") },
                        text = { androidx.compose.material3.Text(
                            "Чтобы видеть в Скачано все файлы папки Download/JecWeb (включая подпапки и файлы из других приложений), " +
                            "разрешите JecWeb Go доступ ко всем файлам.\n\n" +
                            "Настройки → Специальный доступ → Управление всеми файлами → JecWeb Go → Разрешить."
                        ) },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                needAllFilesRequest = false
                                try {
                                    val i = android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                        android.net.Uri.parse("package:$packageName")
                                    )
                                    startActivity(i)
                                } catch (_: Exception) {
                                    try { startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } catch (_: Exception) {}
                                }
                            }) { androidx.compose.material3.Text("Открыть настройки") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { needAllFilesRequest = false }) {
                                androidx.compose.material3.Text("Позже")
                            }
                        }
                    )
                }
                val nav = rememberNavController()
                // Выбор серии при нескольких видеофайлах (Play -> список с папками сезонов)
                com.garickbox.jecwebgo.ui.home.SeriesPickerHost(
                    onDismissBack = {
                        if (nav.currentDestination?.route == "player") {
                            try { nav.popBackStack() } catch (_: Exception) {}
                        }
                    }
                )
                val pagerState = rememberPagerState(pageCount = { tabs.size })
                var tvPageIdx by remember { mutableIntStateOf(0) }
                val homeVm: HomeViewModel = viewModel()
                val searchVm: SearchViewModel = viewModel()
                val dlVm: DownloadViewModel = viewModel()
                val scope = rememberCoroutineScope()
                var searchResetKey by remember { mutableIntStateOf(0) }
                var appSettings by remember { mutableStateOf(SettingsStore.load(this@MainActivity)) }
                val isTvUi = remember(appSettings.tv_ui_mode) {
                    TvSupport.isTvUi(this@MainActivity, appSettings)
                }
                // Lite rendering by default on TV UI: most TVs are weak ARM
                // boxes where scale animations / full-size decodes stutter
                // even with >1GB RAM. Setting can still force it anywhere.
                val tvLite = appSettings.tv_lite_mode || isTvUi || TvSupport.isLowRam(this@MainActivity)
                val playerRequest by PendingPlayer.data.collectAsState()
                LaunchedEffect(pendingTabFromIntent) {
                    pendingTabFromIntent?.let { t ->
                        val idx = tabs.indexOfFirst { it.route == t }
                        if (idx >= 0) {
                            tvPageIdx = idx
                            if (!isTvUi) pagerState.animateScrollToPage(idx)
                        }
                        pendingTabFromIntent = null
                    }
                }
                LaunchedEffect(playerRequest?.loadingNonce) {
                    val pr = playerRequest
                    if (pr != null && pr.title.isNotBlank()
                        && nav.graph != null
                        && nav.currentDestination?.route != "player") {
                        try {
                            nav.navigate("player") { launchSingleTop = true }
                        } catch (e: Exception) {
                            android.util.Log.e("JecWeb", "nav.navigate(player) fail: ${e.message}")
                        }
                    }
                }
                val entry by nav.currentBackStackEntryAsState()
                val subRoute = entry?.destination?.route
                val inSubroute = subRoute != null && subRoute != "empty"
                val activePage = if (isTvUi) tvPageIdx else pagerState.currentPage
                val pagerRoute = tabs.getOrNull(activePage)?.route ?: "home"
                val current = if (inSubroute) (subRoute ?: "home") else pagerRoute
                val selectedTab = when {
                    !inSubroute -> pagerRoute
                    subRoute == "player" -> pagerRoute
                    subRoute in moreRoutes -> "downloads"
                    else -> subRoute ?: pagerRoute
                }
                var pendingSearch by remember { mutableStateOf<String?>(null) }
                var homeDetailOpen by remember { mutableStateOf(false) }
                var tvRefreshNonce by remember { mutableIntStateOf(0) }

                BackHandler(enabled = isTvUi && !inSubroute && tvPageIdx != 0) {
                    tvPageIdx = 0
                }

                LaunchedEffect(subRoute, activePage) {
                    updatePipForRoute(subRoute ?: "empty")
                    try {
                        val wic = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                        wic.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                        wic.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    } catch (_: Exception) {}
                    if (!isTvUi && subRoute != "player") {
                        layoutReloadKey.intValue++
                        kotlinx.coroutines.delay(150)
                        layoutReloadKey.intValue++
                    }
                }
                // Бар прячем на плеере ВСЕГДА (пауза/буферизация — не повод его показывать),
                // на модалке деталей и на время запуска плеера с карточки.
                val hideNavBar = subRoute == "player" || homeDetailOpen || playerRequest?.loading == true
                // Иконка кнопки в PiP-окошке следует за состоянием игры
                LaunchedEffect(playerRequest?.isPlaying, com.garickbox.jecwebgo.ui.player.PipState.isInPip.value) {
                    if (com.garickbox.jecwebgo.ui.player.PipState.isInPip.value) {
                        this@MainActivity.refreshPipParams(playerRequest?.isPlaying == true)
                    }
                }
                val overscanPad = if (isTvUi && subRoute != "player") {
                    TvSupport.overscanPaddingDp(appSettings.tv_overscan_pct)
                } else 0.dp
                val tvNavItems = remember {
                    listOf(
                        TvNavItem("home", "Главная", Icons.Filled.Home),
                        TvNavItem("search", "Поиск", Icons.Filled.Search),
                        TvNavItem("downloads", "Загрузки", Icons.Filled.Download)
                    )
                }
                LaunchedEffect(isTvUi) {
                    if (isTvUi && tvPageIdx !in 0..2) tvPageIdx = 0
                }
                val selectedTvRoute = if (inSubroute && subRoute != "player") (subRoute ?: pagerRoute) else pagerRoute
                val effectiveBottomBarHeight = if (isTvUi) 0.dp else 56.dp

                val tvContentFocusRequester = remember { FocusRequester() }
                var tvHomeInitialFocused by remember { mutableStateOf(false) }
                val focusManager = LocalFocusManager.current
                val jumpToTvContent: () -> Boolean = {
                    val requested = if (tvPageIdx != 2) {
                        runCatching {
                            tvContentFocusRequester.requestFocus()
                            true
                        }.getOrDefault(false)
                    } else false
                    if (requested) true else focusManager.moveFocus(FocusDirection.Down)
                }

                Box(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (isTvUi && subRoute != "player") {
                                Modifier.background(Color(0xFF07080D)).padding(overscanPad)
                            } else Modifier
                        )
                ) {
                    Box(Modifier.fillMaxSize()) {
                        if (isTvUi) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .focusProperties { canFocus = !inSubroute }
                            ) {
                                when (tvPageIdx) {
                                    0 -> HomeScreen(
                                        onOpenSearch = { q ->
                                            pendingSearch = q
                                            tvPageIdx = 1
                                        },
                                        tvRefreshNonce = tvRefreshNonce,
                                        isTv = true,
                                        isLowRam = tvLite,
                                        contentFocusRequester = tvContentFocusRequester,
                                        autoFocusOnMount = !tvHomeInitialFocused,
                                        onInitialAutoFocused = { tvHomeInitialFocused = true },
                                        vm = homeVm,
                                        onDetailOpenChange = { homeDetailOpen = it }
                                    )
                                    1 -> SearchScreen(
                                        pendingQuery = pendingSearch,
                                        onQueryConsumed = { pendingSearch = null },
                                        resetKey = searchResetKey,
                                        isTv = true,
                                        isLowRam = tvLite,
                                        contentFocusRequester = tvContentFocusRequester,
                                        vm = searchVm
                                    )
                                    2 -> DownloadScreenWin95(
                                        vm = dlVm,
                                        onNavigate = { route -> nav.navigate(route) { launchSingleTop = true } },
                                        bottomBarHeight = 0.dp
                                    )
                                    else -> HomeScreen(
                                        onOpenSearch = { q ->
                                            pendingSearch = q
                                            tvPageIdx = 1
                                        },
                                        tvRefreshNonce = tvRefreshNonce,
                                        isTv = true,
                                        isLowRam = tvLite,
                                        contentFocusRequester = tvContentFocusRequester,
                                        autoFocusOnMount = !tvHomeInitialFocused,
                                        onInitialAutoFocused = { tvHomeInitialFocused = true },
                                        vm = homeVm,
                                        onDetailOpenChange = { homeDetailOpen = it }
                                    )
                                }
                            }
                        } else {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .focusProperties { canFocus = !inSubroute },
                                beyondViewportPageCount = 1,
                                userScrollEnabled = !(subRoute == "player"
                                    && (playerRequest?.loading == true || playerRequest?.isPlaying == true))
                            ) { page ->
                                when (page) {
                                    0 -> HomeScreen(
                                        onOpenSearch = { q ->
                                            pendingSearch = q
                                            scope.launch { pagerState.animateScrollToPage(1) }
                                        },
                                        tvRefreshNonce = tvRefreshNonce,
                                        isTv = false,
                                        isLowRam = tvLite,
                                        vm = homeVm,
                                        onDetailOpenChange = { homeDetailOpen = it }
                                    )
                                    1 -> SearchScreen(
                                        pendingQuery = pendingSearch,
                                        onQueryConsumed = { pendingSearch = null },
                                        resetKey = searchResetKey,
                                        isTv = false,
                                        isLowRam = tvLite,
                                        vm = searchVm
                                    )
                                    2 -> DownloadScreenWin95(
                                        vm = dlVm,
                                        onNavigate = { route -> nav.navigate(route) { launchSingleTop = true } },
                                        bottomBarHeight = effectiveBottomBarHeight
                                    )
                                }
                            }
                            androidx.compose.runtime.key(layoutReloadKey.intValue) {
                                val showStatusBar = !inSubroute && pagerState.currentPage == 0
                                if (showStatusBar) {
                                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 8.dp)) {
                                        StatusBar(
                                            showTvRefresh = false,
                                            onTvRefresh = { tvRefreshNonce++ }
                                        )
                                    }
                                }
                            }
                        }
                        NavHost(
                            nav, "empty", Modifier.fillMaxSize(),
                            enterTransition = { fadeIn(tween(200)) },
                            exitTransition = { fadeOut(tween(160)) },
                            popEnterTransition = { fadeIn(tween(200)) },
                            popExitTransition = { fadeOut(tween(160)) }
                        ) {
                            composable("empty") {}
                            composable("settings") {
                                SettingsScreen(
                                    onBack = {
                                        if (!nav.popBackStack()) nav.navigate("empty") { launchSingleTop = true }
                                    },
                                    onSettingsChanged = { appSettings = SettingsStore.load(this@MainActivity) },
                                    bottomBarHeight = effectiveBottomBarHeight,
                                    isTv = isTvUi
                                )
                            }
                            composable("about") {
                                AboutScreen(
                                    onBack = {
                                        if (!nav.popBackStack()) nav.navigate("empty") { launchSingleTop = true }
                                    },
                                    bottomBarHeight = effectiveBottomBarHeight,
                                    isTv = isTvUi
                                )
                            }
                            composable("player") {
                                val pr = playerRequest
                                if (pr == null) {
                                    LaunchedEffect(Unit) {
                                        if (!nav.popBackStack()) nav.navigate("empty") { launchSingleTop = true }
                                    }
                                } else if (pr.loading) {
                                    LoadingView(
                                        title = pr.title,
                                        description = pr.description,
                                        poster = pr.poster,
                                        status = pr.status,
                                        loadingNonce = pr.loadingNonce,
                                        onCancel = {
                                            PendingPlayer.consume()
                                            if (!nav.popBackStack()) nav.navigate("empty") { launchSingleTop = true }
                                        }
                                    )
                                } else if (pr.error != null) {
                                    ErrorView(
                                        title = pr.title,
                                        message = pr.error ?: "Ошибка",
                                        onRetry = null,
                                        onBack = {
                                            PendingPlayer.consume()
                                            if (!nav.popBackStack()) nav.navigate("empty") { launchSingleTop = true }
                                        }
                                    )
                                } else {
                                    PlayerScreen(
                                        url = pr.url,
                                        title = pr.title,
                                        hash = pr.hash,
                                        currentIndex = pr.currentIndex,
                                        fileName = pr.fileName,
                                        poster = pr.poster,
                                        description = pr.description,
                                        localKey = pr.localKey,
                                        magnet = pr.magnet,
                                        onBack = {
                                            PendingPlayer.consume()
                                            // Стек пуст (плеер был корнем) — назад в приложение, не в лаунчер
                                            if (!nav.popBackStack()) nav.navigate("empty") { launchSingleTop = true }
                                        }
                                    )
                                }
                            }
                        }
                        // Нижняя панель только для телефонного UI (на TV сверху работает TvTopBar).
                        androidx.compose.runtime.key(layoutReloadKey.intValue) {
                        if (!isTvUi && !hideNavBar) {
                            Box(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                            ) {
                                // Единый мягкий бар для всех вкладок (Win95-бар убран в пользу консистентности)
                                    Box(
                                        Modifier
                                            .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                            .background(Color.Black.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().height(56.dp),
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            tabs.forEachIndexed { idx, t ->
                                                val isSel = selectedTab == t.route
                                                val col = if (isSel) MaterialTheme.colorScheme.primary
                                                          else Color.White.copy(alpha = 0.6f)
                                                Column(
                                                    Modifier
                                                        .weight(1f)
                                                        .clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null
                                                        ) {
                                                            if (t.route == "search") searchResetKey++
                                                            if (inSubroute) nav.popBackStack("empty", inclusive = false)
                                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                                        }
                                                        .padding(vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Icon(t.icon, contentDescription = t.label,
                                                        modifier = Modifier.size(22.dp), tint = col)
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(t.label, fontSize = 10.sp,
                                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = col)
                                                }
                                            }
                                        }
                                    }
                            }
                        }
                        }  // key(layoutReloadKey) NavBar
                    }
                    if (isTvUi && !inSubroute && !hideNavBar) {
                        TvTopBar(
                            items = tvNavItems,
                            selectedId = selectedTvRoute,
                            onSelect = { item ->
                                if (item.id in setOf("settings", "about")) {
                                    nav.navigate(item.id) { launchSingleTop = true }
                                } else {
                                    val idx = tabs.indexOfFirst { it.route == item.id }
                                    if (idx >= 0) {
                                        if (tvPageIdx == idx) {
                                            if (item.id == "search") searchResetKey++
                                            jumpToTvContent()
                                        } else {
                                            tvPageIdx = idx
                                        }
                                    }
                                }
                            },
                            onRefresh = {
                                tvPageIdx = 0
                                tvRefreshNonce++
                            },
                            onOpenSettings = {
                                nav.navigate("settings") { launchSingleTop = true }
                            },
                            settingsSelected = selectedTvRoute == "settings",
                            onMoveDown = jumpToTvContent,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }
                }
            }
        }
    }

    private var needBatteryOptRequest by mutableStateOf(false)
    private var pendingTabFromIntent by mutableStateOf<String?>(null)

    private var needAdminRequest by mutableStateOf(false)
    private var needAllFilesRequest by mutableStateOf(false)

    private fun requestRuntimePermissions() {
        val isTv = TvSupport.isTvHardware(this)
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 100)
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            if (!isTv && !android.os.Environment.isExternalStorageManager()) {
                needAllFilesRequest = true
            }
        } else {
            if (checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE), 101)
            }
        }
        if (!isTv) {
            try {
                val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    needBatteryOptRequest = true
                }
            } catch (_: Exception) {}
            if (com.garickbox.jecwebgo.admin.AdminReceiver.isActive(this)) {
                com.garickbox.jecwebgo.admin.AdminReceiver.applyWhitelist(this)
            } else {
                needAdminRequest = true
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (needAllFilesRequest && android.os.Build.VERSION.SDK_INT >= 30) {
            if (android.os.Environment.isExternalStorageManager()) {
                needAllFilesRequest = false
                android.util.Log.d("JecWeb", "MANAGE_EXTERNAL_STORAGE granted — rescan")
                // Разрешение дано — пересканировать папку
                com.garickbox.jecwebgo.data.download.DownloadRepository.rescanHistory(this)
            }
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(pipReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun buildPipParams(playing: Boolean): android.app.PictureInPictureParams {
        val builder = android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational(16, 9))
        try {
            // Кнопка паузы/игры в PiP-окошке (RemoteAction -> broadcast -> PipState.command)
            val intent = android.content.Intent("com.garickbox.jecwebgo.PIP_TOGGLE").setPackage(packageName)
            val pi = android.app.PendingIntent.getBroadcast(
                this, 1001, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            val iconRes = if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            val action = android.app.RemoteAction(
                android.graphics.drawable.Icon.createWithResource(this, iconRes),
                if (playing) "Пауза" else "Играть",
                if (playing) "Пауза" else "Играть",
                pi
            )
            builder.setActions(listOf(action))
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "pip actions fail: ${e.message}")
        }
        return builder.build()
    }

    private fun refreshPipParams(playing: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try { setPictureInPictureParams(buildPipParams(playing)) } catch (_: Exception) {}
        }
    }

    private fun setupPip() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                // НЕ ставим setAutoEnterEnabled вообще — default = false.
                // PiP только явно через enterPictureInPictureMode() в onUserLeaveHint.
                setPictureInPictureParams(buildPipParams(playing = false))
                android.util.Log.d("JecWeb", "PiP configured: default autoEnter=false")
            } catch (e: Exception) {
                android.util.Log.e("JecWeb", "setupPip fail: ${e.message}")
            }
        }
    }

    fun updatePipForRoute(route: String) {
        // ТОЛЬКО запоминаем route. autoEnterEnabled НИКОГДА не ставим true —
        // иначе система автоматически входит в PiP на любом уходе (баг CP10.121).
        // Явный вход в PiP — только в onUserLeaveHint при route=="player".
        val prev = MainState.currentRoute
        MainState.currentRoute = route
        if (prev != route) {
            android.util.Log.d("JecWeb", "PiP route: $prev -> $route")
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // PiP ТОЛЬКО если VLC реально ИГРАЕТ (isPlaying=true, не paused)
        val pr = PendingPlayer.data.value
        val vlcPlaying = pr != null && pr.isPlaying
        if (!vlcPlaying) {
            android.util.Log.d("JecWeb", "onUserLeaveHint: NO PiP (isPlaying=${pr?.isPlaying} loading=${pr?.loading})")
            return
        }
        if (android.os.Build.VERSION.SDK_INT < 26) return
        try {
            val ok = enterPictureInPictureMode(buildPipParams(playing = true))
            android.util.Log.d("JecWeb", "enterPip explicit: VLC playing, ok=$ok")
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "enterPip fail: ${e.message}")
        }
    }

    // Compose-state: при rotate Compose пересоздаёт StatusBar/NavBar с новыми insets
    private val layoutReloadKey = androidx.compose.runtime.mutableIntStateOf(0)

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        android.util.Log.d("JecWeb", "onConfigurationChanged: orientation=${newConfig.orientation} screenW=${newConfig.screenWidthDp}dp")
        // Инкремент reloadKey → Compose пересоздаст StatusBar/NavBar с новыми insets
        layoutReloadKey.intValue++
        // hide через 300ms — Compose layout успеет пересчитать insets
        window.decorView.postDelayed({
            try {
                val wic = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                wic.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                wic.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                // Ещё инкремент — insets гарантированно обновились
                layoutReloadKey.intValue++
                android.util.Log.d("JecWeb", "onConfigChanged: bars re-hidden, reloadKey=${layoutReloadKey.intValue}")
            } catch (e: Exception) {
                android.util.Log.e("JecWeb", "onConfigChanged hide fail: ${e.message}")
            }
        }, 300)
    }

    override fun onPictureInPictureModeChanged(isInPip: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPip, newConfig)
        com.garickbox.jecwebgo.ui.player.PipState.isInPip.value = isInPip
        if (isInPip) {
            wasInPip = true
        } else if (wasInPip) {
            // Выход из PiP: разворот в фулскрин (RESUMED) или закрытие окна (STOPPED)?
            // Порядок колбэков зависит от прошивки (MIUI может сначала onStop, где isInPip
            // ещё true) — проверяем состояние жизненного цикла с задержкой: развёрнутая
            // активити за это время успеет подняться, закрытая останется остановленной.
            window.decorView.postDelayed({
                val st = lifecycle.currentState
                android.util.Log.d("JecWeb", "PiP exit check: state=$st wasInPip=$wasInPip")
                if (wasInPip && !com.garickbox.jecwebgo.ui.player.PipState.isInPip.value &&
                    !st.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    handlePipClosed()
                }
            }, 600)
        }
        android.util.Log.d("JecWeb", "PiP mode=$isInPip")
    }

    private fun handlePipClosed() {
        if (!wasInPip) return
        wasInPip = false
        val stopper = com.garickbox.jecwebgo.ui.player.PipState.playerStopper
        android.util.Log.d("JecWeb", "PiP closed -> stopper=${stopper != null}")
        // Прямой стоп: Compose-эффект на command при остановленной активити
        // выполнится только при возврате — звук/видео в фоне недопустимы.
        stopper?.invoke()
        com.garickbox.jecwebgo.ui.player.PipState.command.value = "stop"
    }

    override fun onStop() {
        super.onStop()
        // Закрыли PiP-окошко (X): активность остановлена — стопим плеер, иначе звук
        // продолжит играть в фоне. (Home из PiP: isInPip ещё true — не трогаем.
        // Если прошивка сначала шлёт onStop, а потом modeChanged(false) — ветка
        // пропустит, но сработает отложенная проверка в onPictureInPictureModeChanged.)
        if (wasInPip && !com.garickbox.jecwebgo.ui.player.PipState.isInPip.value) {
            handlePipClosed()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            try {
                val wic = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                wic.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                wic.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } catch (_: Exception) {}
            // updatePipForRoute УБРАН: был источник PiP на всех окнах
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun getDisplayName(uri: android.net.Uri): String? {
        return try {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        } catch (e: Exception) {
            android.util.Log.e("JecWeb", "getDisplayName fail: ${e.message}")
            null
        }
    }

    private fun handleIntent(intent: Intent?) {
        val openTab = intent?.getStringExtra("open_tab")
        if (openTab != null) {
            pendingTabFromIntent = openTab
            intent.removeExtra("open_tab")
        }
        val data = intent?.data ?: return
        val scheme = data.scheme ?: return
        if (scheme == "magnet") {
            val dn = data.getQueryParameter("dn") ?: "Magnet"
            handoffMagnet = data.toString()
            handoffTorrent = null
            handoffTitle = dn
            return
        }
        if ((scheme == "content" || scheme == "file") && intent.type == "application/x-bittorrent") {
            try {
                val bytes = contentResolver.openInputStream(data)?.use { it.readBytes() } ?: return
                handoffMagnet = null
                handoffTorrent = bytes
                handoffTitle = data.lastPathSegment?.removeSuffix(".torrent") ?: "Torrent"
            } catch (_: Exception) {}
            return
        }

        // Открытие видео извне (файловый менеджер, Telegram, браузер и т.д.)
        val mime = intent.type ?: try { contentResolver.getType(data) } catch (_: Exception) { null } ?: ""
        if ((scheme == "content" || scheme == "file") && mime.startsWith("video/")) {
            val fileName = getDisplayName(data) ?: data.lastPathSegment?.substringAfterLast("/") ?: "Video"
            try {
                if (scheme == "content") {
                    contentResolver.takePersistableUriPermission(
                        data, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    android.util.Log.d("JecWeb", "video intent: persistable OK")
                }
            } catch (e: Exception) {
                android.util.Log.d("JecWeb", "video intent: no persistable (${e.message})")
            }
            android.util.Log.d("JecWeb", "video intent: uri=$data mime=$mime name=$fileName")
            com.garickbox.jecwebgo.ui.player.PendingPlayer.openReady(
                url = data.toString(),
                title = fileName,
                hash = "",
                currentIndex = 1,
                fileName = fileName,
                localKey = data.toString()
            )
            return
        }
    }
}
