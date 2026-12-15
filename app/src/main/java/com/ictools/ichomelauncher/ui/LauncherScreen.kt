package com.ictools.ichomelauncher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ictools.ichomelauncher.ui.boot.BootIntroController
import com.ictools.ichomelauncher.ui.boot.BootIntroOverlay
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ictools.ichomelauncher.ui.theme.IhlColors
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.zIndex
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.ictools.ichomelauncher.ui.page.PageIndicator
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ictools.ichomelauncher.LauncherViewModel
import com.ictools.ichomelauncher.FavoriteScope
import com.ictools.ichomelauncher.data.Memo
import com.ictools.ichomelauncher.data.PanelIds
import com.ictools.ichomelauncher.data.Permissions
import com.ictools.ichomelauncher.gesture.backgroundGestures
import com.ictools.ichomelauncher.gesture.pinchGestures
import com.ictools.ichomelauncher.ui.calendar.CalendarPanel
import com.ictools.ichomelauncher.ui.clock.ClockPanel
import com.ictools.ichomelauncher.ui.drawer.DrawerActions
import com.ictools.ichomelauncher.ui.drawer.DrawerPanel
import com.ictools.ichomelauncher.ui.pad.PadPanel
import com.ictools.ichomelauncher.ui.pattern.PatternPanel
import com.ictools.ichomelauncher.ui.web.WebActions
import com.ictools.ichomelauncher.ui.web.WebPanel
import com.ictools.ichomelauncher.ui.video.VideoActions
import com.ictools.ichomelauncher.ui.settings.PresetActions
import com.ictools.ichomelauncher.ui.video.VideoPanel
import com.ictools.ichomelauncher.ui.sound.SoundPanel
import com.ictools.ichomelauncher.ui.help.HelpPanel
import com.ictools.ichomelauncher.ui.favorites.FavoriteActions
import com.ictools.ichomelauncher.ui.games.GamesActions
import com.ictools.ichomelauncher.ui.games.GamesPanel
import com.ictools.ichomelauncher.ui.games.GamesState
import com.ictools.ichomelauncher.ui.favorites.FavoritesPanel
import com.ictools.ichomelauncher.ui.history.HistoryActions
import com.ictools.ichomelauncher.ui.history.HistoryData
import com.ictools.ichomelauncher.ui.history.HistoryPanel
import com.ictools.ichomelauncher.ui.media.MediaActions
import com.ictools.ichomelauncher.ui.media.MediaPanel
import com.ictools.ichomelauncher.ui.media.MediaPanelState
import com.ictools.ichomelauncher.ui.memo.MemoPanel
import com.ictools.ichomelauncher.ui.motion.CompassPanel
import com.ictools.ichomelauncher.ui.widgets.WidgetPanel
import com.ictools.ichomelauncher.ui.widgets.WidgetsPanel
import com.ictools.ichomelauncher.ui.motion.DriveActions
import com.ictools.ichomelauncher.ui.motion.DrivesPanel
import com.ictools.ichomelauncher.ui.motion.HeadingPanel
import com.ictools.ichomelauncher.ui.motion.MotionActions
import com.ictools.ichomelauncher.ui.motion.SpeedPanel
import com.ictools.ichomelauncher.ui.motion.TrackPanel
import com.ictools.ichomelauncher.ui.weather.WeatherActions
import com.ictools.ichomelauncher.ui.weather.WeatherPanel
import com.ictools.ichomelauncher.ui.network.NetworkActions
import com.ictools.ichomelauncher.ui.network.NetworkPanel
import com.ictools.ichomelauncher.ui.panel.FloatingPanel
import com.ictools.ichomelauncher.ui.schedule.SchedulePanel
import com.ictools.ichomelauncher.ui.settings.SettingsActions
import com.ictools.ichomelauncher.ui.settings.PowerSaveInfo
import com.ictools.ichomelauncher.ui.settings.SettingsPanel
import com.ictools.ichomelauncher.ui.status.StatusPanel
import com.ictools.ichomelauncher.ui.terminal.TerminalPanel
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

/**
 * ランチャーのルート画面。
 * レイヤー0：システム壁紙（ウィンドウ透過で表示）／レイヤー1：スモーク／
 * レイヤー2：背景ジェスチャー／レイヤー3：フローティングパネル群
 */
@Composable
fun LauncherScreen(vm: LauncherViewModel, onOpenHomeSettings: () -> Unit) {
    val panels by vm.panels.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val memos by vm.memos.collectAsStateWithLifecycle()
    val placedWidgets by vm.widgets.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current

    // ピンチは画面全体（パネル上も含む）で検出する
    BoxWithConstraints(Modifier.fillMaxSize().pinchGestures(vm::onGesture)) {
        val screenW = maxWidth.value
        val screenH = maxHeight.value
        LaunchedEffect(screenW, screenH) { vm.onScreenSize(screenW, screenH) }

        // ステータスバー・ナビゲーションバー・カメラ穴の幅（dp）。
        // 横画面だとナビバーが左右に来るので、ダッシュボード配置でよけるために VM へ渡す（v0.11.1〜）
        val layoutDirection = LocalLayoutDirection.current
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        val insetL = bars.getLeft(density, layoutDirection) / density.density
        val insetT = bars.getTop(density) / density.density
        val insetR = bars.getRight(density, layoutDirection) / density.density
        val insetB = bars.getBottom(density) / density.density
        LaunchedEffect(insetL, insetT, insetR, insetB) { vm.onSystemInsets(insetL, insetT, insetR, insetB) }

        // ---- レイヤー1：スモーク ----
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = settings.background.smokePercent / 100f))
        )

        // ---- レイヤー2：背景ジェスチャー ----
        Box(
            Modifier
                .fillMaxSize()
                .backgroundGestures(onDown = { focusManager.clearFocus() }, onGesture = vm::onGesture)
        )

        // ---- グリッド線（スナップ中にパネルを動かしている間だけ） ----
        val dragging by vm.dragging.collectAsStateWithLifecycle()
        if (settings.snapEnabled && dragging) {
            GridLines(settings.gridSizeDp)
        }

        // ---- レイヤー3：パネル群 ----
        val focusedId = vm.focusedId(panels)
        // キーボード表示中は、フォーカス中のパネルが隠れないよう表示位置だけ一時的に持ち上げる（保存はしない）
        val imeHeightDp = WindowInsets.ime.getBottom(density) / density.density

        val animations = settings.animations
        // 枠を走る光（v0.14.0〜）：しばらく置きに 0→1 を 1 回進める。全パネルで同じ値を使い、走り出す位置だけずらす
        val sweep = remember { Animatable(-1f) }
        LaunchedEffect(settings.borderSweep, animations) {
            if (!(settings.borderSweep && animations)) {
                sweep.snapTo(-1f)
                return@LaunchedEffect
            }
            while (true) {
                delay(7000)
                sweep.snapTo(0f)
                sweep.animateTo(1f, tween(1600, easing = LinearEasing))
                sweep.snapTo(-1f)
            }
        }
        // 音楽の強さ（v0.14.0〜）。ここでは値を読まず、枠を描くときだけ読む（毎回の再構成を避ける）
        val musicLevel = vm.musicLevel.collectAsStateWithLifecycle()
        // ---- 起動アニメーション（v0.24.0〜） ----
        // 番号が変わったら、画面が前に出ている（ロック画面の裏でない）のを待ってから流す
        val intro = remember { BootIntroController() }
        val introToken by vm.bootIntro.collectAsStateWithLifecycle()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        val currentPanels by rememberUpdatedState(panels)
        LaunchedEffect(introToken) {
            if (introToken == 0) return@LaunchedEffect
            lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            intro.run(
                // 開いているパネルを上から順（同じくらいの高さなら左から）に出す
                panelOrder = {
                    currentPanels.filter { it.isOpen }
                        .sortedWith(compareBy({ Math.round(it.yDp / 40f) }, { it.xDp }))
                        .map { it.id }
                },
                onType = vm::playBootType
            )
        }

        // ---- ページ（v0.25.0〜） ----
        // ページを切り替えたら、パネルの層をその向きから少し滑らせて出す
        val pages by vm.pages.collectAsStateWithLifecycle()
        val pageShift = remember { Animatable(0f) }
        val pageAlpha = remember { Animatable(1f) }
        var lastPage by remember { mutableIntStateOf(-1) }
        LaunchedEffect(pages.current) {
            val from = lastPage
            lastPage = pages.current
            if (from < 0 || from == pages.current || !animations) return@LaunchedEffect
            val dir = if (pages.current > from) 1f else -1f
            pageShift.snapTo(dir * 40f)
            pageAlpha.snapTo(0.25f)
            launch { pageAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
            pageShift.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        }

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = pageShift.value.dp.toPx()
                    alpha = pageAlpha.value
                }
        ) {
        // 閉じたパネルも消えるアニメーションの間は描くので、全パネルを回す（v0.13.0〜）
        panels.forEach { panel ->
            key(panel.id) {
                val appear = remember { Animatable(if (panel.isOpen && !animations) 1f else 0f) }
                // 起動アニメーション中は、順番が来るまで隠しておく
                val held = intro.holds(panel.id)
                val introReveal = intro.running && !held
                LaunchedEffect(panel.isOpen, animations, held) {
                    val target = if (panel.isOpen && !held) 1f else 0f
                    when {
                        held -> appear.snapTo(0f)
                        // 起動アニメーションで出すときは、ホログラムのようにちらついてから出す
                        introReveal && panel.isOpen -> appear.animateTo(1f, keyframes {
                            durationMillis = 420
                            0.55f at 70
                            0.12f at 130
                            0.8f at 210
                            0.45f at 270
                            1f at 420
                        })
                        animations -> appear.animateTo(target, tween(if (panel.isOpen) 220 else 150, easing = FastOutSlowInEasing))
                        else -> appear.snapTo(target)
                    }
                }
                // 毎フレームの値はレイヤーでだけ読み、描くかどうかだけをここで決める
                val visible by remember { derivedStateOf { appear.value > 0f } }
                if (panel.isOpen || visible) {
                    val displayY = if (panel.id == focusedId && imeHeightDp > 0f) {
                        min(panel.yDp, max(0f, screenH - imeHeightDp - panel.heightDp))
                    } else {
                        panel.yDp
                    }
                    // メモのタイトルバーには1行目を出す
                    val memo = if (PanelIds.isMemo(panel.id)) memos[PanelIds.memoIdOf(panel.id)] else null
                    // ウィジェットのタイトルバーには名前を出す
                    val widgetLabel = if (PanelIds.isWidget(panel.id)) placedWidgets.firstOrNull { PanelIds.widgetPanelId(it.appWidgetId) == panel.id }?.label else null
                    val title = when {
                        memo != null && memo.headline.isNotEmpty() -> "Memo: ${memo.headline}"
                        widgetLabel != null -> "Widget: $widgetLabel"
                        else -> PanelIds.title(panel.id)
                    }
                    FloatingPanel(
                        title = title,
                        xDp = panel.xDp,
                        yDp = displayY,
                        widthDp = panel.widthDp,
                        heightDp = panel.heightDp,
                        focused = panel.id == focusedId,
                        positionLocked = panel.positionLocked,
                        sizeLocked = panel.sizeLocked,
                        onToggleLockPosition = { vm.toggleLockPosition(panel.id) },
                        onToggleLockSize = { vm.toggleLockSize(panel.id) },
                        onFocus = { vm.focusPanel(panel.id) },
                        onClose = { vm.closePanel(panel.id) },
                        onMove = { dx, dy -> vm.movePanelBy(panel.id, dx, dy) },
                        onResize = { dw, dh -> vm.resizePanelBy(panel.id, dw, dh) },
                        onDragEnd = vm::onDragEnd,
                        modifier = Modifier.zIndex(panel.zOrder.toFloat() + 1f),
                        appear = { appear.value },
                        animations = animations,
                        sweep = { sweep.value },
                        sweepPhase = (panel.id.hashCode() and 0xffff) / 65536f,
                        pulse = if (settings.musicPulse && panel.id == focusedId) { { musicLevel.value } } else { { 0f } }
                    ) {
                        PanelContent(panel.id, memo, vm, onOpenHomeSettings)
                    }
                }
            }
        }

        }

        // ページの点（2 ページ以上のときだけ。ナビゲーションバーの上）
        if (pages.count > 1) {
            PageIndicator(
                current = pages.current,
                count = pages.count,
                onSelect = { vm.switchPage(it) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (insetB + 6f).dp)
                    .zIndex(50_000f)
            )
        }

        // 起動アニメーションの幕（パネルより手前）
        BootIntroOverlay(intro, Modifier.zIndex(100_000f))
    }
}

/** スナップ用のグリッド線（薄いワイヤー色） */
@Composable
private fun GridLines(gridDp: Int) {
    val color = IhlColors.Line.copy(alpha = IhlColors.Line.alpha * 0.5f)
    Canvas(Modifier.fillMaxSize()) {
        val step = gridDp.dp.toPx()
        if (step <= 0f) return@Canvas
        var x = 0f
        while (x <= size.width) {
            drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = 0f
        while (y <= size.height) {
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }
    }
}

/** パネルIDに応じた中身。各パネルは自分に必要な状態だけを購読する */
@Composable
private fun PanelContent(id: String, memo: Memo?, vm: LauncherViewModel, onOpenHomeSettings: () -> Unit) {
    val context = LocalContext.current
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    val requestNotificationAccess = remember(vm) {
        {
            if (!vm.startActivitySafely(Permissions.notificationAccessIntent(context))) {
                vm.startActivitySafely(Permissions.notificationAccessListIntent())
            }
            Unit
        }
    }
    val openAppInfo = remember(vm) { { vm.startActivitySafely(Permissions.appDetailsIntent(context)); Unit } }

    when (id) {
        PanelIds.TERMINAL -> TerminalPanel(vm.terminal)

        PanelIds.DRAWER -> {
            val apps by vm.apps.collectAsStateWithLifecycle()
            val favorites by vm.favoriteKeys.collectAsStateWithLifecycle()
            val newApps by vm.newApps.collectAsStateWithLifecycle()
            val categories by vm.categories.collectAsStateWithLifecycle()
            val drawerSettings by vm.settings.collectAsStateWithLifecycle()
            val drawerPages by vm.pages.collectAsStateWithLifecycle()
            val drawerScope by vm.favoriteScope.collectAsStateWithLifecycle()
            val pinned by vm.pinnedShortcuts.collectAsStateWithLifecycle()
            DrawerPanel(
                apps = apps,
                newApps = newApps,
                favoriteKeys = favorites.toSet(),
                categories = categories,
                loadIcon = vm::loadIcon,
                actions = DrawerActions(
                    launch = { vm.launchApp(it) },
                    setCategory = vm::setCategory,
                    toggleFavorite = vm::toggleFavorite,
                    uninstall = { vm.uninstall(it) },
                    openAppInfo = { vm.openAppInfo(it) },
                    setHidden = vm::setAppHidden,
                    // 2 ページ以上のときは、どちらのお気に入りに入るかを書いておく
                    favoriteTarget = when {
                        drawerPages.count <= 1 -> null
                        drawerScope == FavoriteScope.PAGE -> "P${drawerPages.current + 1} 専用"
                        else -> "共通"
                    },
                    loadShortcuts = vm::shortcutsOf,
                    openShortcut = vm::openAppShortcut,
                    openPinned = vm::openPinned,
                    removePinned = { vm.removePinned(it) },
                    loadPinnedIcon = vm::loadPinnedIcon
                ),
                showCategoryTabs = drawerSettings.drawerCategoryTabs,
                pinned = pinned
            )
        }

        PanelIds.HIDDEN -> {
            // 隠したアプリ（v0.18.0〜）：Apps と同じ見た目で、長押しで「隠すのをやめる」
            val hiddenApps by vm.hiddenApps.collectAsStateWithLifecycle()
            val categories by vm.categories.collectAsStateWithLifecycle()
            DrawerPanel(
                apps = hiddenApps,
                newApps = emptyList(),
                favoriteKeys = emptySet(),
                categories = categories,
                loadIcon = vm::loadIcon,
                actions = DrawerActions(
                    launch = { vm.launchApp(it) },
                    setCategory = vm::setCategory,
                    toggleFavorite = vm::toggleFavorite,
                    uninstall = { vm.uninstall(it) },
                    openAppInfo = { vm.openAppInfo(it) },
                    setHidden = vm::setAppHidden
                ),
                hiddenMode = true
            )
        }

        PanelIds.SETTINGS -> {
            // 設定パネルには保存されている値そのものを出す（省電力モードで止めているものも元の値で）
            val settings by vm.rawSettings.collectAsStateWithLifecycle()
            val blurAvailable by vm.blurAvailable.collectAsStateWithLifecycle()
            val rates by vm.displayRates.collectAsStateWithLifecycle()
            val powerSaving by vm.powerSaving.collectAsStateWithLifecycle()
            val systemPowerSave by vm.systemPowerSave.collectAsStateWithLifecycle()
            val presets by vm.presets.collectAsStateWithLifecycle()
            val carMode by vm.carMode.collectAsStateWithLifecycle()
            val settingsPages by vm.pages.collectAsStateWithLifecycle()
            val mediaApps by vm.mediaApps.collectAsStateWithLifecycle()
            val presetActions = remember(vm) {
                PresetActions(
                    save = vm::savePreset, apply = vm::applyPreset, delete = vm::deletePreset, rename = vm::renamePreset,
                    setCarMode = vm::setCarMode, pairedDevices = vm::pairedDevices
                )
            }
            SettingsPanel(
                settings = settings,
                blurAvailable = blurAvailable,
                permissions = permissions,
                rates = rates,
                power = PowerSaveInfo(active = powerSaving, systemSaver = systemPowerSave),
                presets = presets,
                presetActions = presetActions,
                carMode = carMode,
                pages = settingsPages,
                mediaApps = mediaApps,
                actions = SettingsActions(
                    setBlurEnabled = { vm.setBlurEnabled(it) },
                    setBlurRadius = { vm.setBlurRadius(it) },
                    setSmoke = { vm.setSmoke(it) },
                    setGestureAction = { type, action -> vm.setGestureAction(type, action) },
                    resetGestures = { vm.resetGestures() },
                    setPadGestureAction = { type, action -> vm.setPadGestureAction(type, action) },
                    resetPadGestures = { vm.resetPadGestures() },
                    resetLayout = vm::resetLayout,
                    openHomeSettings = onOpenHomeSettings,
                    setScheduleDays = { vm.setScheduleDays(it) },
                    requestNotificationAccess = requestNotificationAccess,
                    openAppInfo = openAppInfo,
                    setAppearance = { vm.setAppearance(it) },
                    setMediaSettings = { vm.setMediaSettings(it) },
                    requestAllFiles = vm::requestAllFilesAccess,
                    requestUsageAccess = vm::requestUsageAccess,
                    requestWriteSettings = vm::requestWriteSettings,
                    setAssistMethod = { vm.setAssistMethod(it) },
                    setSnap = { vm.setSnap(it) },
                    setGridSize = { vm.setGridSize(it) },
                    alignAllToGrid = vm::alignAllToGrid,
                    setOrientation = { vm.setOrientation(it) },
                    applyDashboard = vm::applyDashboard,
                    setFavoritesCategoryTabs = { vm.setFavoritesCategoryTabs(it) },
                    setDrawerCategoryTabs = { vm.setDrawerCategoryTabs(it) },
                    setRefreshRate = { vm.setRefreshRate(it) },
                    setAnimations = { vm.setAnimations(it) },
                    setSounds = { vm.setSounds(it) },
                    pickSound = vm::pickSound,
                    resetSound = vm::resetSound,
                    previewSound = { vm.previewSound(it) },
                    setBorderSweep = { vm.setBorderSweep(it) },
                    setMusicPulse = { vm.setMusicPulse(it) },
                    setPadTrail = { vm.setPadTrail(it) },
                    setPhoneMount = { vm.setPhoneMount(it) },
                    setSpeedScale = { vm.setSpeedScale(it) },
                    setSpeedShowStats = { vm.setSpeedShowStats(it) },
                    setDriveBackground = { vm.setDriveBackground(it) },
                    setHomeAction = { vm.setHomeAction(it) },
                    setGestureCommand = { pad, type, cmd -> vm.setGestureCommand(pad, type, cmd) },
                    exportSettings = vm::exportSettings,
                    importSettings = vm::importSettings,
                    setPowerSave = { vm.setPowerSave(it) },
                    setPowerSaveAuto = { vm.setPowerSaveAuto(it) },
                    setBootIntro = { vm.setBootIntro(it) },
                    setBootIntroSound = { vm.setBootIntroSound(it) },
                    playBootIntro = vm::playBootIntro,
                    switchPage = { vm.switchPage(it) },
                    addPage = { vm.addPage() },
                    deleteCurrentPage = { vm.deleteCurrentPage() }
                )
            )
        }

        PanelIds.MEDIA -> {
            val media by vm.media.collectAsStateWithLifecycle()
            val eq by vm.eq.collectAsStateWithLifecycle()
            val settings by vm.settings.collectAsStateWithLifecycle()
            MediaPanel(
                state = MediaPanelState(
                    media = media,
                    hasNotificationAccess = permissions.notificationAccess,
                    hasRecordAudio = permissions.recordAudio,
                    settings = settings.media,
                    eq = eq,
                    visualizer = vm.visualizer
                ),
                actions = MediaActions(
                    playPause = vm::mediaPlayPause,
                    next = { vm.mediaNext() },
                    previous = { vm.mediaPrevious() },
                    seek = { vm.mediaSeek(it) },
                    skipToQueueItem = { vm.mediaSkipTo(it) },
                    openPlayer = { vm.openMediaPlayer() },
                    requestAccess = requestNotificationAccess,
                    openAppInfo = openAppInfo,
                    onPermissionResult = vm::refreshPermissions,
                    eqSetEnabled = vm::eqSetEnabled,
                    eqSelectPreset = vm::eqSelectPreset,
                    eqSetBand = vm::eqSetBand,
                    eqReset = vm::eqReset
                )
            )
        }

        PanelIds.SCHEDULE -> {
            val events by vm.events.collectAsStateWithLifecycle()
            val settings by vm.settings.collectAsStateWithLifecycle()
            SchedulePanel(
                events = events,
                days = settings.scheduleDays,
                hasAccess = permissions.calendar,
                onPermissionResult = vm::refreshPermissions,
                onOpenAppInfo = openAppInfo,
                onOpenEvent = vm::openEvent,
                onDayChanged = vm::reloadEvents
            )
        }

        PanelIds.HISTORY -> {
            val apps by vm.apps.collectAsStateWithLifecycle()
            val launchHistory by vm.launchHistory.collectAsStateWithLifecycle()
            val notifications by vm.notifications.collectAsStateWithLifecycle()
            val launchLog by vm.launchLog.collectAsStateWithLifecycle()
            val commandLog by vm.commandLog.collectAsStateWithLifecycle()
            HistoryPanel(
                data = HistoryData(
                    launches = launchHistory,
                    apps = apps,
                    commands = vm.terminal.history.toList(),
                    notifications = notifications,
                    hasNotificationAccess = permissions.notificationAccess,
                    launchLog = launchLog,
                    commandLog = commandLog
                ),
                actions = HistoryActions(
                    launchApp = { vm.launchApp(it) },
                    loadIcon = vm::loadIcon,
                    runCommand = vm::runCommand,
                    openNotification = vm::openNotification,
                    clearLaunches = vm::clearLaunchHistory,
                    clearCommands = vm::clearCommandHistory,
                    clearNotifications = vm::clearNotifications,
                    requestNotificationAccess = requestNotificationAccess,
                    openAppInfo = openAppInfo
                )
            )
        }

        PanelIds.CLOCK -> {
            val settings by vm.settings.collectAsStateWithLifecycle()
            ClockPanel(animate = settings.animations)
        }

        PanelIds.PAD -> {
            val settings by vm.settings.collectAsStateWithLifecycle()
            PadPanel(onGesture = vm::onPadGesture, trail = settings.padTrail)
        }

        PanelIds.WEATHER -> {
            val weather by vm.weather.collectAsStateWithLifecycle()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val weatherActions = remember(vm) {
                WeatherActions(
                    acquire = vm::acquireWeather,
                    release = vm::releaseWeather,
                    refresh = vm::refreshWeather,
                    onPermissionResult = vm::refreshPermissions,
                    openLocationSettings = { vm.startActivitySafely(Permissions.locationSettingsIntent()) },
                    openAppInfo = openAppInfo
                )
            }
            WeatherPanel(weather, permissions, settings.animations, weatherActions)
        }

        PanelIds.SOUND -> SoundPanel(sound = vm.sound, requestWriteSettings = vm::requestWriteSettings)

        PanelIds.HELP -> HelpPanel(onInsert = vm::insertIntoTerminal)

        PanelIds.PATTERN -> PatternPanel()

        PanelIds.COMPASS, PanelIds.SPEED, PanelIds.HEADING, PanelIds.TRACK -> {
            val motion by vm.motion.collectAsStateWithLifecycle()
            val motionActions = remember(vm) {
                MotionActions(
                    acquire = vm::acquireMotion,
                    release = vm::releaseMotion,
                    resetTrip = vm::resetTrip,
                    onPermissionResult = vm::onMotionPermissionResult,
                    openLocationSettings = { vm.startActivitySafely(Permissions.locationSettingsIntent()) },
                    openAppInfo = openAppInfo
                )
            }
            when (id) {
                PanelIds.COMPASS -> CompassPanel(motion, permissions, motionActions)
                PanelIds.SPEED -> {
                    val settings by vm.settings.collectAsStateWithLifecycle()
                    SpeedPanel(
                        motion, permissions, motionActions, settings.speedScale.fixedMax,
                        showStats = settings.speedShowStats,
                        onShowStats = { vm.setSpeedShowStats(it) }
                    )
                }
                PanelIds.TRACK -> {
                    val track by vm.track.collectAsStateWithLifecycle()
                    TrackPanel(motion, track, permissions, motionActions)
                }
                else -> HeadingPanel(motion, permissions, motionActions)
            }
        }

        PanelIds.DRIVES -> {
            // ドライブ記録（v0.20.0〜）
            val drives by vm.drives.collectAsStateWithLifecycle()
            val current by vm.currentDrive.collectAsStateWithLifecycle()
            val driveActions = remember(vm) { DriveActions(vm::deleteDrive, vm::clearDrives, vm::finishDrive) }
            val motionActions = remember(vm) {
                MotionActions(
                    acquire = vm::acquireMotion,
                    release = vm::releaseMotion,
                    resetTrip = vm::resetTrip,
                    onPermissionResult = vm::onMotionPermissionResult,
                    openLocationSettings = { vm.startActivitySafely(Permissions.locationSettingsIntent()) },
                    openAppInfo = openAppInfo
                )
            }
            DrivesPanel(drives, current, driveActions, permissions, motionActions)
        }

        PanelIds.GAMES -> {
            val games by vm.games.collectAsStateWithLifecycle()
            val selected by vm.gamesSelected.collectAsStateWithLifecycle()
            val connected by vm.controllerConnected.collectAsStateWithLifecycle()
            val rates by vm.displayRates.collectAsStateWithLifecycle()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val gamesActions = remember(vm) {
                GamesActions(
                    loadSnapshot = vm::systemSnapshot,
                    loadIcon = vm::loadIcon,
                    launch = { vm.launchApp(it) },
                    select = vm::selectGame,
                    setColumns = vm::setGamesColumns
                )
            }
            GamesPanel(GamesState(games, selected, connected, rates, settings.highRefreshRate), gamesActions)
        }

        PanelIds.VIDEO -> {
            val request by vm.videoRequest.collectAsStateWithLifecycle()
            val recent by vm.recentVideos.collectAsStateWithLifecycle()
            val videoActions = remember(vm) {
                VideoActions(
                    play = vm::playVideo,
                    openExternally = vm::openVideoExternally,
                    clearRecent = vm::clearRecentVideos,
                    consumed = vm::consumeVideoRequest
                )
            }
            VideoPanel(request, recent, videoActions)
        }
        PanelIds.HTML -> {
            // v0.18.0〜 Web パネル（パネル ID は前の HTML ビューアのまま。配置を引き継ぐため）
            val library by vm.webLibrary.collectAsStateWithLifecycle()
            val request by vm.webRequest.collectAsStateWithLifecycle()
            val webActions = remember(vm) {
                WebActions(
                    open = vm::openWeb,
                    addBookmark = vm::addWebBookmark,
                    removeBookmark = vm::removeWebBookmark,
                    setLastUrl = vm::setWebLastUrl,
                    allowLocation = vm::allowWebLocation,
                    clearLocation = vm::clearWebLocation,
                    consumeRequest = vm::consumeWebRequest,
                    openExternal = vm::openExternal
                )
            }
            WebPanel(library, request, webActions)
        }

        PanelIds.CALENDAR -> {
            val version by vm.eventsVersion.collectAsStateWithLifecycle()
            CalendarPanel(
                hasAccess = permissions.calendar,
                loadMonth = vm::loadEvents,
                eventsVersion = version,
                onOpenEvent = vm::openEvent,
                onPermissionResult = vm::refreshPermissions,
                openAppInfo = openAppInfo
            )
        }

        PanelIds.STATUS -> StatusPanel(
            load = vm::systemSnapshot,
            hasUsageAccess = permissions.usageStats,
            requestUsageAccess = vm::requestUsageAccess
        )

        PanelIds.NETWORK -> {
            val network by vm.network.collectAsStateWithLifecycle()
            NetworkPanel(
                snapshot = network,
                permissions = permissions,
                actions = NetworkActions(
                    start = vm::startNetwork,
                    stop = vm::stopNetwork,
                    onPermissionResult = vm::refreshPermissions,
                    openLocationSettings = { vm.startActivitySafely(Permissions.locationSettingsIntent()) },
                    openAppInfo = openAppInfo
                )
            )
        }

        PanelIds.FAVORITES -> {
            val apps by vm.apps.collectAsStateWithLifecycle()
            val keys by vm.favoriteKeys.collectAsStateWithLifecycle()
            val favorites = remember(apps, keys) {
                val byKey = apps.associateBy { it.key }
                keys.mapNotNull { byKey[it] }
            }
            val settings by vm.settings.collectAsStateWithLifecycle()
            val categories by vm.categories.collectAsStateWithLifecycle()
            val badges by vm.notificationCounts.collectAsStateWithLifecycle()
            val groups by vm.favoriteGroups.collectAsStateWithLifecycle()
            val favPages by vm.pages.collectAsStateWithLifecycle()
            val favScope by vm.favoriteScope.collectAsStateWithLifecycle()
            FavoritesPanel(
                favorites = favorites,
                grid = settings.favoritesGrid,
                onToggleGrid = { vm.toggleFavoritesGrid() },
                showCategoryTabs = settings.favoritesCategoryTabs,
                categories = categories,
                loadIcon = vm::loadIcon,
                onLaunch = { vm.launchApp(it) },
                onReorder = vm::reorderFavorites,
                actions = FavoriteActions(
                    badges = badges,
                    loadShortcuts = vm::shortcutsOf,
                    openShortcut = { vm.startShortcut(it) },
                    remove = vm::removeFavorite,
                    openAppInfo = { vm.openAppInfo(it) },
                    groups = groups,
                    setGroup = vm::setFavoriteGroup,
                    renameGroup = vm::renameFavoriteGroup,
                    pageNumber = if (favPages.count > 1) favPages.current + 1 else null,
                    pageScope = favScope == FavoriteScope.PAGE,
                    setPageScope = { vm.setFavoriteScope(if (it) FavoriteScope.PAGE else FavoriteScope.SHARED) }
                )
            )
        }

        PanelIds.WIDGETS -> {
            // ウィジェットの追加・管理（v0.20.0〜）
            val widgets by vm.widgets.collectAsStateWithLifecycle()
            WidgetsPanel(vm, widgets)
        }

        else -> if (memo != null) {
            MemoPanel(
                memo = memo,
                onEdit = { vm.editMemo(memo.id, it) },
                onDelete = { vm.deleteMemo(memo.id) }
            )
        } else if (PanelIds.isWidget(id)) {
            // ウィジェット 1 個（v0.20.0〜）
            PanelIds.widgetIdOf(id)?.let { wid -> WidgetPanel(vm, wid, onDelete = { vm.deleteWidget(wid) }) }
        }
    }
}
