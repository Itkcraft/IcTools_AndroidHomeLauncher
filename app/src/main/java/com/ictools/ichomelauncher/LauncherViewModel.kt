package com.ictools.ichomelauncher

import com.ictools.ichomelauncher.data.RefreshRateMode
import com.ictools.ichomelauncher.data.ScreenOrientation
import android.os.PowerManager
import android.os.Build
import android.content.IntentFilter
import android.content.Context
import android.content.BroadcastReceiver
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ictools.ichomelauncher.data.AppEntry
import com.ictools.ichomelauncher.data.AppRepository
import com.ictools.ichomelauncher.data.CalendarEvent
import com.ictools.ichomelauncher.data.CalendarRepository
import com.ictools.ichomelauncher.data.HistoryRepository
import com.ictools.ichomelauncher.data.LaunchRecord
import com.ictools.ichomelauncher.data.LaunchEvent
import com.ictools.ichomelauncher.data.CommandRecord
import com.ictools.ichomelauncher.data.RecentVideo
import com.ictools.ichomelauncher.data.LayoutPreset
import com.ictools.ichomelauncher.data.WebBookmark
import com.ictools.ichomelauncher.data.WebLibrary
import com.ictools.ichomelauncher.data.WebRepository
import com.ictools.ichomelauncher.data.PresetRepository
import com.ictools.ichomelauncher.data.VideoRef
import com.ictools.ichomelauncher.data.VideoRepository
import com.ictools.ichomelauncher.data.LauncherSettings
import com.ictools.ichomelauncher.data.MediaInfo
import com.ictools.ichomelauncher.data.MediaApp
import com.ictools.ichomelauncher.data.MediaRepository
import com.ictools.ichomelauncher.data.Memo
import com.ictools.ichomelauncher.data.MemoRepository
import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import com.ictools.ichomelauncher.data.CarMode
import com.ictools.ichomelauncher.data.CarModeRepository
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import com.ictools.ichomelauncher.data.PlacedWidget
import com.ictools.ichomelauncher.data.WidgetChoice
import com.ictools.ichomelauncher.data.WidgetRepository
import com.ictools.ichomelauncher.data.BackupRepository
import com.ictools.ichomelauncher.data.DriveRecord
import com.ictools.ichomelauncher.data.MotionHub
import com.ictools.ichomelauncher.data.MotionState
import com.ictools.ichomelauncher.data.PhoneMount
import com.ictools.ichomelauncher.data.HomeAction
import com.ictools.ichomelauncher.data.PinnedShortcut
import com.ictools.ichomelauncher.data.PinnedShortcutRepository
import com.ictools.ichomelauncher.service.DriveService
import com.ictools.ichomelauncher.data.SpeedScale
import com.ictools.ichomelauncher.data.TrackPoint
import com.ictools.ichomelauncher.data.NotificationHistory
import com.ictools.ichomelauncher.data.NotificationRecord
import com.ictools.ichomelauncher.data.PanelIds
import com.ictools.ichomelauncher.data.PanelRepository
import com.ictools.ichomelauncher.data.PanelState
import com.ictools.ichomelauncher.data.PendingIntents
import com.ictools.ichomelauncher.data.Permissions
import com.ictools.ichomelauncher.data.PermissionState
import com.ictools.ichomelauncher.data.Appearance
import com.ictools.ichomelauncher.data.AssistMethod
import com.ictools.ichomelauncher.data.AudioEffects
import com.ictools.ichomelauncher.data.EqState
import com.ictools.ichomelauncher.data.AliasRepository
import com.ictools.ichomelauncher.data.CategoryData
import com.ictools.ichomelauncher.data.CategoryRepository
import com.ictools.ichomelauncher.data.FavoritesRepository
import com.ictools.ichomelauncher.data.ActiveNotifications
import com.ictools.ichomelauncher.data.AppShortcut
import com.ictools.ichomelauncher.data.CustomSound
import com.ictools.ichomelauncher.data.UiSoundEvent
import com.ictools.ichomelauncher.data.UiSoundSettings
import com.ictools.ichomelauncher.data.UiSounds
import com.ictools.ichomelauncher.data.VisualizerHub
import com.ictools.ichomelauncher.data.WeatherRepository
import com.ictools.ichomelauncher.data.WeatherState
import com.ictools.ichomelauncher.data.SoundController
import com.ictools.ichomelauncher.data.MediaSettings
import com.ictools.ichomelauncher.data.NetworkMonitor
import com.ictools.ichomelauncher.data.NetworkSnapshot
import com.ictools.ichomelauncher.data.SystemSnapshot
import com.ictools.ichomelauncher.data.SystemStatus
import com.ictools.ichomelauncher.data.TorchController
import com.ictools.ichomelauncher.ui.terminal.FileShell
import android.provider.MediaStore
import com.ictools.ichomelauncher.data.SettingsRepository
import com.ictools.ichomelauncher.gesture.GestureAction
import com.ictools.ichomelauncher.gesture.GestureType
import com.ictools.ichomelauncher.ui.terminal.TerminalHost
import com.ictools.ichomelauncher.ui.terminal.TerminalSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Gemini アプリのパッケージ名（アシスタント起動の候補） */
const val GEMINI_PACKAGE = "com.google.android.apps.bard"

/** 音声アシストの Intent アクション */
const val ACTION_VOICE_ASSIST = "android.intent.action.VOICE_ASSIST"

/** インストールから何日間「新しいアプリ」として表示するか */
const val NEW_APP_DAYS = 7

/** パネル配置の制約値（dp） */
object PanelMetrics {
    const val TITLE_BAR_HEIGHT = 30f   // タイトルバーの高さ
    const val MIN_WIDTH = 160f         // 最小幅
    const val MIN_HEIGHT = 120f        // 最小高さ
    const val MIN_VISIBLE = 48f        // タイトルバーが画面内に残る最小幅
}

/** 画面のリフレッシュレート（Hz）。0 は不明 */
data class DisplayRates(val current: Float = 0f, val max: Float = 0f)

/** 今のページ（0 始まり）とページの数（v0.25.0〜） */
data class PageInfo(val current: Int, val count: Int)

/** お気に入りの種類（v0.25.0〜）：全ページ共通／このページ専用 */
enum class FavoriteScope { SHARED, PAGE }

/** ゲームパッドのボタン（十字キーと左スティックは UP/DOWN/LEFT/RIGHT にまとめる） */
enum class PadButton { UP, DOWN, LEFT, RIGHT, A, B, X, Y, L1, R1, START, SELECT }

/** ゲームパネルに出す種類 */
private const val GAME_CATEGORY = "ゲーム"

/** ランチャー全体の状態（パネル・設定・アプリ・メモ・履歴・メディア・予定・ターミナル）を管理する ViewModel */
class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val panelRepository = PanelRepository(application)
    private val settingsRepository = SettingsRepository(application)
    private val appRepository = AppRepository(application, viewModelScope)
    private val memoRepository = MemoRepository(application)
    private val historyRepository = HistoryRepository(application)
    private val mediaRepository = MediaRepository(application, viewModelScope)
    private val calendarRepository = CalendarRepository(application)
    private val notificationHistory = NotificationHistory.get(application)
    private val favoritesRepository = FavoritesRepository(application)
    private val torch = TorchController(application)
    private val systemStatus = SystemStatus(application)
    private val networkMonitor = NetworkMonitor(application)
    // GPS の監視は裏のドライブ記録（DriveService）と共有する（v0.27.0〜）
    private val motionHub = MotionHub.get(application)
    private val motionMonitor = motionHub.monitor
    private val audioEffects = AudioEffects.get(application)
    private val fileShell = FileShell(application)
    private val aliasRepository = AliasRepository(application)
    private val webRepository = WebRepository(application)
    private val categoryRepository = CategoryRepository(application)

    private val _categories = MutableStateFlow(CategoryData())

    /** アプリの種類の設定（個別の変更と、自分で作った種類） */
    val categories: StateFlow<CategoryData> = _categories.asStateFlow()

    // ---- Web パネル（v0.18.0〜。v0.17.0 までの HTML ビューアを作り変えた） ----
    private val _webLibrary = MutableStateFlow(WebLibrary())

    /** Web パネルに登録したサイトと、最後に見ていたページ */
    val webLibrary: StateFlow<WebLibrary> = _webLibrary.asStateFlow()

    /** Web パネルで開いてほしい URL。seq は同じ URL をもう一度開くとき用 */
    data class WebRequest(val url: String, val seq: Long)

    private val _webRequest = MutableStateFlow<WebRequest?>(null)
    val webRequest: StateFlow<WebRequest?> = _webRequest.asStateFlow()
    private var webSeq = 0L

    /** 音量・明るさ */
    val sound = SoundController(application)

    // ターミナルの短縮コマンド
    private var aliases: Map<String, String> = emptyMap()

    // 隠したアプリの AppEntry.key（v0.18.0〜）
    private val _hiddenKeys = MutableStateFlow<Set<String>>(emptySet())

    /**
     * インストール済みアプリ一覧（隠したアプリは除く。v0.18.0〜）。
     * ドロワー・お気に入り・ターミナル・ヒストリー・ゲームパネルはこれを使うので、隠したアプリはどこにも出ない
     */
    val apps: StateFlow<List<AppEntry>> = combine(appRepository.apps, _hiddenKeys) { list, hidden ->
        if (hidden.isEmpty()) list else list.filterNot { it.key in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, appRepository.apps.value)

    /** 隠したアプリ（Hidden パネルに出す） */
    val hiddenApps: StateFlow<List<AppEntry>> = combine(appRepository.apps, _hiddenKeys) { list, hidden ->
        list.filter { it.key in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** アプリを隠す／隠すのをやめる */
    fun setAppHidden(app: AppEntry, hidden: Boolean) {
        val next = if (hidden) _hiddenKeys.value + app.key else _hiddenKeys.value - app.key
        _hiddenKeys.value = next
        viewModelScope.launch { favoritesRepository.saveHidden(next) }
    }

    /** 保存されている設定そのもの（設定パネル用。省電力モードで止めているものも元の値のまま） */
    val rawSettings: StateFlow<LauncherSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())

    // ---- 省電力モード（v0.14.1〜） ----

    private val powerManager = application.getSystemService(PowerManager::class.java)
    private val _systemPowerSave = MutableStateFlow(powerManager?.isPowerSaveMode == true)

    /** 端末のバッテリーセーバーが ON か */
    val systemPowerSave: StateFlow<Boolean> = _systemPowerSave.asStateFlow()

    // バッテリーセーバーの切り替えを受け取る
    private val powerSaveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            _systemPowerSave.value = powerManager?.isPowerSaveMode == true
        }
    }

    /** 省電力モードが効いているか（手動 ON、または連動 ON でバッテリーセーバー中） */
    val powerSaving: StateFlow<Boolean> = combine(rawSettings, _systemPowerSave) { s, system ->
        s.powerSave || (s.powerSaveAuto && system)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 実際に使う設定（省電力モード中は、止めるものを止めた値。保存はしない） */
    val settings: StateFlow<LauncherSettings> = combine(rawSettings, powerSaving) { s, saving ->
        if (saving) s.powerSaved() else s
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())

    /** 端末／現在の状態でウィンドウぼかしが使えるか（Activity から更新される） */
    private val _blurAvailable = MutableStateFlow(true)
    val blurAvailable: StateFlow<Boolean> = _blurAvailable.asStateFlow()

    // ---- 権限 ----

    private val _permissions = MutableStateFlow(Permissions.current(application))

    /** 各権限の許可状態 */
    val permissions: StateFlow<PermissionState> = _permissions.asStateFlow()

    // ---- パネル ----

    private val _panels = MutableStateFlow<List<PanelState>>(emptyList())

    /** 全パネルの状態（閉じているものも含む） */
    val panels: StateFlow<List<PanelState>> = _panels.asStateFlow()

    private var screenWidth = 0f
    private var screenHeight = 0f

    // ステータスバー・ナビゲーションバー・カメラ穴の幅（dp、左・上・右・下）。ダッシュボード配置でよけるのに使う
    private var insetLeft = 0f
    private var insetTop = 0f
    private var insetRight = 0f
    private var insetBottom = 0f

    // 現在の向き（横画面なら true）と、ページ・向きごとの配置（切り替え用に保持）
    private var landscape = false
    private val layouts = mutableMapOf<Pair<Int, Boolean>, List<PanelState>?>()

    // ---- ページ（v0.25.0〜） ----

    private val _pages = MutableStateFlow(PageInfo(0, 1))

    /** 今のページ（0 始まり）とページの数 */
    val pages: StateFlow<PageInfo> = _pages.asStateFlow()
    private val currentPage get() = _pages.value.current

    // スナップ中のドラッグ：指の動きをそのまま積み上げた位置・サイズ（表示はこれをグリッドに合わせたもの）
    private var dragRaw: PanelState? = null

    private val _dragging = MutableStateFlow(false)

    /** パネルを移動・リサイズ中か（グリッド線の表示用） */
    val dragging: StateFlow<Boolean> = _dragging.asStateFlow()
    private var loadStarted = false
    private var loaded = false
    private val saveMutex = Mutex()

    // ---- メモ ----

    private val _memos = MutableStateFlow<Map<String, Memo>>(emptyMap())

    /** メモID → メモ */
    val memos: StateFlow<Map<String, Memo>> = _memos.asStateFlow()
    private var memoSaveJob: Job? = null

    // ---- 履歴 ----

    private val _launchHistory = MutableStateFlow<List<LaunchRecord>>(emptyList())

    /** アプリ起動履歴（新しい順） */
    val launchHistory: StateFlow<List<LaunchRecord>> = _launchHistory.asStateFlow()

    private val _launchLog = MutableStateFlow<List<LaunchEvent>>(emptyList())

    /** アプリを起動した記録（新しい順。回数を数える用。v0.16.0〜） */
    val launchLog: StateFlow<List<LaunchEvent>> = _launchLog.asStateFlow()

    private val _commandLog = MutableStateFlow<List<CommandRecord>>(emptyList())

    /** 時刻つきのコマンド記録（新しい順。v0.16.0〜） */
    val commandLog: StateFlow<List<CommandRecord>> = _commandLog.asStateFlow()

    // ---- 動画パネル（v0.17.0〜） ----

    private val videoRepository = VideoRepository(application)

    private val _recentVideos = MutableStateFlow<List<RecentVideo>>(emptyList())

    /** 最近流した動画（新しい順） */
    val recentVideos: StateFlow<List<RecentVideo>> = _recentVideos.asStateFlow()

    /** 動画パネルへの依頼。play が false なら頭出しだけ（自動で流さない）。seq は同じ動画をもう一度流すとき用 */
    data class VideoRequest(val ref: VideoRef, val play: Boolean, val seq: Long)

    private val _videoRequest = MutableStateFlow<VideoRequest?>(null)
    val videoRequest: StateFlow<VideoRequest?> = _videoRequest.asStateFlow()
    private var videoSeq = 0L

    // ---- 画面プリセット（v0.18.0〜） ----
    private val presetRepository = PresetRepository(application)
    private val _presets = MutableStateFlow<List<LayoutPreset>>(emptyList())

    /** 保存した画面プリセット（保存した順） */
    val presets: StateFlow<List<LayoutPreset>> = _presets.asStateFlow()

    /** 最後に呼び出したプリセット名（ジェスチャーの「次のプリセット」用） */
    private var lastPresetName: String? = null

    /** 通知履歴（新しい順） */
    val notifications: StateFlow<List<NotificationRecord>> = notificationHistory.records

    // ---- メディア・予定 ----

    /** 再生中のメディア */
    val media: StateFlow<MediaInfo?> = mediaRepository.media

    /** メディアのセッションを作ったことのあるアプリ（設定の「拾うアプリ」用。v0.26.0〜） */
    val mediaApps: StateFlow<List<MediaApp>> = mediaRepository.knownApps

    private val _events = MutableStateFlow<List<CalendarEvent>>(emptyList())

    /** 表示期間内の予定 */
    val events: StateFlow<List<CalendarEvent>> = _events.asStateFlow()

    private val _eventsVersion = MutableStateFlow(0)

    /** 予定が変わるたびに増える番号（カレンダーパネルの読み直し用） */
    val eventsVersion: StateFlow<Int> = _eventsVersion.asStateFlow()

    /** EQ の状態 */
    val eq: StateFlow<EqState> = audioEffects.state

    /** 通信状況 */
    val network: StateFlow<NetworkSnapshot> = networkMonitor.state

    /** 位置・速度・方位（コンパス・速度メーター） */
    val motion: StateFlow<MotionState> = motionMonitor.state
    val track: StateFlow<List<TrackPoint>> = motionMonitor.track

    // ---- ドライブ記録（v0.20.0〜）：GPS が動いている間の走行を 1 回ずつ残す ----
    private val driveRecorder = motionHub.recorder
    val drives: StateFlow<List<DriveRecord>> = driveRecorder.log
    val currentDrive: StateFlow<DriveRecord?> = driveRecorder.current
    fun deleteDrive(id: String) = driveRecorder.delete(id)
    fun clearDrives() = driveRecorder.clear()
    fun finishDrive() = driveRecorder.finishNow()

    // ---- お気に入り ----

    // 全ページ共通のお気に入り（v0.25.0 より前からあるもの）
    private val _sharedFavorites = MutableStateFlow<List<String>>(emptyList())

    // ページ専用のお気に入り（v0.25.0〜。ページ番号 → キーの並び）
    private val _pageFavorites = MutableStateFlow<Map<Int, List<String>>>(emptyMap())

    private val _favoriteScope = MutableStateFlow(FavoriteScope.SHARED)

    /** Favorites パネルが今出している（追加・削除・並び替えの対象になる）お気に入りの種類 */
    val favoriteScope: StateFlow<FavoriteScope> = _favoriteScope.asStateFlow()

    private val _favoriteKeys = MutableStateFlow<List<String>>(emptyList())

    /** お気に入りアプリのキー（並び順）。今の種類（共通／このページ）のもの */
    val favoriteKeys: StateFlow<List<String>> = _favoriteKeys.asStateFlow()

    /** 新しいアプリ（インストールから一定期間内で、まだ IHL から起動していないもの。新しい順） */
    val newApps: StateFlow<List<AppEntry>> by lazy {
        combine(apps, _launchHistory) { list, history ->
            val launchedAt = history.associate { it.appKey to it.time }
            val since = System.currentTimeMillis() - NEW_APP_DAYS * 24L * 60 * 60 * 1000
            list.filter { a ->
                a.installTime >= since && (launchedAt[a.key] ?: 0L) < a.installTime
            }.sortedByDescending { it.installTime }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    }

    // ---- ターミナル ----

    /** ターミナルのセッション（ログ・履歴・コマンド実行） */
    val terminal = TerminalSession(object : TerminalHost {
        override fun favorites() = favoriteApps()
        override fun addFavorite(app: AppEntry) = this@LauncherViewModel.addFavorite(app)
        override fun removeFavorite(app: AppEntry) = this@LauncherViewModel.removeFavorite(app)
        override fun openCamera() = this@LauncherViewModel.openCamera()
        override fun launchAssist(method: AssistMethod?) =
            if (method == null) this@LauncherViewModel.launchAssist() else this@LauncherViewModel.launchAssist(method)
        override fun assistMethod() = settings.value.assistMethod
        override fun setAssistMethod(method: AssistMethod) {
            this@LauncherViewModel.setAssistMethod(method)
        }
        override fun torchOn() = torch.isOn.value
        override fun setTorch(on: Boolean) = torch.set(on)
        override fun startActivity(intent: Intent) = startActivitySafely(intent)
        override fun requestAllFilesAccess() = this@LauncherViewModel.requestAllFilesAccess()
        override fun uninstall(app: AppEntry) = this@LauncherViewModel.uninstall(app)
        override fun openAppInfo(app: AppEntry) = this@LauncherViewModel.openAppInfo(app)
        override fun newApps() = this@LauncherViewModel.newApps.value
        override fun aliases() = this@LauncherViewModel.aliases
        override fun saveAliases(aliases: Map<String, String>) {
            this@LauncherViewModel.aliases = aliases
            viewModelScope.launch { aliasRepository.save(aliases) }
        }
        override fun sound() = this@LauncherViewModel.sound
        override fun requestWriteSettings() = this@LauncherViewModel.requestWriteSettings()
        override fun apps() = apps.value
        override fun launchApp(app: AppEntry) = this@LauncherViewModel.launchApp(app)
        override fun openPanel(id: String) = this@LauncherViewModel.openPanel(id)
        override fun applyDashboard() = this@LauncherViewModel.applyDashboard()
        override fun presetNames(): List<String> = _presets.value.map { it.name }
        override fun savePreset(name: String): String = this@LauncherViewModel.savePreset(name)
        override fun applyPreset(name: String): String = this@LauncherViewModel.applyPreset(name)
        override fun deletePreset(name: String): String = this@LauncherViewModel.deletePreset(name)
        override fun openWeb(url: String): Boolean = this@LauncherViewModel.openWeb(url)
        override fun resetTrip() = this@LauncherViewModel.resetTrip()
        override fun powerSaveStatus(): String {
            val raw = rawSettings.value
            val state = if (powerSaving.value) "on" else "off"
            val why = when {
                !powerSaving.value -> ""
                raw.powerSave -> " (manual)"
                else -> " (battery saver)"
            }
            return "eco: $state$why  manual=${if (raw.powerSave) "on" else "off"}  auto=${if (raw.powerSaveAuto) "on" else "off"}"
        }
        override fun setPowerSave(on: Boolean) { this@LauncherViewModel.setPowerSave(on) }
        override fun setPowerSaveAuto(on: Boolean) { this@LauncherViewModel.setPowerSaveAuto(on) }
        override fun rotate(mode: String?): String = this@LauncherViewModel.rotate(mode)
        override fun page(args: String?): String = pageCommand(args)
        override fun closePanel(id: String) = this@LauncherViewModel.closePanel(id)
        override fun memos() = _memos.value.values.toList()
        override fun newMemo(text: String) = this@LauncherViewModel.newMemo(text)
        override fun openMemo(memo: Memo) = openPanel(PanelIds.memoPanelId(memo.id))
        override fun deleteMemo(memo: Memo) = this@LauncherViewModel.deleteMemo(memo.id)
        override fun onHistoryChanged(history: List<String>) {
            viewModelScope.launch { historyRepository.saveCommands(history) }
        }
        override fun playVideo(url: String): Boolean = this@LauncherViewModel.playVideo(url)
        override fun onCommandRun(input: String) {
            _commandLog.value = (listOf(CommandRecord(input, System.currentTimeMillis())) + _commandLog.value)
                .take(HistoryRepository.MAX_COMMAND_LOG)
            viewModelScope.launch { historyRepository.saveCommandLog(_commandLog.value) }
        }
    }, fileShell, viewModelScope)

    init {
        viewModelScope.launch {
            terminal.restoreHistory(historyRepository.loadCommands())
            _launchHistory.value = historyRepository.loadLaunches()
            _launchLog.value = historyRepository.loadLaunchLog()
            _commandLog.value = historyRepository.loadCommandLog()
            // 動画パネル：最後の動画を頭出しだけしておく（勝手には流さない）
            _recentVideos.value = videoRepository.loadRecent()
            _recentVideos.value.firstOrNull()?.let { _videoRequest.value = VideoRequest(it.ref, false, ++videoSeq) }
            _presets.value = presetRepository.load()
            _sharedFavorites.value = favoritesRepository.load()
            refreshFavoriteScope(autoSelect = false)
            _favoriteGroups.value = favoritesRepository.loadGroups()
            _hiddenKeys.value = favoritesRepository.loadHidden()
            aliases = aliasRepository.load()
            _webLibrary.value = webRepository.load()
            _categories.value = categoryRepository.load()
        }
        mediaRepository.start()
        // ドライブ記録の読み込みと、速度・位置の流し込みは MotionHub が行う（v0.27.0〜）
        // 表示日数が変わったら予定を読み直す
        viewModelScope.launch {
            settings.map { it.scheduleDays }.distinctUntilChanged().drop(1).collect { reloadEvents() }
        }
        reloadEvents()
        calendarRepository.observe { reloadEvents() }
    }

    fun setBlurAvailable(available: Boolean) {
        _blurAvailable.value = available
    }

    /** 権限の状態を確認し直す（設定画面から戻ってきたとき等に呼ぶ） */
    fun refreshPermissions() {
        val p = Permissions.current(app)
        _permissions.value = p
        if (p.notificationAccess) mediaRepository.start() else mediaRepository.stop()
        if (p.calendar) calendarRepository.observe { reloadEvents() } else calendarRepository.stopObserving()
        reloadEvents()
        networkMonitor.refreshPermissions()
    }

    /** システムバー等の幅（dp）の通知。横画面ではナビバーが左右どちらかに来る */
    fun onSystemInsets(left: Float, top: Float, right: Float, bottom: Float) {
        insetLeft = left
        insetTop = top
        insetRight = right
        insetBottom = bottom
    }

    /** 画面サイズ（dp）の通知。初回はここで保存データを読み込み、以降は画面内に収まるよう補正する */
    fun onScreenSize(widthDp: Float, heightDp: Float) {
        if (widthDp <= 0f || heightDp <= 0f) return
        if (widthDp == screenWidth && heightDp == screenHeight) return
        screenWidth = widthDp
        screenHeight = heightDp
        if (!loadStarted) {
            loadStarted = true
            viewModelScope.launch {
                _memos.value = memoRepository.load().associateBy { it.id }
                _widgets.value = widgetRepository.load()
                // ページ（v0.25.0〜）：全ページ・両方の向きの配置を先に読んでおく
                val (count, current) = panelRepository.loadPages()
                for (page in 0 until count) {
                    layouts[page to false] = panelRepository.load(page, landscape = false)
                    layouts[page to true] = panelRepository.load(page, landscape = true)
                }
                _pageFavorites.value = panelRepository.loadPageFavorites()
                _pages.value = PageInfo(current, count)
                refreshFavoriteScope(autoSelect = true)
                // 読み込み中に回転していても、最新の画面サイズで向きを決める
                landscape = screenWidth > screenHeight
                _panels.value = layoutFor(layouts[current to landscape], layouts[current to !landscape])
                loaded = true
                persist()
            }
        } else if (loaded) {
            val nowLandscape = widthDp > heightDp
            if (nowLandscape != landscape) {
                // 向きが変わった：今の配置を残し、もう一方の向きの配置に切り替える
                layouts[currentPage to landscape] = _panels.value
                landscape = nowLandscape
                dragRaw = null
                _dragging.value = false
                _panels.value = layoutFor(layouts[currentPage to landscape], layouts[currentPage to !landscape])
            } else {
                _panels.value = _panels.value.map { clamp(it) }
            }
            persist()
        }
    }

    /**
     * 保存された配置を今の画面に合わせて整える。
     * この向きの配置がまだ無いとき：もう一方の向きの配置があればそれを今の画面に合わせて引き継ぎ（v0.11.0〜）、
     * どちらも無ければ初期配置にする。
     */
    private fun layoutFor(saved: List<PanelState>?, other: List<PanelState>? = null): List<PanelState> {
        val base = when {
            saved != null -> mergeWithDefaults(saved)
            other != null -> adaptFromOtherOrientation(mergeWithDefaults(other))
            else -> defaultLayout()
        }
        return normalizeZ(base.map { clamp(it) })
    }

    /**
     * もう一方の向き（縦⇔横）の配置を今の画面に合わせて作り直す。
     * 元の画面サイズは今の幅と高さを入れ替えたものとみなし、パネルの中心の位置を画面の比率で移す。
     * 大きさはそのまま使い、画面に入りきらない分だけ縮める（開閉・重なり順・固定は引き継ぐ）。
     */
    private fun adaptFromOtherOrientation(list: List<PanelState>): List<PanelState> {
        val w = screenWidth
        val h = screenHeight
        val oldW = h  // 回転前の幅
        val oldH = w  // 回転前の高さ
        if (oldW <= 0f || oldH <= 0f) return list
        return list.map { p ->
            val width = min(p.widthDp, w - 16f)
            val height = min(p.heightDp, h - 16f)
            val cx = (p.xDp + p.widthDp / 2f) / oldW * w
            val cy = (p.yDp + p.heightDp / 2f) / oldH * h
            p.copy(
                xDp = (cx - width / 2f).coerceIn(0f, max(0f, w - width)),
                yDp = (cy - height / 2f).coerceIn(0f, max(0f, h - height)),
                widthDp = width,
                heightDp = height
            )
        }
    }

    /**
     * ダッシュボード配置（v0.11.0〜）：ターミナル・速度メーター・コンパス・時計を画面いっぱいに並べる。
     * 横画面では 3 列（ターミナル｜速度｜コンパス＋時計）、縦画面では上から時計／速度＋コンパス／ターミナル。
     * ほかのパネルは閉じる（位置・サイズを固定したパネルはそのまま）。今の向きの配置だけを変える。
     */
    fun applyDashboard() {
        if (!loaded) return
        val w = screenWidth
        val h = screenHeight
        val m = 8f          // 画面の端との余白
        val gap = 6f        // パネル同士の間隔
        // システムバーの分をよける（v0.11.1〜：横画面で右に来るナビバーのボタンがパネルに重なっていたため）。
        // 幅が取れないとき（0 が来たとき）は以前の固定値を使う
        val left = insetLeft + m   // 左端（ここからパネルを並べる）
        val right = w - insetRight - m
        val top = if (insetTop > 0f) insetTop + 4f else 28f
        val bottom = h - (if (insetBottom > 0f) insetBottom + 4f else 20f)
        val areaH = bottom - top
        val rects: Map<String, FloatArray> = if (w > h) {
            // 横：3 列
            val usable = right - left - gap * 2
            // 右の列（コンパス）は文字盤と文字を横に並べるので広めにとる（v0.11.1〜：36/34/30 → 30/32/38）
            val c1 = usable * 0.30f
            val c2 = usable * 0.32f
            val c3 = usable - c1 - c2
            val x2 = left + c1 + gap
            val x3 = x2 + c2 + gap
            val compassH = areaH * 0.62f
            mapOf(
                PanelIds.TERMINAL to floatArrayOf(left, top, c1, areaH),
                PanelIds.SPEED to floatArrayOf(x2, top, c2, areaH),
                PanelIds.COMPASS to floatArrayOf(x3, top, c3, compassH),
                PanelIds.CLOCK to floatArrayOf(x3, top + compassH + gap, c3, areaH - compassH - gap)
            )
        } else {
            // 縦：時計／速度＋コンパス（横並び）／ターミナル
            val usableW = right - left
            val clockH = 120f
            val rowY = top + clockH + gap
            val rowH = min(areaH * 0.34f, usableW / 2f + 80f)
            val half = (usableW - gap) / 2f
            val termY = rowY + rowH + gap
            mapOf(
                PanelIds.CLOCK to floatArrayOf(left, top, usableW, clockH),
                PanelIds.SPEED to floatArrayOf(left, rowY, half, rowH),
                PanelIds.COMPASS to floatArrayOf(left + half + gap, rowY, half, rowH),
                PanelIds.TERMINAL to floatArrayOf(left, termY, usableW, bottom - termY)
            )
        }
        val order = listOf(PanelIds.CLOCK, PanelIds.COMPASS, PanelIds.SPEED, PanelIds.TERMINAL)
        val topZ = (_panels.value.maxOfOrNull { it.zOrder } ?: 0) + 1
        _panels.value = normalizeZ(_panels.value.map { p ->
            val r = rects[p.id]
            when {
                r != null -> {
                    var q = p.copy(isOpen = true, zOrder = topZ + order.indexOf(p.id))
                    if (!p.positionLocked) q = q.copy(xDp = r[0], yDp = r[1])
                    if (!p.sizeLocked) q = q.copy(widthDp = r[2], heightDp = r[3])
                    clamp(q)
                }
                p.positionLocked || p.sizeLocked -> p
                else -> p.copy(isOpen = false)
            }
        })
        persist()
    }

    /** 単一パネルの初期配置。初回起動時はターミナルのみ画面中央下寄りに開く */
    private fun defaultLayout(): List<PanelState> {
        val w = screenWidth
        val h = screenHeight
        fun centeredX(width: Float) = (w - width) / 2f
        fun closed(id: String, width: Float, height: Float, y: Float, z: Int) =
            PanelState(id, centeredX(width), y, width, height, isOpen = false, zOrder = z)

        val termW = min(w - 32f, 360f)
        val termH = min(280f, h * 0.4f)
        val termY = min(h * 0.55f, h - termH - 64f)
        val listW = min(w - 32f, 320f)

        return listOf(
            closed(PanelIds.DRAWER, listW, min(460f, h * 0.6f), h * 0.12f, 0),
            closed(PanelIds.SETTINGS, min(w - 32f, 340f), min(540f, h * 0.65f), h * 0.08f, 1),
            closed(PanelIds.MEDIA, listW, min(320f, h * 0.45f), h * 0.12f, 2),
            closed(PanelIds.SCHEDULE, listW, min(420f, h * 0.5f), h * 0.1f, 3),
            closed(PanelIds.HISTORY, listW, min(440f, h * 0.55f), h * 0.1f, 4),
            closed(PanelIds.CLOCK, min(w - 32f, 260f), 150f, h * 0.08f, 5),
            closed(PanelIds.CALENDAR, listW, min(440f, h * 0.55f), h * 0.1f, 6),
            closed(PanelIds.STATUS, listW, min(460f, h * 0.6f), h * 0.1f, 7),
            closed(PanelIds.NETWORK, listW, min(400f, h * 0.5f), h * 0.12f, 8),
            closed(PanelIds.FAVORITES, min(w - 32f, 320f), min(380f, h * 0.5f), h * 0.12f, 9),
            closed(PanelIds.PAD, min(w - 32f, 300f), 220f, h * 0.55f, 10),
            closed(PanelIds.SOUND, listW, min(440f, h * 0.55f), h * 0.12f, 11),
            closed(PanelIds.HELP, listW, min(460f, h * 0.55f), h * 0.08f, 12),
            closed(PanelIds.PATTERN, min(w - 32f, 300f), min(330f, h * 0.6f), h * 0.12f, 13),
            closed(PanelIds.HTML, min(w - 32f, 380f), min(540f, h * 0.7f), h * 0.08f, 14),
            closed(PanelIds.COMPASS, min(w - 32f, 300f), min(360f, h * 0.6f), h * 0.1f, 15),
            closed(PanelIds.SPEED, min(w - 32f, 300f), min(400f, h * 0.65f), h * 0.1f, 16),
            closed(PanelIds.HEADING, min(w - 32f, 420f), 130f, h * 0.06f, 17),
            closed(PanelIds.GAMES, min(w - 32f, 360f), min(440f, h * 0.6f), h * 0.08f, 18),
            closed(PanelIds.WEATHER, min(w - 32f, 320f), min(360f, h * 0.55f), h * 0.1f, 19),
            closed(PanelIds.TRACK, min(w - 32f, 320f), min(320f, h * 0.5f), h * 0.12f, 20),
            closed(PanelIds.VIDEO, min(w - 32f, 400f), min(300f, h * 0.6f), h * 0.1f, 21),
            closed(PanelIds.HIDDEN, min(w - 32f, 320f), min(400f, h * 0.6f), h * 0.12f, 22),
            closed(PanelIds.DRIVES, min(w - 32f, 340f), min(380f, h * 0.6f), h * 0.12f, 23),
            closed(PanelIds.WIDGETS, min(w - 32f, 340f), min(420f, h * 0.65f), h * 0.1f, 24),
            PanelState(PanelIds.TERMINAL, centeredX(termW), termY, termW, termH, isOpen = true, zOrder = 25)
        ).map { clamp(it) }
    }

    /** 保存データに欠けている単一パネルを初期配置で補い、未知のIDやメモが消えたパネルは捨てる */
    private fun mergeWithDefaults(saved: List<PanelState>): List<PanelState> {
        val defaults = defaultLayout()
        val widgetIds = _widgets.value.map { it.appWidgetId }.toSet()
        val known = saved.filter {
            it.id in PanelIds.SINGLETONS ||
                (PanelIds.isMemo(it.id) && _memos.value.containsKey(PanelIds.memoIdOf(it.id))) ||
                (PanelIds.isWidget(it.id) && PanelIds.widgetIdOf(it.id) in widgetIds)
        }.distinctBy { it.id }
        val missing = defaults.filter { d -> known.none { it.id == d.id } }
            .map { it.copy(isOpen = false, zOrder = Int.MIN_VALUE) }
        // もう一方の向きで作られたメモにも、閉じた状態のパネルを用意する
        val missingMemos = _memos.value.keys
            .map { PanelIds.memoPanelId(it) }
            .filter { id -> known.none { it.id == id } }
            .mapIndexed { i, id -> memoPanelAt(id, i).copy(isOpen = false, zOrder = Int.MIN_VALUE) }
        // ウィジェットも同じ（もう一方の向きで置いたものは閉じた状態で用意）
        val missingWidgets = _widgets.value
            .map { PanelIds.widgetPanelId(it.appWidgetId) }
            .filter { id -> known.none { it.id == id } }
            .mapIndexed { i, id -> widgetPanelAt(id, i).copy(isOpen = false, zOrder = Int.MIN_VALUE) }
        return known + missing + missingMemos + missingWidgets
    }

    /** 6.1 の制限（最小サイズ・タイトルバーが最低 48dp は画面内）に収まるよう補正する */
    private fun clamp(p: PanelState): PanelState = clampTo(p, screenWidth, screenHeight)

    /** clamp を、画面の幅 [w]・高さ [h] を指定して行う（もう一方の向きの配置を作るとき用。v0.27.0〜） */
    private fun clampTo(p: PanelState, w: Float, h: Float): PanelState {
        if (w <= 0f || h <= 0f) return p
        val width = p.widthDp.coerceIn(PanelMetrics.MIN_WIDTH, max(PanelMetrics.MIN_WIDTH, w))
        val height = p.heightDp.coerceIn(PanelMetrics.MIN_HEIGHT, max(PanelMetrics.MIN_HEIGHT, h))
        val x = p.xDp.coerceIn(PanelMetrics.MIN_VISIBLE - width, w - PanelMetrics.MIN_VISIBLE)
        val y = p.yDp.coerceIn(0f, max(0f, h - PanelMetrics.TITLE_BAR_HEIGHT))
        return p.copy(xDp = x, yDp = y, widthDp = width, heightDp = height)
    }

    /** その向きの画面の大きさ（今の向きならそのまま、逆なら幅と高さを入れ替えたもの） */
    private fun dimsFor(land: Boolean): Pair<Float, Float> =
        if (land == landscape) screenWidth to screenHeight else screenHeight to screenWidth

    /** 重なり順を 0,1,2… に振り直す（相対順は維持） */
    private fun normalizeZ(list: List<PanelState>): List<PanelState> {
        val order = list.sortedBy { it.zOrder }.map { it.id }
        return list.map { it.copy(zOrder = order.indexOf(it.id)) }
    }

    /** 現在フォーカス中（開いている中で最前面）のパネルID */
    fun focusedId(list: List<PanelState> = _panels.value): String? =
        list.filter { it.isOpen }.maxByOrNull { it.zOrder }?.id

    private inline fun update(id: String, transform: (PanelState) -> PanelState) {
        _panels.value = _panels.value.map { if (it.id == id) transform(it) else it }
    }

    /** 最前面に持ってくる */
    private fun bringToFront(id: String) {
        val top = _panels.value.maxOfOrNull { it.zOrder } ?: 0
        update(id) { it.copy(zOrder = top + 1) }
        _panels.value = normalizeZ(_panels.value)
    }

    /** パネルを開く（開いていれば最前面に出すだけ） */
    fun openPanel(id: String) {
        if (!loaded || _panels.value.none { it.id == id }) return
        if (_panels.value.firstOrNull { it.id == id }?.isOpen == false) playSound(UiSoundEvent.OPEN)
        update(id) { clamp(it.copy(isOpen = true)) }
        bringToFront(id)
        persist()
    }

    /** パネルにフォーカスする（タッチ時） */
    fun focusPanel(id: String) {
        if (!loaded || focusedId() == id) return
        bringToFront(id)
        persist()
    }

    /** パネルを閉じる。フォーカスは次に新しくアクティブ化されたパネルへ自動的に移る */
    fun closePanel(id: String): Boolean {
        if (!loaded) return false
        // 位置またはサイズを固定しているパネルは閉じない
        if (isLocked(id)) return false
        // 空のメモは閉じたら削除する
        if (PanelIds.isMemo(id)) {
            val memo = _memos.value[PanelIds.memoIdOf(id)]
            if (memo == null || memo.text.isBlank()) {
                deleteMemo(PanelIds.memoIdOf(id))
                return true
            }
        }
        update(id) { it.copy(isOpen = false) }
        persist()
        playSound(UiSoundEvent.CLOSE)
        return true
    }

    /** 位置またはサイズを固定しているか（固定中は閉じられない） */
    fun isLocked(id: String): Boolean =
        _panels.value.firstOrNull { it.id == id }?.let { it.positionLocked || it.sizeLocked } == true

    /** フォーカス中のパネルを閉じる（固定中なら何もしない） */
    fun closeFocused() {
        focusedId()?.let { closePanel(it) }
    }

    /** 固定していないパネルをすべて閉じる */
    fun closeAll() {
        if (!loaded) return
        _panels.value.filter { it.isOpen }.forEach { closePanel(it.id) }
    }

    /** ドラッグ中の移動（保存はドラッグ終了時） */
    fun movePanelBy(id: String, dxDp: Float, dyDp: Float) {
        _dragging.value = true
        update(id) { p ->
            if (p.positionLocked) return@update p
            if (!settings.value.snapEnabled) return@update clamp(p.copy(xDp = p.xDp + dxDp, yDp = p.yDp + dyDp))
            // スナップ中：指の動きを積み上げた位置をグリッドに合わせて表示
            val raw = rawFor(p).let { it.copy(xDp = it.xDp + dxDp, yDp = it.yDp + dyDp) }
            dragRaw = raw
            clamp(p.copy(xDp = snap(raw.xDp), yDp = snap(raw.yDp)))
        }
    }

    /** ドラッグ中のリサイズ（保存はドラッグ終了時） */
    fun resizePanelBy(id: String, dwDp: Float, dhDp: Float) {
        _dragging.value = true
        update(id) { p ->
            if (p.sizeLocked) return@update p
            if (!settings.value.snapEnabled) return@update clamp(p.copy(widthDp = p.widthDp + dwDp, heightDp = p.heightDp + dhDp))
            // スナップ中：右端・下端がグリッドに乗るようにする
            val raw = rawFor(p).let { it.copy(widthDp = it.widthDp + dwDp, heightDp = it.heightDp + dhDp) }
            dragRaw = raw
            clamp(p.copy(widthDp = snap(p.xDp + raw.widthDp) - p.xDp, heightDp = snap(p.yDp + raw.heightDp) - p.yDp))
        }
    }

    /** スナップ中のドラッグの基準（同じパネルのドラッグ中なら積み上げた値、そうでなければ今の値） */
    private fun rawFor(p: PanelState): PanelState = dragRaw?.takeIf { it.id == p.id } ?: p

    /** グリッドに合わせる */
    private fun snap(v: Float): Float {
        val g = settings.value.gridSizeDp.toFloat()
        return Math.round(v / g) * g
    }

    /** 開いているパネルをすべてグリッドに揃える（固定中の位置・サイズはそのまま） */
    fun alignAllToGrid() {
        if (!loaded) return
        _panels.value = _panels.value.map { p ->
            var q = p
            if (!p.positionLocked) q = q.copy(xDp = snap(q.xDp), yDp = snap(q.yDp))
            if (!p.sizeLocked) q = q.copy(widthDp = snap(q.xDp + q.widthDp) - q.xDp, heightDp = snap(q.yDp + q.heightDp) - q.yDp)
            clamp(q)
        }
        persist()
    }

    /** 位置の固定を切り替える */
    fun toggleLockPosition(id: String) {
        update(id) { it.copy(positionLocked = !it.positionLocked) }
        persist()
    }

    /** サイズの固定を切り替える */
    fun toggleLockSize(id: String) {
        update(id) { it.copy(sizeLocked = !it.sizeLocked) }
        persist()
    }

    /** ドラッグ終了時に保存 */
    fun onDragEnd() {
        dragRaw = null
        _dragging.value = false
        persist()
    }

    /** 今の向きのパネル配置を初回起動時の状態に戻す（メモは閉じた状態で残す） */
    fun resetLayout() {
        if (!loaded) return
        val memoPanels = _panels.value.filter { PanelIds.isMemo(it.id) }.mapIndexed { i, p ->
            memoPanelAt(p.id, i).copy(isOpen = false, zOrder = -1)
        }
        val widgetPanels = _panels.value.filter { PanelIds.isWidget(it.id) }.mapIndexed { i, p ->
            widgetPanelAt(p.id, i).copy(isOpen = false, zOrder = -1)
        }
        _panels.value = normalizeZ(defaultLayout() + memoPanels + widgetPanels)
        persist()
    }

    private fun persist() {
        if (!loaded) return
        // 保存先の向きと内容は呼び出した時点のもの（保存中に回転しても取り違えない）
        val land = landscape
        val page = currentPage
        val list = _panels.value
        layouts[page to land] = list
        viewModelScope.launch {
            // 連続保存の順序を保つため直列化する
            saveMutex.withLock { panelRepository.save(page, land, list) }
        }
    }

    // ---- ページ（v0.25.0〜） ----

    /**
     * ページを切り替える（範囲外は何もしない）。今の配置を残してから、そのページの配置を出す。
     * 初めて開く向きはもう一方の向きの配置を引き継ぎ、どちらも無ければ初期配置にする
     */
    fun switchPage(target: Int): Boolean {
        if (!loaded) return false
        val info = _pages.value
        if (target !in 0 until info.count || target == info.current) return false
        layouts[info.current to landscape] = _panels.value
        dragRaw = null
        _dragging.value = false
        _pages.value = info.copy(current = target)
        _panels.value = layoutFor(layouts[target to landscape], layouts[target to !landscape])
        refreshFavoriteScope(autoSelect = true)
        persist()
        savePages()
        return true
    }

    /** 次のページ（最後のページなら何もしない。端で一周はしない） */
    fun nextPage(): Boolean = switchPage(currentPage + 1)

    /** 前のページ（最初のページなら何もしない） */
    fun prevPage(): Boolean = switchPage(currentPage - 1)

    /** ページを最後に足して、そのページに切り替える。足したページは初期配置（ターミナルだけ開いた状態）から始まる */
    fun addPage(): Boolean {
        if (!loaded) return false
        val info = _pages.value
        if (info.count >= PanelRepository.MAX_PAGES) return false
        layouts[info.count to false] = null
        layouts[info.count to true] = null
        _pages.value = info.copy(count = info.count + 1)
        switchPage(info.count)
        return true
    }

    /**
     * ページを消す（1 ページしか無いときは消さない）。後ろのページは 1 つずつ前に詰める。
     * ページ専用のお気に入りも一緒に消す（共通のお気に入りはそのまま）
     */
    fun deletePage(index: Int): Boolean {
        if (!loaded) return false
        val info = _pages.value
        if (info.count <= 1 || index !in 0 until info.count) return false
        layouts[info.current to landscape] = _panels.value
        // 配置を前に詰める
        for (page in index until info.count - 1) {
            layouts[page to false] = layouts[page + 1 to false]
            layouts[page to true] = layouts[page + 1 to true]
        }
        layouts.remove(info.count - 1 to false)
        layouts.remove(info.count - 1 to true)
        // ページ専用のお気に入りも前に詰める
        _pageFavorites.value = _pageFavorites.value
            .filterKeys { it != index }
            .mapKeys { (k, _) -> if (k > index) k - 1 else k }
        val newCount = info.count - 1
        val newCurrent = when {
            info.current > index -> info.current - 1
            info.current == index -> index.coerceAtMost(newCount - 1)
            else -> info.current
        }
        _pages.value = PageInfo(newCurrent, newCount)
        dragRaw = null
        _dragging.value = false
        _panels.value = layoutFor(layouts[newCurrent to landscape], layouts[newCurrent to !landscape])
        refreshFavoriteScope(autoSelect = true)
        // まとめて書き直す（消したページ以降と、最後のページだったキー）
        val snapshot = (index until info.count).flatMap { page ->
            listOf(false, true).map { land -> Triple(page, land, if (page < newCount) layouts[page to land] else null) }
        }
        val favs = _pageFavorites.value
        viewModelScope.launch {
            saveMutex.withLock {
                snapshot.forEach { (page, land, list) -> panelRepository.save(page, land, list) }
                panelRepository.savePageFavorites(favs)
            }
        }
        persist()
        savePages()
        return true
    }

    /** 今のページを消す */
    fun deleteCurrentPage(): Boolean = deletePage(currentPage)

    private fun savePages() {
        val info = _pages.value
        viewModelScope.launch { saveMutex.withLock { panelRepository.savePages(info.count, info.current) } }
    }

    /** ターミナルの page コマンド */
    private fun pageCommand(args: String?): String {
        val parts = args?.trim()?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }.orEmpty()
        fun now() = "page ${currentPage + 1}/${_pages.value.count}"
        if (!loaded) return "page: 読み込み中です"
        return when (parts.firstOrNull()?.lowercase()) {
            null -> now()
            "next", "n" -> if (nextPage()) now() else "page: 最後のページです（${now()}）"
            "prev", "p" -> if (prevPage()) now() else "page: 最初のページです（${now()}）"
            "add", "new" -> if (addPage()) "ページを足しました（${now()}）" else "page: ページは ${PanelRepository.MAX_PAGES} つまでです"
            "del", "rm", "delete" -> {
                val n = parts.getOrNull(1)?.toIntOrNull()
                val index = if (n != null) n - 1 else currentPage
                when {
                    _pages.value.count <= 1 -> "page: 1 ページしか無いので消せません"
                    index !in 0 until _pages.value.count -> "page: ${parts[1]} ページはありません（1〜${_pages.value.count}）"
                    deletePage(index) -> "${index + 1} ページを消しました（${now()}）"
                    else -> "page: 消せませんでした"
                }
            }
            else -> {
                val n = parts[0].toIntOrNull() ?: return "page: 使い方 page [番号|next|prev|add|del 番号]"
                when {
                    n - 1 == currentPage -> now()
                    switchPage(n - 1) -> now()
                    else -> "page: $n ページはありません（1〜${_pages.value.count}）"
                }
            }
        }
    }

    // ---- メモ ----

    /** メモパネルの初期配置（少しずつずらして重ねる） */
    private fun memoPanelAt(panelId: String, index: Int): PanelState {
        val width = min(screenWidth - 32f, 240f)
        val offset = (index % 6) * 18f
        return clamp(
            PanelState(
                id = panelId,
                xDp = (screenWidth - width) / 2f - 40f + offset,
                yDp = screenHeight * 0.18f + offset,
                widthDp = width,
                heightDp = 200f,
                isOpen = true,
                zOrder = -1
            )
        )
    }

    /**
     * 新しく開くパネル（メモ・ウィジェット）を、開いているパネルとなるべく重ならない場所へ移す（v0.21.1〜）。
     * 画面を 16dp 刻みで調べ、重なる面積が最小の位置を選ぶ（同じなら元の位置に近い方）。
     * 以前は画面の中央付近に決め打ちで置いていたため、ほかのパネルの上に重なっていた。
     * どこにも空きが無いときは、いちばん重なりの少ない位置になる。
     */
    private fun inFreeSpot(p: PanelState): PanelState {
        if (screenWidth <= 0f || screenHeight <= 0f) return p
        val open = _panels.value.filter { it.isOpen && it.id != p.id }
        val left = insetLeft
        val top = if (insetTop > 0f) insetTop else 0f
        val maxX = screenWidth - insetRight - p.widthDp
        val maxY = screenHeight - insetBottom - p.heightDp
        if (maxX < left || maxY < top) return p
        // 2 つの矩形が重なる面積
        fun overlap(x: Float, y: Float): Float = open.sumOf { o ->
            val w = min(x + p.widthDp, o.xDp + o.widthDp) - max(x, o.xDp)
            val h = min(y + p.heightDp, o.yDp + o.heightDp) - max(y, o.yDp)
            if (w > 0f && h > 0f) (w * h).toDouble() else 0.0
        }.toFloat()
        var bestX = p.xDp
        var bestY = p.yDp
        var bestArea = overlap(p.xDp, p.yDp)
        var bestDist = 0f
        if (bestArea <= 0f) return p
        val step = 16f
        var y = top
        while (y <= maxY) {
            var x = left
            while (x <= maxX) {
                val area = overlap(x, y)
                val dist = abs(x - p.xDp) + abs(y - p.yDp)
                if (area < bestArea || (area == bestArea && dist < bestDist)) {
                    bestArea = area; bestDist = dist; bestX = x; bestY = y
                }
                x += step
            }
            y += step
        }
        return clamp(p.copy(xDp = bestX, yDp = bestY))
    }

    /** 新しいメモを作ってパネルを開く */
    fun newMemo(text: String = "") {
        if (!loaded) return
        val now = System.currentTimeMillis()
        val memo = Memo(UUID.randomUUID().toString().take(8), text, now, now)
        _memos.value = _memos.value + (memo.id to memo)
        val panelId = PanelIds.memoPanelId(memo.id)
        val count = _panels.value.count { PanelIds.isMemo(it.id) }
        _panels.value = _panels.value + inFreeSpot(memoPanelAt(panelId, count))
        bringToFront(panelId)
        saveMemosNow()
        persist()
    }

    /** メモ本文の編集（保存は少し待ってまとめて行う） */
    fun editMemo(memoId: String, text: String) {
        val memo = _memos.value[memoId] ?: return
        if (memo.text == text) return
        _memos.value = _memos.value + (memoId to memo.copy(text = text, updatedAt = System.currentTimeMillis()))
        memoSaveJob?.cancel()
        memoSaveJob = viewModelScope.launch {
            delay(500)
            memoRepository.save(_memos.value.values.toList())
        }
    }

    /** メモを削除し、パネルも取り除く */
    fun deleteMemo(memoId: String) {
        _memos.value = _memos.value - memoId
        _panels.value = normalizeZ(_panels.value.filterNot { it.id == PanelIds.memoPanelId(memoId) })
        saveMemosNow()
        persist()
    }

    private fun saveMemosNow() {
        memoSaveJob?.cancel()
        memoSaveJob = viewModelScope.launch { memoRepository.save(_memos.value.values.toList()) }
    }

    // ---- ウィジェット（v0.20.0〜） ----

    val widgetRepository = WidgetRepository(application)
    private val _widgets = MutableStateFlow<List<PlacedWidget>>(emptyList())
    val widgets: StateFlow<List<PlacedWidget>> = _widgets.asStateFlow()

    /** 追加の途中（許可・設定画面の結果待ち）のウィジェット */
    private var pendingWidget: Pair<Int, WidgetChoice>? = null

    fun widgetChoices(): List<WidgetChoice> = widgetRepository.choices()

    /** ウィジェットパネルの初期配置（少しずつずらして重ねる） */
    private fun widgetPanelAt(panelId: String, index: Int): PanelState {
        val width = min(screenWidth - 32f, 300f)
        val offset = (index % 6) * 18f
        return clamp(
            PanelState(
                id = panelId,
                xDp = (screenWidth - width) / 2f + 30f + offset,
                yDp = screenHeight * 0.16f + offset,
                widthDp = width,
                heightDp = 200f,
                isOpen = true,
                zOrder = -1
            )
        )
    }

    /**
     * ウィジェットを追加し始める。戻り値は次にすること：
     * Added = そのまま置けた / NeedBind = 許可画面を出す（Intent 付き）/ NeedConfigure = 設定画面を出す / Failed = 失敗
     */
    sealed class WidgetStep {
        object Added : WidgetStep()
        data class NeedBind(val intent: Intent) : WidgetStep()
        data class NeedConfigure(val appWidgetId: Int) : WidgetStep()
        data class Failed(val message: String) : WidgetStep()
    }

    fun beginAddWidget(choice: WidgetChoice): WidgetStep {
        if (!loaded) return WidgetStep.Failed("not ready")
        if (_widgets.value.size >= WidgetRepository.MAX_WIDGETS) return WidgetStep.Failed("これ以上置けません（${WidgetRepository.MAX_WIDGETS} 個まで）")
        cancelPendingWidget()
        val id = runCatching { widgetRepository.host.allocateAppWidgetId() }.getOrElse { return WidgetStep.Failed("ウィジェットを用意できませんでした") }
        pendingWidget = id to choice
        val bound = runCatching {
            widgetRepository.manager.bindAppWidgetIdIfAllowed(id, choice.info.profile, choice.info.provider, null)
        }.getOrDefault(false)
        if (!bound) {
            val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, choice.info.provider)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, choice.info.profile)
            }
            return WidgetStep.NeedBind(intent)
        }
        return afterBind()
    }

    /** 許可画面から戻ったとき */
    fun onWidgetBindResult(ok: Boolean): WidgetStep {
        if (pendingWidget == null) return WidgetStep.Failed("")
        if (!ok) {
            cancelPendingWidget()
            return WidgetStep.Failed("許可されなかったので追加をやめました")
        }
        return afterBind()
    }

    private fun afterBind(): WidgetStep {
        val (id, choice) = pendingWidget ?: return WidgetStep.Failed("")
        // 設定画面があるウィジェットは、先に設定してもらう（設定を省けるものはとばす）
        val info = widgetRepository.info(id) ?: choice.info
        val optional = (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
        if (info.configure != null && !optional) return WidgetStep.NeedConfigure(id)
        finishAddWidget()
        return WidgetStep.Added
    }

    /** 設定画面から戻ったとき（ok = 設定が終わった） */
    fun onWidgetConfigureResult(ok: Boolean) {
        if (pendingWidget == null) return
        if (ok) finishAddWidget() else {
            cancelPendingWidget()
            showToast("widget: cancelled")
        }
    }

    /** 置き終わり：一覧に足してパネルを開く */
    fun finishAddWidget() {
        val (id, choice) = pendingWidget ?: return
        pendingWidget = null
        val placed = PlacedWidget(id, choice.info.provider.flattenToString(), choice.label)
        _widgets.value = _widgets.value + placed
        viewModelScope.launch { widgetRepository.save(_widgets.value) }
        val panelId = PanelIds.widgetPanelId(id)
        val count = _panels.value.count { PanelIds.isWidget(it.id) }
        _panels.value = _panels.value + inFreeSpot(widgetPanelAt(panelId, count))
        bringToFront(panelId)
        persist()
    }

    private fun cancelPendingWidget() {
        val (id, _) = pendingWidget ?: return
        pendingWidget = null
        runCatching { widgetRepository.host.deleteAppWidgetId(id) }
    }

    /** 置いたウィジェットを消す（パネルも取り除く） */
    fun deleteWidget(appWidgetId: Int) {
        runCatching { widgetRepository.host.deleteAppWidgetId(appWidgetId) }
        _widgets.value = _widgets.value.filterNot { it.appWidgetId == appWidgetId }
        viewModelScope.launch { widgetRepository.save(_widgets.value) }
        _panels.value = normalizeZ(_panels.value.filterNot { it.id == PanelIds.widgetPanelId(appWidgetId) })
        persist()
    }

    fun openWidget(appWidgetId: Int) = openPanel(PanelIds.widgetPanelId(appWidgetId))

    /** 画面に出ている間だけウィジェットの更新を受け取る（MainActivity の onStart / onStop から） */
    fun startWidgets() = widgetRepository.startListening()
    fun stopWidgets() = widgetRepository.stopListening()

    // ---- ジェスチャー ----

    /** ジェスチャー検出時に、割り当てられたアクションを実行する */
    fun onGesture(type: GestureType) {
        perform(settings.value.gestures[type] ?: GestureAction.NONE, settings.value.gestureCommands[type])
    }

    /** タッチパッドのジェスチャー：タッチパッド用の割り当てを実行し、実行したアクションを返す（表示用） */
    fun onPadGesture(type: GestureType): GestureAction {
        val action = settings.value.padGestures[type] ?: GestureAction.NONE
        perform(action, settings.value.padGestureCommands[type])
        return action
    }

    /**
     * ジェスチャーに割り当てたコマンドを実行する（v0.27.0〜）。
     * ターミナルと同じように動くが、入力履歴には残さない。結果の最後の 1 行をトーストで出す
     */
    private fun runGestureCommand(command: String?) {
        val text = command?.trim().orEmpty()
        if (text.isEmpty()) {
            showToast("run command: 設定でコマンドを入れてください")
            return
        }
        terminal.runQuiet(text)?.let { showToast(it) }
    }

    private fun perform(action: GestureAction, command: String? = null) {
        when (action) {
            GestureAction.NONE -> Unit
            GestureAction.OPEN_TERMINAL -> openPanel(PanelIds.TERMINAL)
            GestureAction.OPEN_DRAWER -> openPanel(PanelIds.DRAWER)
            GestureAction.OPEN_SETTINGS -> openPanel(PanelIds.SETTINGS)
            GestureAction.OPEN_MEDIA -> openPanel(PanelIds.MEDIA)
            GestureAction.OPEN_SCHEDULE -> openPanel(PanelIds.SCHEDULE)
            GestureAction.OPEN_HISTORY -> openPanel(PanelIds.HISTORY)
            GestureAction.OPEN_CLOCK -> openPanel(PanelIds.CLOCK)
            GestureAction.OPEN_CALENDAR -> openPanel(PanelIds.CALENDAR)
            GestureAction.OPEN_STATUS -> openPanel(PanelIds.STATUS)
            GestureAction.OPEN_NETWORK -> openPanel(PanelIds.NETWORK)
            GestureAction.OPEN_FAVORITES -> openPanel(PanelIds.FAVORITES)
            GestureAction.OPEN_PAD -> openPanel(PanelIds.PAD)
            GestureAction.OPEN_SOUND -> openPanel(PanelIds.SOUND)
            GestureAction.OPEN_HELP -> openPanel(PanelIds.HELP)
            GestureAction.OPEN_PATTERN -> openPanel(PanelIds.PATTERN)
            GestureAction.OPEN_HTML -> openPanel(PanelIds.HTML)
            GestureAction.OPEN_COMPASS -> openPanel(PanelIds.COMPASS)
            GestureAction.OPEN_SPEED -> openPanel(PanelIds.SPEED)
            GestureAction.OPEN_HEADING -> openPanel(PanelIds.HEADING)
            GestureAction.OPEN_GAMES -> openPanel(PanelIds.GAMES)
            GestureAction.OPEN_WEATHER -> openPanel(PanelIds.WEATHER)
            GestureAction.OPEN_TRACK -> openPanel(PanelIds.TRACK)
            GestureAction.OPEN_VIDEO -> openPanel(PanelIds.VIDEO)
            GestureAction.OPEN_HIDDEN -> openPanel(PanelIds.HIDDEN)
            GestureAction.OPEN_DRIVES -> openPanel(PanelIds.DRIVES)
            GestureAction.OPEN_WIDGETS -> openPanel(PanelIds.WIDGETS)
            GestureAction.LAYOUT_DASH -> applyDashboard()
            GestureAction.LAYOUT_NEXT_PRESET -> showToast(applyNextPreset())
            GestureAction.PAGE_NEXT -> nextPage()
            GestureAction.PAGE_PREV -> prevPage()
            GestureAction.ROTATE_TOGGLE -> showToast(rotate("toggle"))
            GestureAction.ROTATE_LANDSCAPE -> showToast(rotate("landscape"))
            GestureAction.ROTATE_PORTRAIT -> showToast(rotate("portrait"))
            GestureAction.ROTATE_AUTO -> showToast(rotate("auto"))
            GestureAction.MEDIA_PLAY_PAUSE -> mediaRepository.playPause()
            GestureAction.MEDIA_NEXT -> mediaRepository.next()
            GestureAction.MEDIA_PREVIOUS -> mediaRepository.previous()
            GestureAction.LIGHT_TOGGLE -> { torch.set(!torch.isOn.value) }
            GestureAction.ASSIST -> { launchAssist() }
            GestureAction.NEW_MEMO -> newMemo()
            GestureAction.RUN_COMMAND -> runGestureCommand(command)
            GestureAction.CLOSE_FOCUSED -> closeFocused()
            GestureAction.CLOSE_ALL -> closeAll()
        }
    }

    // ---- 設定 ----

    fun setBlurEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setBlurEnabled(enabled) }
    fun setBlurRadius(dp: Float) = viewModelScope.launch { settingsRepository.setBlurRadius(dp) }
    fun setSmoke(percent: Float) = viewModelScope.launch { settingsRepository.setSmoke(percent) }
    fun setScheduleDays(days: Int) = viewModelScope.launch { settingsRepository.setScheduleDays(days) }
    fun setAppearance(a: Appearance) = viewModelScope.launch { settingsRepository.setAppearance(a) }
    fun setMediaSettings(m: MediaSettings) = viewModelScope.launch { settingsRepository.setMediaSettings(m) }

    fun setGestureAction(type: GestureType, action: GestureAction) = viewModelScope.launch {
        settingsRepository.setGestures(settings.value.gestures + (type to action))
    }

    fun resetGestures() = viewModelScope.launch {
        settingsRepository.setGestures(GestureType.defaultMapping())
    }

    fun setPadGestureAction(type: GestureType, action: GestureAction) = viewModelScope.launch {
        settingsRepository.setPadGestures(settings.value.padGestures + (type to action))
    }

    fun resetPadGestures() = viewModelScope.launch {
        settingsRepository.setPadGestures(GestureType.defaultPadMapping())
    }

    fun setSnap(enabled: Boolean) = viewModelScope.launch { settingsRepository.setSnap(enabled) }
    fun setGridSize(dp: Int) = viewModelScope.launch { settingsRepository.setGridSize(dp) }
    fun setOrientation(mode: ScreenOrientation) = viewModelScope.launch { settingsRepository.setOrientation(mode) }

    /**
     * 画面の向きを変える（ジェスチャー・Pad・rotate コマンドから。v0.21.0〜）。
     * mode：auto / landscape / portrait / toggle（横に固定 ⇔ 縦に固定。自動のときは今の向きと逆の固定にする）、null なら今の状態を返すだけ
     */
    fun rotate(mode: String?): String {
        val current = rawSettings.value.orientation
        val next = when (mode) {
            null -> return "rotate: ${current.id}（${current.label}）"
            "auto" -> ScreenOrientation.AUTO
            "landscape" -> ScreenOrientation.LANDSCAPE
            "portrait" -> ScreenOrientation.PORTRAIT
            "toggle" -> when (current) {
                ScreenOrientation.LANDSCAPE -> ScreenOrientation.PORTRAIT
                ScreenOrientation.PORTRAIT -> ScreenOrientation.LANDSCAPE
                ScreenOrientation.AUTO -> if (landscape) ScreenOrientation.PORTRAIT else ScreenOrientation.LANDSCAPE
            }
            else -> return "usage: rotate [auto|land|port|toggle]"
        }
        setOrientation(next)
        return "rotate: ${next.id}（${next.label}）"
    }

    fun toggleFavoritesGrid() = viewModelScope.launch {
        settingsRepository.setFavoritesGrid(!settings.value.favoritesGrid)
    }

    // ---- アプリ・履歴 ----

    /** アプリを起動し、起動履歴に記録する */
    fun launchApp(app: AppEntry): Boolean {
        val ok = appRepository.launch(app)
        if (ok) {
            playSound(UiSoundEvent.LAUNCH)
            val record = LaunchRecord(app.key, app.label, System.currentTimeMillis())
            // 同じアプリは最新の1件だけ残す
            _launchHistory.value = (listOf(record) + _launchHistory.value.filterNot { it.appKey == app.key })
                .take(HistoryRepository.MAX_LAUNCHES)
            // 回数を数えるための記録（1回ごと）
            _launchLog.value = (listOf(LaunchEvent(app.key, record.time)) + _launchLog.value)
                .take(HistoryRepository.MAX_LAUNCH_EVENTS)
            viewModelScope.launch {
                historyRepository.saveLaunches(_launchHistory.value)
                historyRepository.saveLaunchLog(_launchLog.value)
            }
        }
        return ok
    }

    /**
     * YouTube の URL（または共有された文字列）を動画パネルで流す（v0.17.0〜）。
     * 読めない文字列なら false
     */
    fun playVideo(text: String): Boolean {
        val ref = VideoRepository.parse(text) ?: return false
        _videoRequest.value = VideoRequest(ref, true, ++videoSeq)
        val old = _recentVideos.value.firstOrNull { it.ref.id == ref.id }
        _recentVideos.value = (listOf(RecentVideo(ref, old?.title.orEmpty(), System.currentTimeMillis())) +
            _recentVideos.value.filterNot { it.ref.id == ref.id }).take(VideoRepository.MAX_RECENT)
        viewModelScope.launch { videoRepository.saveRecent(_recentVideos.value) }
        openPanel(PanelIds.VIDEO)
        // タイトルがまだ無ければ取りに行く
        if (old?.title.isNullOrEmpty()) {
            viewModelScope.launch {
                val title = videoRepository.fetchTitle(ref) ?: return@launch
                _recentVideos.value = _recentVideos.value.map { if (it.ref.id == ref.id) it.copy(title = title) else it }
                videoRepository.saveRecent(_recentVideos.value)
            }
        }
        return true
    }

    // ---- 画面プリセット ----

    /** プリセット名を整える（前後の空白を取り、長すぎる分を切る）。空なら null */
    private fun cleanPresetName(name: String): String? =
        name.trim().take(PresetRepository.MAX_NAME).ifEmpty { null }

    /**
     * 今の配置をプリセットとして保存する。同じ名前があれば上書き。
     * 戻り値は結果のメッセージ（ターミナル・設定の表示用）
     */
    fun savePreset(name: String): String {
        if (!loaded) return "not ready"
        val clean = cleanPresetName(name) ?: return "name is empty"
        val list = _presets.value
        val exists = list.any { it.name == clean }
        if (!exists && list.size >= PresetRepository.MAX_PRESETS) return "too many presets (max ${PresetRepository.MAX_PRESETS})"
        val preset = capturePreset(clean, landscape)
        // 上書きのときは元の順番の場所に置く
        _presets.value = if (exists) list.map { if (it.name == clean) preset else it } else list + preset
        lastPresetName = clean
        savePresets()
        return if (exists) "preset updated: $clean" else "preset saved: $clean"
    }

    /**
     * 今の配置を、その向き [land] の全ページ分まとめて写し取る（v0.27.0〜。プリセット保存と車モードの「元の配置」に使う）。
     * panels には今のページ（その向き）の配置を入れておく（v0.26.0 までの読み方でも今のページは戻せるように）
     */
    private fun capturePreset(name: String, land: Boolean): LayoutPreset {
        // 今のページの最新の配置を反映してから写す
        layouts[currentPage to landscape] = _panels.value
        val (w, h) = dimsFor(land)
        val pages = (0 until _pages.value.count).map { layouts[it to land] }
        return LayoutPreset(
            name = name,
            landscape = land,
            screenWidthDp = w,
            screenHeightDp = h,
            panels = layouts[currentPage to land] ?: _panels.value,
            savedAt = System.currentTimeMillis(),
            pages = pages
        )
    }

    /**
     * プリセットを呼び出す。プリセットにあるパネルはその位置・サイズ・開閉・固定にし、
     * プリセットに無いパネル（後から作ったメモなど）は閉じる。消したメモはとばす。
     * 保存したときと画面の大きさが違えば、位置とサイズを比率で合わせる。
     * v0.27.0〜：全ページ分を保存したプリセットは、全ページに当てはめる（足りないページは足す。多いページはそのまま）
     */
    fun applyPreset(name: String): String {
        if (!loaded) return "not ready"
        val preset = _presets.value.firstOrNull { it.name == name.trim() }
            ?: _presets.value.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
            ?: return "no such preset: ${name.trim()}"
        val scaled = applyLayout(preset, landscape)
        lastPresetName = preset.name
        val pages = if (preset.pages.size > 1) " / ${preset.pages.size} pages" else ""
        return if (scaled) "preset: ${preset.name}$pages (resized to this screen)" else "preset: ${preset.name}$pages"
    }

    /** 保存した 1 ページ分 [saved] を、今あるパネル [existing] に当てはめる（無いパネルは閉じる） */
    private fun fitLayout(
        saved: List<PanelState>, existing: List<PanelState>,
        sx: Float, sy: Float, w: Float, h: Float
    ): List<PanelState> {
        val byId = saved.associateBy { it.id }
        return normalizeZ(existing.map { p ->
            val s = byId[p.id] ?: return@map p.copy(isOpen = false)
            clampTo(
                p.copy(
                    xDp = s.xDp * sx,
                    yDp = s.yDp * sy,
                    widthDp = s.widthDp * sx,
                    heightDp = s.heightDp * sy,
                    isOpen = s.isOpen,
                    zOrder = s.zOrder,
                    positionLocked = s.positionLocked,
                    sizeLocked = s.sizeLocked
                ),
                w, h
            )
        })
    }

    /**
     * 配置をそのまま当てはめる（プリセット呼び出しと、車モード）。戻り値は比率で合わせたか。
     * [targetLand]：どちらの向きの配置に入れるか（今と逆の向きなら、回したときに出る）。
     * [exactPages]：true なら、ページの数もプリセットと同じにする（車モードで元に戻すとき）
     */
    private fun applyLayout(preset: LayoutPreset, targetLand: Boolean, exactPages: Boolean = false): Boolean {
        val (w, h) = dimsFor(targetLand)
        val sx = if (preset.screenWidthDp > 0f && w > 0f) w / preset.screenWidthDp else 1f
        val sy = if (preset.screenHeightDp > 0f && h > 0f) h / preset.screenHeightDp else 1f
        val scaled = abs(sx - 1f) > 0.01f || abs(sy - 1f) > 0.01f
        // 今のページの最新の配置を反映しておく
        layouts[currentPage to landscape] = _panels.value

        // 当てはめるページ：全ページ分のプリセットならページ番号どおり、古いプリセットは今のページだけ
        val targets: Map<Int, List<PanelState>?> = if (preset.pages.isEmpty()) {
            mapOf(currentPage to preset.panels)
        } else {
            preset.pages.take(PanelRepository.MAX_PAGES).withIndex().associate { it.index to it.value }
        }
        // ページが足りなければ足す（元に戻すときは、多い分も消してプリセットと同じ数にする）
        val info = _pages.value
        val wanted = (targets.keys.maxOrNull() ?: 0) + 1
        val newCount = if (exactPages && preset.pages.isNotEmpty()) wanted else max(info.count, wanted)
        if (newCount != info.count) {
            for (page in info.count until newCount) {
                layouts[page to false] = null
                layouts[page to true] = null
            }
            for (page in newCount until info.count) {
                layouts.remove(page to false)
                layouts.remove(page to true)
            }
            _pages.value = PageInfo(info.current.coerceAtMost(newCount - 1), newCount)
        }

        val writes = mutableListOf<Triple<Int, Boolean, List<PanelState>?>>()
        for ((page, saved) in targets) {
            val result = if (saved == null) null else {
                val base = when {
                    page == currentPage && targetLand == landscape -> _panels.value
                    layouts[page to targetLand] != null -> mergeWithDefaults(layouts[page to targetLand]!!)
                    else -> mergeWithDefaults(saved)
                }
                fitLayout(saved, base, sx, sy, w, h)
            }
            layouts[page to targetLand] = result
            writes += Triple(page, targetLand, result)
        }
        // 消したページの保存も消す
        for (page in newCount until info.count) {
            writes += Triple(page, false, null)
            writes += Triple(page, true, null)
        }

        // 今見えている配置を出し直す（今のページが変わっていなくても、ページを減らしたときのために）
        if (targetLand == landscape || newCount != info.count) {
            dragRaw = null
            _dragging.value = false
            _panels.value = layoutFor(layouts[currentPage to landscape], layouts[currentPage to !landscape])
        }
        viewModelScope.launch {
            saveMutex.withLock { writes.forEach { (page, land, list) -> panelRepository.save(page, land, list) } }
        }
        persist()
        if (newCount != info.count) {
            refreshFavoriteScope(autoSelect = true)
            savePages()
        }
        return scaled
    }

    // ================================================================
    // 車で自動プリセット（v0.20.0〜）
    // ================================================================

    private val carModeRepository = CarModeRepository(application)
    private val _carMode = MutableStateFlow(CarMode())
    val carMode: StateFlow<CarMode> = _carMode.asStateFlow()

    fun setCarMode(mode: CarMode) {
        _carMode.value = mode
        viewModelScope.launch { carModeRepository.save(mode) }
    }

    /** ペアリング済みの Bluetooth 機器（名前, アドレス）。権限が無いときは null */
    fun pairedDevices(): List<Pair<String, String>>? {
        if (app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
            adapter.bondedDevices.orEmpty()
                .map { (it.name ?: it.address) to it.address }
                .sortedBy { it.first.lowercase() }
        } catch (_: SecurityException) {
            null
        }
    }

    /** Bluetooth の接続・切断を受け取る（BLUETOOTH_CONNECT の許可が無いと届かない） */
    private val carReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val device: BluetoothDevice = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            }) ?: return
            val mode = _carMode.value
            if (!mode.enabled || mode.deviceAddress.isEmpty() || !device.address.equals(mode.deviceAddress, ignoreCase = true)) return
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> onCarConnected(mode)
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> onCarDisconnected(mode)
            }
        }
    }

    private fun onCarConnected(mode: CarMode) {
        if (!loaded) return
        val preset = _presets.value.firstOrNull { it.name == mode.preset }
        if (preset == null && mode.preset.isNotEmpty()) showToast("car: preset not found (${mode.preset})")
        if (preset == null && !mode.rotateLandscape) return
        // 横に固定するなら、プリセットは横画面の配置に入れる（回ったときに出る）。しないなら今の向き
        val targetLand = if (mode.rotateLandscape) true else landscape
        viewModelScope.launch {
            // 元に戻す用に、つながる前の配置（その向きの全ページ）と向きを残す
            // （すでに残っていれば上書きしない＝つながり直しで車の配置を残さない）
            if (mode.restore && preset != null && carModeRepository.loadSnapshot() == null) {
                carModeRepository.saveSnapshot(capturePreset("(before car)", targetLand))
            }
            if (mode.rotateLandscape && carModeRepository.loadOrientationBefore() == null) {
                carModeRepository.saveOrientationBefore(rawSettings.value.orientation.id)
                setOrientation(ScreenOrientation.LANDSCAPE)
            }
            if (preset != null) {
                applyLayout(preset, targetLand)
                lastPresetName = preset.name
                showToast("car: ${preset.name}")
            }
        }
    }

    private fun onCarDisconnected(mode: CarMode) {
        if (!loaded) return
        viewModelScope.launch {
            // 向きを戻す（横に固定していたときだけ残っている）
            carModeRepository.loadOrientationBefore()?.let { id ->
                carModeRepository.saveOrientationBefore(null)
                setOrientation(ScreenOrientation.fromId(id) ?: ScreenOrientation.AUTO)
            }
            val snapshot = carModeRepository.loadSnapshot() ?: return@launch
            carModeRepository.saveSnapshot(null)
            if (!mode.restore) return@launch
            applyLayout(snapshot, snapshot.landscape, exactPages = true)
            showToast("car: restored")
        }
    }

    /** プリセットを消す */
    fun deletePreset(name: String): String {
        val clean = name.trim()
        val target = _presets.value.firstOrNull { it.name == clean } ?: return "no such preset: $clean"
        _presets.value = _presets.value - target
        if (lastPresetName == target.name) lastPresetName = null
        savePresets()
        return "preset deleted: ${target.name}"
    }

    /** プリセットの名前を変える。同じ名前が既にあれば変えない */
    fun renamePreset(old: String, new: String): String {
        val clean = cleanPresetName(new) ?: return "name is empty"
        if (_presets.value.none { it.name == old }) return "no such preset: $old"
        if (old != clean && _presets.value.any { it.name == clean }) return "already exists: $clean"
        _presets.value = _presets.value.map { if (it.name == old) it.copy(name = clean) else it }
        if (lastPresetName == old) lastPresetName = clean
        savePresets()
        return "renamed: $old -> $clean"
    }

    /**
     * 次のプリセットを呼び出す（ジェスチャー用）。今の向きで保存したものを順番に回す。
     * 今の向きのものが無ければ、全部の中で回す
     */
    fun applyNextPreset(): String {
        val sameOrientation = _presets.value.filter { it.landscape == landscape }
        val pool = sameOrientation.ifEmpty { _presets.value }
        if (pool.isEmpty()) return "no presets"
        val index = pool.indexOfFirst { it.name == lastPresetName }
        val next = pool[(index + 1).mod(pool.size)]
        return applyPreset(next.name)
    }

    // ---- 設定の書き出し・読み込み（v0.20.0〜） ----
    private val backupRepository = BackupRepository(application)

    /** 設定を JSON ファイルに書き出す。結果の文は [onDone] に渡す */
    fun exportSettings(uri: Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            // 書き出す前に、まだ保存していない配置などを書き込んでおく
            persist()
            delay(300)
            onDone(backupRepository.export(uri).message)
        }
    }

    /** 設定ファイルを読み込んで入れ替え、IHL を再起動する */
    fun importSettings(uri: Uri, onDone: (String) -> Unit) {
        viewModelScope.launch {
            val result = backupRepository.import(uri)
            onDone(result.message)
            if (!result.ok) return@launch
            // これ以降は今の状態を保存しない（読み込んだ内容を上書きしないように）
            loaded = false
            showToast(result.message)
            delay(600)
            restartApp()
        }
    }

    /** IHL を起動し直す（読み込んだ設定で作り直すため） */
    private fun restartApp() {
        val app = getApplication<Application>()
        val intent = Intent(app, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        runCatching { app.startActivity(intent) }
        Runtime.getRuntime().exit(0)
    }

    /** 短いメッセージを画面の下に出す（ジェスチャーで呼び出したとき用） */
    private fun showToast(text: String) {
        android.widget.Toast.makeText(getApplication(), text, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun savePresets() {
        val list = _presets.value
        viewModelScope.launch { saveMutex.withLock { presetRepository.save(list) } }
    }

    /**
     * 動画パネルが依頼を流した。パネルを開き直したときに勝手に流れないよう、
     * 頭出しだけの依頼に変える（seq はそのまま。同じ依頼をもう一度読み込ませない）
     */
    fun consumeVideoRequest(seq: Long) {
        val r = _videoRequest.value ?: return
        if (r.seq == seq && r.play) _videoRequest.value = r.copy(play = false)
    }

    fun clearRecentVideos() {
        _recentVideos.value = emptyList()
        viewModelScope.launch { videoRepository.saveRecent(emptyList()) }
    }

    /** 動画を YouTube アプリ（無ければブラウザ）で開く */
    fun openVideoExternally(ref: VideoRef) {
        startActivitySafely(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(ref.watchUrl)))
    }

    fun clearLaunchHistory() {
        _launchHistory.value = emptyList()
        _launchLog.value = emptyList()
        viewModelScope.launch {
            historyRepository.saveLaunches(emptyList())
            historyRepository.saveLaunchLog(emptyList())
        }
    }

    /** ターミナルを開いてコマンドを実行する（履歴パネルから） */
    fun runCommand(command: String) {
        openPanel(PanelIds.TERMINAL)
        terminal.execute(command)
    }

    fun clearCommandHistory() {
        terminal.clearHistory()
        _commandLog.value = emptyList()
        viewModelScope.launch { historyRepository.saveCommandLog(emptyList()) }
    }

    /** 通知を開く（元の通知の操作が使えなければアプリを起動） */
    fun openNotification(record: NotificationRecord) {
        val pi = notificationHistory.contentIntentOf(record)
        if (pi != null && runCatching { PendingIntents.send(app, pi) }.isSuccess) return
        // 隠したアプリの通知からも開けるように、隠す前の一覧から探す
        appRepository.apps.value.firstOrNull { it.component.packageName == record.packageName }?.let { launchApp(it) }
    }

    fun clearNotifications() = notificationHistory.clear()

    suspend fun loadIcon(app: AppEntry, sizePx: Int): ImageBitmap? = appRepository.loadIcon(app, sizePx)

    // ---- メディア ----

    fun mediaPlayPause() = mediaRepository.playPause()
    fun mediaNext() = mediaRepository.next()
    fun mediaPrevious() = mediaRepository.previous()
    fun mediaSeek(positionMs: Long) = mediaRepository.seekTo(positionMs)
    fun openMediaPlayer() = mediaRepository.openPlayer()
    fun mediaSkipTo(id: Long) = mediaRepository.skipToQueueItem(id)

    // ---- EQ ----

    fun eqSetEnabled(enabled: Boolean) = audioEffects.setEnabled(enabled)
    fun eqSelectPreset(index: Int) = audioEffects.selectPreset(index)
    fun eqSetBand(band: Int, level: Int) = audioEffects.setBandLevel(band, level)
    fun eqReset() = audioEffects.reset()

    // ---- お気に入り ----

    /** お気に入りアプリ（アンインストール済みは除く） */
    fun favoriteApps(): List<AppEntry> {
        val byKey = apps.value.associateBy { it.key }
        return _favoriteKeys.value.mapNotNull { byKey[it] }
    }

    private fun saveFavorites(keys: List<String>) {
        _favoriteKeys.value = keys
        if (_favoriteScope.value == FavoriteScope.PAGE) {
            val page = currentPage
            _pageFavorites.value = if (keys.isEmpty()) _pageFavorites.value - page else _pageFavorites.value + (page to keys)
            val map = _pageFavorites.value
            viewModelScope.launch { saveMutex.withLock { panelRepository.savePageFavorites(map) } }
        } else {
            _sharedFavorites.value = keys
            viewModelScope.launch { favoritesRepository.save(keys) }
        }
    }

    /**
     * お気に入りの種類を合わせ直す。[autoSelect] なら、今のページに専用のお気に入りがあれば「このページ」、
     * 無ければ「共通」を選ぶ（ページを切り替えたとき）
     */
    private fun refreshFavoriteScope(autoSelect: Boolean) {
        if (autoSelect) {
            _favoriteScope.value = if (_pageFavorites.value[currentPage].isNullOrEmpty()) FavoriteScope.SHARED else FavoriteScope.PAGE
        }
        _favoriteKeys.value = when (_favoriteScope.value) {
            FavoriteScope.SHARED -> _sharedFavorites.value
            FavoriteScope.PAGE -> _pageFavorites.value[currentPage].orEmpty()
        }
    }

    /** お気に入りの種類（共通／このページ）を切り替える */
    fun setFavoriteScope(scope: FavoriteScope) {
        _favoriteScope.value = scope
        refreshFavoriteScope(autoSelect = false)
    }

    fun addFavorite(app: AppEntry) {
        if (app.key !in _favoriteKeys.value) saveFavorites(_favoriteKeys.value + app.key)
    }

    fun removeFavorite(app: AppEntry) {
        saveFavorites(_favoriteKeys.value - app.key)
        // グループは共通なので、どこのお気に入りにも残っていないときだけ外す
        val stillUsed = app.key in _sharedFavorites.value || _pageFavorites.value.values.any { app.key in it }
        if (!stillUsed && app.key in _favoriteGroups.value) saveFavoriteGroups(_favoriteGroups.value - app.key)
    }

    // ---- お気に入り専用のグループ（v0.14.0〜） ----

    private val _favoriteGroups = MutableStateFlow<Map<String, String>>(emptyMap())
    /** AppEntry.key → グループ名 */
    val favoriteGroups: StateFlow<Map<String, String>> = _favoriteGroups.asStateFlow()

    private fun saveFavoriteGroups(groups: Map<String, String>) {
        _favoriteGroups.value = groups
        viewModelScope.launch { favoritesRepository.saveGroups(groups) }
    }

    /** アプリのグループを変える（null・空ならグループなし） */
    fun setFavoriteGroup(app: AppEntry, group: String?) {
        val name = group?.trim()?.take(20)
        saveFavoriteGroups(if (name.isNullOrEmpty()) _favoriteGroups.value - app.key else _favoriteGroups.value + (app.key to name))
    }

    /** グループの名前を変える（同じ名前のグループがあれば 1 つにまとまる） */
    fun renameFavoriteGroup(old: String, new: String) {
        val name = new.trim().take(20)
        if (name.isEmpty() || name == old) return
        saveFavoriteGroups(_favoriteGroups.value.mapValues { (_, g) -> if (g == old) name else g })
    }

    fun toggleFavorite(app: AppEntry) {
        if (app.key in _favoriteKeys.value) removeFavorite(app) else addFavorite(app)
    }

    /**
     * 並び替え。[keys] はパネルに表示中のアプリの新しい順番。
     * 種類のタブで絞り込んでいる場合や未インストールのアプリがある場合も、表示されていないアプリの位置は変えず、
     * 表示中のアプリが入っていた場所だけを新しい順番で埋め直す。
     */
    fun reorderFavorites(keys: List<String>) {
        val visible = keys.toSet()
        val queue = ArrayDeque(keys)
        val merged = _favoriteKeys.value.map { k -> if (k in visible) queue.removeFirst() else k }
        saveFavorites(merged + queue)
    }

    // ---- アプリの種類 ----

    fun setFavoritesCategoryTabs(enabled: Boolean) = viewModelScope.launch { settingsRepository.setFavoritesCategoryTabs(enabled) }
    fun setDrawerCategoryTabs(enabled: Boolean) = viewModelScope.launch { settingsRepository.setDrawerCategoryTabs(enabled) }

    /**
     * アプリの種類を設定する。null なら自動に戻す。
     * 一覧に無い名前なら新しい種類として作る。
     */
    fun setCategory(app: AppEntry, category: String?) {
        val cur = _categories.value
        val name = category?.trim()?.takeIf { it.isNotEmpty() }
        val overrides = if (name == null || name == app.autoCategory && name !in cur.custom) {
            cur.overrides - app.key
        } else {
            cur.overrides + (app.key to name)
        }
        val custom = if (name != null && name !in cur.all) cur.custom + name else cur.custom
        val next = CategoryData(overrides, custom)
        _categories.value = next
        viewModelScope.launch { categoryRepository.save(next) }
    }

    // ---- Web パネル ----

    /** 文（URL・ホスト名・共有された文）を Web パネルで開く。URL にできなければ false */
    fun openWeb(text: String): Boolean {
        val url = WebRepository.normalize(text) ?: return false
        _webRequest.value = WebRequest(url, ++webSeq)
        openPanel(PanelIds.HTML)
        return true
    }

    /** Web パネルが依頼を開いた。パネルを開き直したときに同じ URL を開き直さないよう消す */
    fun consumeWebRequest(seq: Long) {
        if (_webRequest.value?.seq == seq) _webRequest.value = null
    }

    /** サイトを登録する。失敗したら理由を返す（成功なら null） */
    fun addWebBookmark(name: String, urlText: String): String? {
        val url = WebRepository.normalize(urlText) ?: return "URL を読めませんでした"
        val lib = _webLibrary.value
        if (lib.bookmarks.any { it.url == url }) return "登録済みです"
        if (lib.bookmarks.size >= WebRepository.MAX_BOOKMARKS) return "${WebRepository.MAX_BOOKMARKS} 件まで登録できます"
        val bookmark = WebBookmark(id = System.currentTimeMillis().toString(36), name = name.trim().take(40), url = url)
        saveWeb(lib.copy(bookmarks = lib.bookmarks + bookmark))
        return null
    }

    fun removeWebBookmark(id: String) {
        val lib = _webLibrary.value
        saveWeb(lib.copy(bookmarks = lib.bookmarks.filterNot { it.id == id }))
    }

    /** 見ていたページを残す（次に開いたときに戻す） */
    fun setWebLastUrl(url: String) {
        if (_webLibrary.value.lastUrl == url) return
        saveWeb(_webLibrary.value.copy(lastUrl = url))
    }

    /** このサイトには位置情報を渡すと決めた（次から聞かない） */
    fun allowWebLocation(origin: String) {
        val lib = _webLibrary.value
        if (origin in lib.allowedLocation) return
        saveWeb(lib.copy(allowedLocation = lib.allowedLocation + origin))
    }

    /** 位置情報を渡したサイトを全部取り消す */
    fun clearWebLocation() = saveWeb(_webLibrary.value.copy(allowedLocation = emptyList()))

    private fun saveWeb(library: WebLibrary) {
        _webLibrary.value = library
        viewModelScope.launch { webRepository.save(library) }
    }

    /** ページ内のリンクなどを外部アプリで開く */
    fun openExternal(uri: Uri): Boolean = startActivitySafely(Intent(Intent.ACTION_VIEW, uri))

    // ---- アンインストール・アプリ情報 ----

    /** アンインストール画面を開く（システムアプリは false。呼び出し側でアプリ情報を案内する） */
    fun uninstall(app: AppEntry): Boolean = appRepository.uninstall(app)

    fun openAppInfo(app: AppEntry): Boolean = appRepository.openAppInfo(app)

    /** アプリのショートカット（お気に入りの長押しメニュー用、v0.12.0〜） */
    suspend fun shortcutsOf(app: AppEntry): List<AppShortcut> = appRepository.shortcutsOf(app)

    fun startShortcut(shortcut: AppShortcut): Boolean = appRepository.startShortcut(shortcut)

    // ---- 「ホーム画面に追加」で置いたショートカット（v0.27.0〜） ----

    private val pinnedRepository = PinnedShortcutRepository(application)

    /** Apps パネルの上に出す、置いたショートカット（アプリの入れ替えでラベル・使えるかを取り直す） */
    val pinnedShortcuts: StateFlow<List<PinnedShortcut>> =
        combine(pinnedRepository.refs, appRepository.apps) { refs, _ -> refs }
            .map { pinnedRepository.resolve(it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun openPinned(shortcut: PinnedShortcut) {
        if (!pinnedRepository.start(shortcut)) showToast("「${shortcut.label}」を開けませんでした（アプリが消されたか、使えなくなっています）")
    }

    suspend fun loadPinnedIcon(shortcut: PinnedShortcut, sizePx: Int): ImageBitmap? = pinnedRepository.loadIcon(shortcut, sizePx)

    fun openAppShortcut(shortcut: AppShortcut) {
        if (!startShortcut(shortcut)) showToast("「${shortcut.label}」を開けませんでした")
    }

    fun removePinned(shortcut: PinnedShortcut) = viewModelScope.launch {
        pinnedRepository.remove(shortcut.ref)
        showToast("「${shortcut.label}」を外しました")
    }

    /** 今出ている通知のアプリごとの件数（お気に入りのバッジ用、v0.12.0〜） */
    val notificationCounts: StateFlow<Map<String, Int>> = ActiveNotifications.counts

    // ---- カメラ・ライト・ファイル ----

    fun openCamera(): Boolean = startActivitySafely(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

    /**
     * アシスタントを起動し、実際に使えた方法を返す（どれも失敗したら null）。
     * [method] を省略すると設定の方法を使う。AUTO は VOICE_COMMAND → VOICE_ASSIST → Gemini アプリ → ASSIST の順に試す。
     * 電源ボタン長押しのアシスタント表示を呼ぶ公開 API は無いため、どれが Gemini のオーバーレイになるかは端末次第。
     */
    fun launchAssist(method: AssistMethod = settings.value.assistMethod): AssistMethod? {
        val order = if (method == AssistMethod.AUTO) {
            listOf(AssistMethod.VOICE_COMMAND, AssistMethod.VOICE_ASSIST, AssistMethod.GEMINI_APP, AssistMethod.ASSIST)
        } else {
            listOf(method)
        }
        return order.firstOrNull { tryAssist(it) }
    }

    private fun tryAssist(method: AssistMethod): Boolean = when (method) {
        AssistMethod.VOICE_COMMAND -> startActivitySafely(Intent(Intent.ACTION_VOICE_COMMAND))
        AssistMethod.VOICE_ASSIST -> startActivitySafely(Intent(ACTION_VOICE_ASSIST))
        AssistMethod.ASSIST -> startActivitySafely(Intent(Intent.ACTION_ASSIST))
        AssistMethod.GEMINI_APP -> app.packageManager.getLaunchIntentForPackage(GEMINI_PACKAGE)
            ?.let { startActivitySafely(it) } ?: false
        AssistMethod.AUTO -> false
    }

    fun setAssistMethod(method: AssistMethod) = viewModelScope.launch { settingsRepository.setAssistMethod(method) }

    /** 「システム設定の変更」（明るさ）の許可画面を開く */
    fun requestWriteSettings() {
        if (!startActivitySafely(sound.writeSettingsIntent())) startActivitySafely(Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS))
    }

    /** ヘルプパネルなどから：ターミナルを開いて入力欄に文字列を入れる */
    fun insertIntoTerminal(text: String) {
        openPanel(PanelIds.TERMINAL)
        terminal.prefill(text)
    }

    fun requestAllFilesAccess() {
        if (!startActivitySafely(Permissions.allFilesIntent(app))) startActivitySafely(Permissions.allFilesListIntent())
    }

    fun requestUsageAccess() {
        if (!startActivitySafely(Permissions.usageAccessIntent(app))) startActivitySafely(Permissions.usageAccessListIntent())
    }

    // ---- 稼働状況・通信 ----

    suspend fun systemSnapshot(): SystemSnapshot = systemStatus.snapshot()
    fun startNetwork() = networkMonitor.start()

    /** コンパス・速度メーター：表示中だけ GPS とセンサーを動かす */
    fun acquireMotion() = motionMonitor.acquire()
    fun releaseMotion() = motionMonitor.release()

    /** 最高速度・距離・時間を 0 に戻す */
    fun resetTrip() = motionMonitor.resetTrip()

    /** 位置情報の権限が変わったとき：権限を確認し直し、GPS の監視をやり直す */
    fun onMotionPermissionResult() {
        refreshPermissions()
        motionMonitor.restart()
    }
    fun stopNetwork() = networkMonitor.stop()

    /** カレンダーパネル用：期間内の予定 */
    suspend fun loadEvents(start: Long, end: Long): List<CalendarEvent> = calendarRepository.loadRange(start, end)

    // ---- 予定 ----

    fun reloadEvents() {
        viewModelScope.launch {
            _events.value = calendarRepository.loadUpcoming(settings.value.scheduleDays)
            _eventsVersion.value++
        }
    }

    /** カレンダーアプリで予定を開く */
    fun openEvent(event: CalendarEvent) {
        runCatching { app.startActivity(calendarRepository.viewIntent(event)) }
    }

    /** 設定画面などを開く（Activity 外からなので NEW_TASK を付ける） */
    fun startActivitySafely(intent: Intent): Boolean =
        runCatching { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    // ---- 操作音（v0.13.0〜） ----

    private val uiSounds = UiSounds(application, viewModelScope)

    fun playSound(event: UiSoundEvent) = uiSounds.play(event)

    // ---- 起動アニメーション（v0.24.0〜） ----

    // 流すたびに 1 増える番号（画面はこれが変わったら流す。0 は「まだ流していない」）
    private val _bootIntro = MutableStateFlow(0)
    val bootIntro: StateFlow<Int> = _bootIntro.asStateFlow()

    /** 起動アニメーションを流す（設定の「今すぐ再生」から。ON/OFF に関係なく流す） */
    fun playBootIntro() {
        _bootIntro.value += 1
    }

    /** 起動アニメーションのタイプ音（設定でタイプ音が ON のとき。操作音の ON/OFF とは別） */
    fun playBootType() {
        if (settings.value.bootIntroSound) uiSounds.preview(UiSoundEvent.TYPE)
    }

    fun setBootIntro(enabled: Boolean) = viewModelScope.launch { settingsRepository.setBootIntro(enabled) }
    fun setBootIntroSound(enabled: Boolean) = viewModelScope.launch { settingsRepository.setBootIntroSound(enabled) }

    /**
     * スマホが起動し直したかを調べ、起動後はじめてなら起動アニメーションを流す。
     * 端末の起動回数（Settings.Global.BOOT_COUNT）を前回の値と比べる。
     * 前回の値が無い（入れたばかり）ときは覚えるだけで流さない。
     * 起動回数は設定の書き出しに入らないよう、DataStore ではなく別の SharedPreferences に置く
     */
    private suspend fun checkBootIntro() {
        val count = runCatching {
            android.provider.Settings.Global.getInt(app.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)
        if (count < 0) return
        val prefs = app.getSharedPreferences(BOOT_PREFS, Context.MODE_PRIVATE)
        val last = prefs.getInt(KEY_LAST_BOOT_COUNT, -1)
        if (last == count) return
        prefs.edit().putInt(KEY_LAST_BOOT_COUNT, count).apply()
        if (last >= 0 && settingsRepository.settings.first().bootIntro) playBootIntro()
    }
    fun previewSound(event: UiSoundEvent) = uiSounds.preview(event)
    fun setSounds(s: UiSoundSettings) = viewModelScope.launch { settingsRepository.setSounds(s) }

    /** 場面の音を自分で選んだファイルにする（再起動後も読めるよう URI の読み取り権限を保持する） */
    fun pickSound(event: UiSoundEvent, uri: Uri) {
        runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val name = UiSounds.displayName(app, uri)
        val s = settings.value.sounds
        setSounds(s.copy(custom = s.custom + (event.id to CustomSound(uri.toString(), name))))
    }

    /** 場面の音を内蔵の電子音に戻す */
    fun resetSound(event: UiSoundEvent) {
        val s = settings.value.sounds
        val old = s.custom[event.id] ?: return
        val rest = s.custom - event.id
        // ほかの場面で同じファイルを使っていなければ権限を手放す
        if (rest.values.none { it.uri == old.uri }) {
            runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(old.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        setSounds(s.copy(custom = rest))
    }

    // ---- 画面のリフレッシュレート・アニメーション（v0.13.0〜） ----

    fun setRefreshRate(mode: RefreshRateMode) = viewModelScope.launch { settingsRepository.setRefreshRate(mode) }
    fun setPowerSave(enabled: Boolean) = viewModelScope.launch { settingsRepository.setPowerSave(enabled) }
    fun setPowerSaveAuto(enabled: Boolean) = viewModelScope.launch { settingsRepository.setPowerSaveAuto(enabled) }
    fun setAnimations(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAnimations(enabled) }
    fun setSpeedScale(scale: SpeedScale) = viewModelScope.launch { settingsRepository.setSpeedScale(scale) }
    fun setSpeedShowStats(show: Boolean) = viewModelScope.launch { settingsRepository.setSpeedShowStats(show) }
    fun setDriveBackground(on: Boolean) = viewModelScope.launch { settingsRepository.setDriveBackground(on) }
    fun setHomeAction(action: HomeAction) = viewModelScope.launch { settingsRepository.setHomeAction(action) }
    fun setGestureCommand(pad: Boolean, type: GestureType, command: String) =
        viewModelScope.launch { settingsRepository.setGestureCommand(pad, type, command) }

    /**
     * IHL を出している最中にホームボタンが押されたとき（MainActivity の onNewIntent から。v0.27.0〜）。
     * 設定に合わせて 1 ページ目に戻る・パネルを全部閉じる
     */
    fun onHomePressed() {
        if (!loaded) return
        when (settings.value.homeAction) {
            HomeAction.NONE -> Unit
            HomeAction.FIRST_PAGE -> switchPage(0)
            HomeAction.CLOSE_ALL -> closeAll()
            HomeAction.FIRST_PAGE_CLOSE_ALL -> { switchPage(0); closeAll() }
        }
    }
    fun setPhoneMount(mount: PhoneMount) = viewModelScope.launch { settingsRepository.setPhoneMount(mount) }
    fun setBorderSweep(enabled: Boolean) = viewModelScope.launch { settingsRepository.setBorderSweep(enabled) }
    fun setMusicPulse(enabled: Boolean) = viewModelScope.launch { settingsRepository.setMusicPulse(enabled) }
    fun setPadTrail(enabled: Boolean) = viewModelScope.launch { settingsRepository.setPadTrail(enabled) }

    // ---- 音の解析の共有・音楽に合わせて枠が光る（v0.14.0〜） ----

    /** 出力音声の解析。メディアパネルの波形と、枠を光らせる処理で 1 つを共有する */
    val visualizer = VisualizerHub()

    /** 今の音の大きさ（0〜1）。フォーカス中のパネルの枠を光らせるのに使う */
    val musicLevel: StateFlow<Float> = visualizer.level

    // 「音楽に合わせて枠が光る」で解析を使っているか
    private var pulseHeld = false

    /** IHL が前面にあるか（Activity の onResume / onPause から呼ぶ） */
    fun setResumed(resumed: Boolean) = visualizer.setResumed(resumed)

    // ---- 天気（v0.14.0〜） ----

    private val weatherRepository = WeatherRepository(application, viewModelScope)
    val weather: StateFlow<WeatherState> = weatherRepository.state
    fun acquireWeather() = weatherRepository.acquire()
    fun releaseWeather() = weatherRepository.release()
    fun refreshWeather() = weatherRepository.refresh()

    private val _displayRates = MutableStateFlow(DisplayRates())

    /** 今のリフレッシュレートと、同じ解像度で選べる最大のリフレッシュレート（Activity から渡す） */
    val displayRates: StateFlow<DisplayRates> = _displayRates.asStateFlow()

    fun onDisplayRates(current: Float, max: Float) {
        _displayRates.value = DisplayRates(current, max)
    }

    // ---- ゲームパネル（v0.13.0〜） ----

    /** 種類が「ゲーム」のアプリ。最近起動した順、起動したことが無いものは名前順 */
    val games: StateFlow<List<AppEntry>> = combine(apps, _categories, _launchHistory) { list, cats, history ->
        val order = history.withIndex().associate { it.value.appKey to it.index }
        list.filter { cats.of(it) == GAME_CATEGORY }
            .sortedWith(compareBy<AppEntry>({ order[it.key] ?: Int.MAX_VALUE }, { it.label.lowercase() }))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _gamesSelected = MutableStateFlow(0)

    /** ゲームパネルで選んでいるアプリの位置（コントローラー用） */
    val gamesSelected: StateFlow<Int> = _gamesSelected.asStateFlow()
    private var gamesColumns = 1

    /** ゲームパネルの今の列数（上下の移動に使う） */
    fun setGamesColumns(columns: Int) {
        gamesColumns = columns.coerceAtLeast(1)
    }

    fun selectGame(index: Int) {
        _gamesSelected.value = index.coerceIn(0, (games.value.size - 1).coerceAtLeast(0))
    }

    // ---- コントローラー（v0.13.0〜） ----

    private val _controllerConnected = MutableStateFlow(false)

    /** ゲームパッドがつながっているか（ゲームパネルに操作の案内を出す） */
    val controllerConnected: StateFlow<Boolean> = _controllerConnected.asStateFlow()

    fun setControllerConnected(connected: Boolean) {
        _controllerConnected.value = connected
    }

    /**
     * ゲームパッドのボタン。戻り値は処理したかどうか。
     * L1/R1：開いているパネルを順に切り替え／十字キー・左スティック：ゲームパネルでは選ぶ、ほかのパネルは動かす／
     * A：ゲームパネルで選んだゲームを起動／B：前面のパネルを閉じる／X：Apps／Y：Games／START：Terminal／SELECT：Settings
     */
    fun onController(button: PadButton): Boolean {
        if (!loaded) return false
        val focused = focusedId()
        when (button) {
            PadButton.L1, PadButton.R1 -> {
                val open = _panels.value.filter { it.isOpen }
                if (open.isEmpty()) return true
                val i = open.indexOfFirst { it.id == focused }
                val next = open[Math.floorMod(i + if (button == PadButton.R1) 1 else -1, open.size)]
                bringToFront(next.id)
                persist()
                playSound(UiSoundEvent.SELECT)
            }
            PadButton.UP, PadButton.DOWN, PadButton.LEFT, PadButton.RIGHT -> {
                if (focused == PanelIds.GAMES) moveGameSelection(button) else nudgePanel(focused, button)
            }
            PadButton.A -> if (focused == PanelIds.GAMES) {
                games.value.getOrNull(_gamesSelected.value)?.let { launchApp(it) }
            }
            PadButton.B -> closeFocused()
            PadButton.X -> openPanel(PanelIds.DRAWER)
            PadButton.Y -> openPanel(PanelIds.GAMES)
            PadButton.START -> openPanel(PanelIds.TERMINAL)
            PadButton.SELECT -> openPanel(PanelIds.SETTINGS)
        }
        return true
    }

    private fun moveGameSelection(button: PadButton) {
        val count = games.value.size
        if (count == 0) return
        val cur = _gamesSelected.value.coerceIn(0, count - 1)
        val next = when (button) {
            PadButton.LEFT -> cur - 1
            PadButton.RIGHT -> cur + 1
            PadButton.UP -> cur - gamesColumns
            else -> cur + gamesColumns
        }.coerceIn(0, count - 1)
        if (next != cur) {
            _gamesSelected.value = next
            playSound(UiSoundEvent.SELECT)
        }
    }

    /** 前面のパネルを十字キーで動かす（グリッド ON のときはグリッド 1 つ分、OFF のときは 24dp） */
    private fun nudgePanel(id: String?, button: PadButton) {
        if (id == null) return
        val s = settings.value
        val step = if (s.snapEnabled) s.gridSizeDp.toFloat() else 24f
        val (dx, dy) = when (button) {
            PadButton.LEFT -> -step to 0f
            PadButton.RIGHT -> step to 0f
            PadButton.UP -> 0f to -step
            else -> 0f to step
        }
        update(id) { p ->
            if (p.positionLocked) return@update p
            val moved = p.copy(xDp = p.xDp + dx, yDp = p.yDp + dy)
            clamp(if (s.snapEnabled) moved.copy(xDp = snap(moved.xDp), yDp = snap(moved.yDp)) else moved)
        }
        persist()
    }

    init {
        // バッテリーセーバーの切り替えを受け取る（システムの通知なので NOT_EXPORTED でも届く）
        runCatching {
            app.registerReceiver(powerSaveReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
        }
        // 車モード：Bluetooth の接続・切断（v0.27.0〜 EXPORTED に変更）。
        // この通知を送るのは Bluetooth のプロセスで、システム（system_server）ではないため、
        // NOT_EXPORTED だと届かない端末がある。保護されたブロードキャストなので、ほかのアプリからは送れない
        runCatching {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            }
            app.registerReceiver(carReceiver, filter, Context.RECEIVER_EXPORTED)
        }
        viewModelScope.launch { _carMode.value = carModeRepository.load() }
        // スマホの起動後はじめてなら起動アニメーション（v0.24.0〜）
        viewModelScope.launch { checkBootIntro() }
        // 背景の左右スワイプにページの切り替えを割り当てる（v0.25.0 の 1 回だけの移行）
        viewModelScope.launch { settingsRepository.migrateGesturesForPages() }
        // Media パネルで拾わないアプリ（v0.26.0〜）
        viewModelScope.launch {
            rawSettings.map { it.media.ignoredApps }.distinctUntilChanged().collect { mediaRepository.setIgnored(it) }
        }
        // 操作音の設定が変わったら読み込み直す（差し替えた音だけ）
        viewModelScope.launch {
            settings.map { it.sounds }.distinctUntilChanged().collect { uiSounds.apply(it) }
        }
        // 音の解析を動かす条件（再生中・マイク権限）を渡す
        viewModelScope.launch {
            media.map { it?.isPlaying == true }.distinctUntilChanged().collect { visualizer.setPlaying(it) }
        }
        viewModelScope.launch {
            permissions.map { it.recordAudio }.distinctUntilChanged().collect { visualizer.setPermitted(it) }
        }
        // 裏でもドライブ記録（v0.27.0〜）：走り出したら（IHL が前にある間に）DriveService を始める。設定を OFF にしたら止める
        viewModelScope.launch {
            combine(
                driveRecorder.current.map { it != null }.distinctUntilChanged(),
                settings.map { it.driveBackground }.distinctUntilChanged()
            ) { driving, on -> driving to on }.collect { (driving, on) ->
                if (!on) DriveService.stop(app) else if (driving) DriveService.start(app)
            }
        }
        // スマホの置き方をコンパスに渡す
        viewModelScope.launch {
            settings.map { it.phoneMount }.distinctUntilChanged().collect { motionMonitor.mount = it }
        }
        // 「音楽に合わせて枠が光る」が ON の間は解析を使う
        viewModelScope.launch {
            settings.map { it.musicPulse }.distinctUntilChanged().collect { on ->
                if (on && !pulseHeld) visualizer.acquire()
                if (!on && pulseHeld) visualizer.release()
                pulseHeld = on
            }
        }
    }

    override fun onCleared() {
        runCatching { app.unregisterReceiver(powerSaveReceiver) }
        runCatching { app.unregisterReceiver(carReceiver) }
        appRepository.close()
        mediaRepository.stop()
        calendarRepository.stopObserving()
        networkMonitor.stop()
        torch.close()
        uiSounds.release()
        visualizer.close()
        super.onCleared()
    }

    private companion object {
        const val BOOT_PREFS = "boot_intro"
        const val KEY_LAST_BOOT_COUNT = "last_boot_count"
    }
}
