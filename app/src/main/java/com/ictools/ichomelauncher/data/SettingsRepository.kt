package com.ictools.ichomelauncher.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ictools.ichomelauncher.gesture.GestureAction
import com.ictools.ichomelauncher.gesture.GestureType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 背景（ぼかし・スモーク）の設定値 */
data class BackgroundSettings(
    val blurEnabled: Boolean = true,
    val blurRadiusDp: Float = 30f,   // 0〜100
    val smokePercent: Float = 0f     // 0〜90
)

/** パネルの形 */
enum class PanelShapeType(val id: String, val label: String) {
    CUT("cut", "角カット"), ROUND("round", "角丸"), SQUARE("square", "直角");

    companion object {
        fun fromId(id: String?): PanelShapeType = entries.firstOrNull { it.id == id } ?: CUT
    }
}

/** 見た目のカスタマイズ */
data class Appearance(
    val wireColor: Int = DEFAULT_WIRE,        // ワイヤー（枠線）の色（ARGB）
    val panelColor: Int = DEFAULT_PANEL,      // パネル背景の色（RGB、不透明度は panelAlpha）
    val panelAlpha: Float = DEFAULT_PANEL_ALPHA,
    val shape: PanelShapeType = PanelShapeType.CUT,
    val cornerDp: Float = DEFAULT_CORNER,     // カット／角丸の大きさ（0〜24dp）
    val accentColor: Int = DEFAULT_ACCENT     // 強調色（タイトル・数字・ボタンの文字など。v0.20.0〜）
) {
    companion object {
        const val DEFAULT_WIRE = 0xFFE6E6E6.toInt()
        const val DEFAULT_PANEL = 0xFF000000.toInt()
        const val DEFAULT_PANEL_ALPHA = 0.7f
        const val DEFAULT_CORNER = 12f
        const val DEFAULT_ACCENT = 0xFFFFFFFF.toInt()
    }
}

/** 音楽波形の表示方式 */
enum class VisualizerMode(val id: String, val label: String) {
    WAVEFORM("waveform", "波形"), SPECTRUM("spectrum", "スペクトラム");

    companion object {
        fun fromId(id: String?): VisualizerMode = entries.firstOrNull { it.id == id } ?: WAVEFORM
    }
}

/** メディアパネルの表示設定 */
data class MediaSettings(
    val showQueue: Boolean = true,
    val visualizerEnabled: Boolean = true,
    val visualizerMode: VisualizerMode = VisualizerMode.WAVEFORM,
    // Media パネルで拾わないアプリ（パッケージ名。v0.26.0〜）
    val ignoredApps: Set<String> = emptySet()
)

/**
 * アシスタントの起動方法。
 * 電源ボタン長押しのアシスタント表示（Gemini のオーバーレイ）を他アプリから呼ぶ公開 API は無いため、
 * Google アプリが受け取る可能性のある Intent を候補として用意し、実機で効くものを選んでもらう。
 */
enum class AssistMethod(val id: String, val label: String) {
    AUTO("auto", "自動（voice → voiceassist → app）"),
    VOICE_COMMAND("voice", "音声コマンド（VOICE_COMMAND）"),
    VOICE_ASSIST("voiceassist", "音声アシスト（VOICE_ASSIST）"),
    ASSIST("assist", "アシスト（ASSIST）"),
    GEMINI_APP("app", "Gemini アプリ");

    companion object {
        fun fromId(id: String?): AssistMethod? = entries.firstOrNull { it.id == id?.lowercase() }
    }
}

/** 自分で選んだ操作音（ファイルの URI と表示名） */
@Serializable
data class CustomSound(val uri: String, val name: String)

/**
 * 操作音を鳴らす音の種類（v0.13.1〜）。
 * MEDIA は動画・ゲームと同じメディア音量に従い、マナーモードでも鳴る。
 * SYSTEM は端末のシステム音（タッチ音など）と同じ扱いで、マナーモードでは消える。
 */
enum class UiSoundStream(val id: String, val label: String) {
    MEDIA("media", "メディア音量（マナーモードでも鳴る）"),
    SYSTEM("system", "システム音（マナーモードでは鳴らない）");

    companion object {
        fun fromId(id: String?): UiSoundStream? = entries.firstOrNull { it.id == id }
    }
}

/** 速度メーターの目盛りの上限（v0.14.0〜） */
enum class SpeedScale(val id: String, val label: String, val fixedMax: Int?) {
    AUTO("auto", "自動（最高速度に合わせる）", null),
    FIXED_120("120", "120 km/h で固定", 120),
    FIXED_180("180", "180 km/h で固定", 180),
    FIXED_240("240", "240 km/h で固定", 240);

    companion object {
        fun fromId(id: String?): SpeedScale = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

/** 画面の向き（v0.21.0〜。v0.20.0 までは「画面の回転」の ON/OFF だった） */
/** ホームボタン（IHL を出している最中に押したとき）の動き（v0.27.0〜） */
enum class HomeAction(val id: String, val label: String) {
    NONE("none", "何もしない"),
    FIRST_PAGE("first_page", "1 ページ目に戻る"),
    CLOSE_ALL("close_all", "パネルを全部閉じる"),
    FIRST_PAGE_CLOSE_ALL("first_page_close_all", "1 ページ目に戻って全部閉じる");

    companion object {
        fun fromId(id: String?): HomeAction? = entries.firstOrNull { it.id == id }
    }
}

enum class ScreenOrientation(val id: String, val label: String) {
    AUTO("auto", "自動回転に従う"),
    LANDSCAPE("landscape", "横に固定"),
    PORTRAIT("portrait", "縦に固定");

    companion object {
        fun fromId(id: String?): ScreenOrientation? = entries.firstOrNull { it.id == id }
    }
}

/** 画面のリフレッシュレート（v0.14.1〜。v0.13.0〜v0.14.0 は「高リフレッシュレート」の ON/OFF だった） */
enum class RefreshRateMode(val id: String, val label: String) {
    SYSTEM("system", "端末に任せる"),
    HZ60("60", "60Hz に固定"),
    MAX("max", "端末の最大");

    companion object {
        fun fromId(id: String?): RefreshRateMode? = entries.firstOrNull { it.id == id }
    }
}

/** 操作音の設定（v0.13.0〜） */
data class UiSoundSettings(
    val enabled: Boolean = false,                 // 操作音を鳴らす（既定は OFF）
    val volume: Float = 0.6f,                     // 0〜1
    val stream: UiSoundStream = UiSoundStream.MEDIA, // どの音量で鳴らすか（v0.13.1〜、既定はメディア）
    val custom: Map<String, CustomSound> = emptyMap() // UiSoundEvent.id → 自分で選んだ音
)

/** 設定全体 */
data class LauncherSettings(
    val background: BackgroundSettings = BackgroundSettings(),
    val gestures: Map<GestureType, GestureAction> = GestureType.defaultMapping(),
    val padGestures: Map<GestureType, GestureAction> = GestureType.defaultPadMapping(),
    // ジェスチャーで実行するコマンド（アクションが run command のときに使う。v0.27.0〜）
    val gestureCommands: Map<GestureType, String> = emptyMap(),
    val padGestureCommands: Map<GestureType, String> = emptyMap(),
    val homeAction: HomeAction = HomeAction.FIRST_PAGE, // ホームボタンの動き（v0.27.0〜）
    val driveBackground: Boolean = true,          // 走り出したら裏でもドライブを記録する（v0.27.0〜）
    val favoritesGrid: Boolean = true,
    val favoritesCategoryTabs: Boolean = true,    // お気に入りパネルに種類のタブを出す
    val drawerCategoryTabs: Boolean = true,       // Apps パネルに種類のタブを出す（v0.19.0〜）
    val assistMethod: AssistMethod = AssistMethod.AUTO,
    val snapEnabled: Boolean = false,             // グリッド（スナップ）モード
    val gridSizeDp: Int = DEFAULT_GRID_SIZE,      // グリッドの間隔（dp）
    val orientation: ScreenOrientation = ScreenOrientation.AUTO, // 画面の向き（v0.21.0〜）
    val scheduleDays: Int = DEFAULT_SCHEDULE_DAYS,
    val appearance: Appearance = Appearance(),
    val media: MediaSettings = MediaSettings(),
    val refreshRate: RefreshRateMode = RefreshRateMode.SYSTEM, // 画面のリフレッシュレート（v0.14.1〜）
    val animations: Boolean = true,               // パネルの開閉などのアニメーション（v0.13.0〜）
    val borderSweep: Boolean = true,              // パネルの枠をときどき光が走る（v0.14.0〜）
    val musicPulse: Boolean = true,               // 音楽に合わせてフォーカス中の枠が光る（v0.14.0〜、要マイク権限）
    val padTrail: Boolean = true,                 // Pad パネルで指の跡を光の線で残す（v0.14.0〜）
    val phoneMount: PhoneMount = PhoneMount.AUTO, // スマホの置き方（コンパスの基準。v0.14.0〜）
    val speedScale: SpeedScale = SpeedScale.AUTO, // 速度メーターの目盛りの上限（v0.14.0〜）
    val speedShowStats: Boolean = true,            // 速度メーターの数値一覧（MAX・AVG など）を出す（v0.20.0〜）
    val powerSave: Boolean = false,               // 省電力モードを手動で ON（v0.14.1〜）
    val powerSaveAuto: Boolean = true,            // 端末のバッテリーセーバー中は省電力モードにする（v0.14.1〜）
    val bootIntro: Boolean = true,                // スマホの起動後、最初に IHL を出したとき起動アニメーションを流す（v0.24.0〜）
    val bootIntroSound: Boolean = true,           // 起動アニメーションのタイプ音（v0.24.0〜。操作音の ON/OFF とは別）
    val sounds: UiSoundSettings = UiSoundSettings()
) {
    /** 端末の最大で動かすか（ゲームパネルの表示用） */
    val highRefreshRate: Boolean get() = refreshRate == RefreshRateMode.MAX

    /**
     * 省電力モードで止めるものを止めた設定（v0.14.1〜）。保存はしない（元の設定はそのまま残る）。
     * リフレッシュレートは 60Hz、背景のぼかし・アニメーション・枠の光・音楽の波形と枠の光・Pad の指の跡を OFF。
     * GPS・コンパスは運転中に使うので変えない
     */
    fun powerSaved(): LauncherSettings = copy(
        refreshRate = RefreshRateMode.HZ60,
        background = background.copy(blurEnabled = false),
        media = media.copy(visualizerEnabled = false),
        animations = false,
        borderSweep = false,
        musicPulse = false,
        padTrail = false
    )

    companion object {
        const val DEFAULT_SCHEDULE_DAYS = 7
        const val DEFAULT_GRID_SIZE = 16

        /** グリッドの間隔の選択肢（dp） */
        val GRID_SIZE_OPTIONS = listOf(8, 12, 16, 24, 32)

        /** スケジュールの表示日数の選択肢 */
        val SCHEDULE_DAY_OPTIONS = listOf(1, 3, 7, 14)
    }
}

/** 背景・ジェスチャー設定の保存と読み込み */
class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val keyBlurEnabled = booleanPreferencesKey("blur_enabled")
    private val keyBlurRadius = floatPreferencesKey("blur_radius_dp")
    private val keySmoke = floatPreferencesKey("smoke_percent")
    private val keyGestures = stringPreferencesKey("gesture_map")
    private val keyGesturesPagesMigrated = booleanPreferencesKey("gestures_pages_v025")
    private val keyPadGestures = stringPreferencesKey("pad_gesture_map")
    private val keyGestureCommands = stringPreferencesKey("gesture_commands")         // v0.27.0〜
    private val keyPadGestureCommands = stringPreferencesKey("pad_gesture_commands") // v0.27.0〜
    private val keyHomeAction = stringPreferencesKey("home_action")                   // v0.27.0〜
    private val keyDriveBackground = booleanPreferencesKey("drive_background")        // v0.27.0〜
    private val keyFavoritesGrid = booleanPreferencesKey("favorites_grid")
    private val keyFavoritesTabs = booleanPreferencesKey("favorites_category_tabs")
    private val keyDrawerTabs = booleanPreferencesKey("drawer_category_tabs")
    private val keyAssistMethod = stringPreferencesKey("assist_method")
    private val keySnap = booleanPreferencesKey("snap_enabled")
    private val keyGridSize = intPreferencesKey("grid_size_dp")
    private val keyRotation = booleanPreferencesKey("rotation_enabled")   // v0.20.0 までの設定（引き継ぎ用に読むだけ）
    private val keyOrientation = stringPreferencesKey("screen_orientation")
    private val keyScheduleDays = intPreferencesKey("schedule_days")
    private val keyWireColor = intPreferencesKey("wire_color")
    private val keyAccentColor = intPreferencesKey("accent_color")
    private val keyPanelColor = intPreferencesKey("panel_color")
    private val keyPanelAlpha = floatPreferencesKey("panel_alpha")
    private val keyShape = stringPreferencesKey("panel_shape")
    private val keyCorner = floatPreferencesKey("panel_corner")
    private val keyShowQueue = booleanPreferencesKey("media_show_queue")
    private val keyVisualizer = booleanPreferencesKey("media_visualizer")
    private val keyVisualizerMode = stringPreferencesKey("media_visualizer_mode")
    private val keyMediaIgnored = stringPreferencesKey("media_ignored_apps")
    private val keyHighRefresh = booleanPreferencesKey("high_refresh_rate")   // v0.14.0 まで（読むだけ）
    private val keyRefreshMode = stringPreferencesKey("refresh_rate_mode")
    private val keyPowerSave = booleanPreferencesKey("power_save")
    private val keyPowerSaveAuto = booleanPreferencesKey("power_save_auto")
    private val keyAnimations = booleanPreferencesKey("animations")
    private val keyBorderSweep = booleanPreferencesKey("border_sweep")
    private val keyMusicPulse = booleanPreferencesKey("music_pulse")
    private val keyPadTrail = booleanPreferencesKey("pad_trail")
    private val keyPhoneMount = stringPreferencesKey("phone_mount")
    private val keySpeedScale = stringPreferencesKey("speed_scale")
    private val keySpeedStats = booleanPreferencesKey("speed_show_stats")
    private val keyBootIntro = booleanPreferencesKey("boot_intro")
    private val keyBootIntroSound = booleanPreferencesKey("boot_intro_sound")
    private val keySoundsEnabled = booleanPreferencesKey("ui_sounds_enabled")
    private val keySoundsVolume = floatPreferencesKey("ui_sounds_volume")
    private val keySoundsCustom = stringPreferencesKey("ui_sounds_custom")
    private val keySoundsStream = stringPreferencesKey("ui_sounds_stream")

    /** 設定の変更を監視する Flow */
    val settings: Flow<LauncherSettings> = context.ihlDataStore.data.map { it.toSettings() }

    private fun Preferences.toSettings(): LauncherSettings {
        val defaults = BackgroundSettings()
        val background = BackgroundSettings(
            blurEnabled = this[keyBlurEnabled] ?: defaults.blurEnabled,
            blurRadiusDp = (this[keyBlurRadius] ?: defaults.blurRadiusDp).coerceIn(0f, 100f),
            smokePercent = (this[keySmoke] ?: defaults.smokePercent).coerceIn(0f, 90f)
        )
        val days = this[keyScheduleDays]?.takeIf { it in LauncherSettings.SCHEDULE_DAY_OPTIONS }
            ?: LauncherSettings.DEFAULT_SCHEDULE_DAYS
        val appearance = Appearance(
            wireColor = this[keyWireColor] ?: Appearance.DEFAULT_WIRE,
            panelColor = this[keyPanelColor] ?: Appearance.DEFAULT_PANEL,
            panelAlpha = (this[keyPanelAlpha] ?: Appearance.DEFAULT_PANEL_ALPHA).coerceIn(0.1f, 1f),
            shape = PanelShapeType.fromId(this[keyShape]),
            cornerDp = (this[keyCorner] ?: Appearance.DEFAULT_CORNER).coerceIn(0f, 24f),
            accentColor = this[keyAccentColor] ?: Appearance.DEFAULT_ACCENT
        )
        val media = MediaSettings(
            showQueue = this[keyShowQueue] ?: true,
            visualizerEnabled = this[keyVisualizer] ?: true,
            visualizerMode = VisualizerMode.fromId(this[keyVisualizerMode]),
            ignoredApps = this[keyMediaIgnored]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw).toSet() }.getOrNull()
            } ?: emptySet()
        )
        return LauncherSettings(
            background = background,
            gestures = decodeGestures(this[keyGestures], GestureType.defaultMapping()),
            padGestures = decodeGestures(this[keyPadGestures], GestureType.defaultPadMapping()),
            gestureCommands = decodeCommands(this[keyGestureCommands]),
            padGestureCommands = decodeCommands(this[keyPadGestureCommands]),
            homeAction = HomeAction.fromId(this[keyHomeAction]) ?: HomeAction.FIRST_PAGE,
            driveBackground = this[keyDriveBackground] ?: true,
            favoritesGrid = this[keyFavoritesGrid] ?: true,
            favoritesCategoryTabs = this[keyFavoritesTabs] ?: true,
            drawerCategoryTabs = this[keyDrawerTabs] ?: true,
            assistMethod = AssistMethod.fromId(this[keyAssistMethod]) ?: AssistMethod.AUTO,
            snapEnabled = this[keySnap] ?: false,
            gridSizeDp = this[keyGridSize]?.takeIf { it in LauncherSettings.GRID_SIZE_OPTIONS } ?: LauncherSettings.DEFAULT_GRID_SIZE,
            // 新しい設定が無ければ、前の「画面の回転」から引き継ぐ（ON → 自動、OFF → 縦に固定）
            orientation = ScreenOrientation.fromId(this[keyOrientation])
                ?: if (this[keyRotation] == false) ScreenOrientation.PORTRAIT else ScreenOrientation.AUTO,
            scheduleDays = days,
            appearance = appearance,
            media = media,
            // v0.14.0 までの ON/OFF しか無ければ、ON を「端末の最大」として読む
            refreshRate = RefreshRateMode.fromId(this[keyRefreshMode])
                ?: if (this[keyHighRefresh] == true) RefreshRateMode.MAX else RefreshRateMode.SYSTEM,
            animations = this[keyAnimations] ?: true,
            borderSweep = this[keyBorderSweep] ?: true,
            musicPulse = this[keyMusicPulse] ?: true,
            padTrail = this[keyPadTrail] ?: true,
            phoneMount = PhoneMount.fromId(this[keyPhoneMount]),
            speedScale = SpeedScale.fromId(this[keySpeedScale]),
            speedShowStats = this[keySpeedStats] ?: true,
            powerSave = this[keyPowerSave] ?: false,
            powerSaveAuto = this[keyPowerSaveAuto] ?: true,
            bootIntro = this[keyBootIntro] ?: true,
            bootIntroSound = this[keyBootIntroSound] ?: true,
            sounds = UiSoundSettings(
                enabled = this[keySoundsEnabled] ?: false,
                volume = (this[keySoundsVolume] ?: 0.6f).coerceIn(0f, 1f),
                stream = UiSoundStream.fromId(this[keySoundsStream]) ?: UiSoundStream.MEDIA,
                custom = this[keySoundsCustom]?.let { raw ->
                    runCatching { json.decodeFromString<Map<String, CustomSound>>(raw) }.getOrNull()
                } ?: emptyMap()
            )
        )
    }

    /** 保存された「ジェスチャーID → アクションID」の JSON を復元する。未知のIDは無視し、欠けた分は初期値で補う */
    private fun decodeGestures(raw: String?, defaults: Map<GestureType, GestureAction>): Map<GestureType, GestureAction> {
        val result = defaults.toMutableMap()
        if (raw == null) return result
        val stored = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() ?: return result
        for ((g, a) in stored) {
            val type = GestureType.fromId(g)?.takeIf { it in defaults } ?: continue
            val action = GestureAction.fromId(a) ?: continue
            result[type] = action
        }
        return result
    }

    /** 保存された「ジェスチャーID → コマンド」の JSON を復元する（v0.27.0〜）。未知のIDと空のコマンドは無視 */
    private fun decodeCommands(raw: String?): Map<GestureType, String> {
        if (raw == null) return emptyMap()
        val stored = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() ?: return emptyMap()
        return stored.mapNotNull { (g, c) ->
            val type = GestureType.fromId(g) ?: return@mapNotNull null
            if (c.isBlank()) null else type to c
        }.toMap()
    }

    /** ジェスチャーで実行するコマンドを保存する（pad = true ならタッチパッド用。空なら消す） */
    suspend fun setGestureCommand(pad: Boolean, type: GestureType, command: String) {
        val key = if (pad) keyPadGestureCommands else keyGestureCommands
        context.ihlDataStore.edit { prefs ->
            val current = decodeCommands(prefs[key]).toMutableMap()
            val clean = command.trim()
            if (clean.isEmpty()) current.remove(type) else current[type] = clean
            prefs[key] = json.encodeToString(current.entries.associate { it.key.id to it.value })
        }
    }

    suspend fun setHomeAction(action: HomeAction) {
        context.ihlDataStore.edit { it[keyHomeAction] = action.id }
    }

    suspend fun setDriveBackground(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyDriveBackground] = enabled }
    }

    suspend fun setBlurEnabled(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyBlurEnabled] = enabled }
    }

    suspend fun setBlurRadius(dp: Float) {
        context.ihlDataStore.edit { it[keyBlurRadius] = dp.coerceIn(0f, 100f) }
    }

    suspend fun setSmoke(percent: Float) {
        context.ihlDataStore.edit { it[keySmoke] = percent.coerceIn(0f, 90f) }
    }

    suspend fun setScheduleDays(days: Int) {
        context.ihlDataStore.edit { it[keyScheduleDays] = days }
    }

    suspend fun setAppearance(a: Appearance) {
        context.ihlDataStore.edit {
            it[keyWireColor] = a.wireColor
            it[keyPanelColor] = a.panelColor
            it[keyPanelAlpha] = a.panelAlpha.coerceIn(0.1f, 1f)
            it[keyShape] = a.shape.id
            it[keyCorner] = a.cornerDp.coerceIn(0f, 24f)
            it[keyAccentColor] = a.accentColor
        }
    }

    suspend fun setMediaSettings(m: MediaSettings) {
        context.ihlDataStore.edit {
            it[keyShowQueue] = m.showQueue
            it[keyVisualizer] = m.visualizerEnabled
            it[keyVisualizerMode] = m.visualizerMode.id
            it[keyMediaIgnored] = json.encodeToString(m.ignoredApps.sorted())
        }
    }

    suspend fun setPadGestures(map: Map<GestureType, GestureAction>) {
        val raw = json.encodeToString(map.entries.associate { it.key.id to it.value.id })
        context.ihlDataStore.edit { it[keyPadGestures] = raw }
    }

    suspend fun setSnap(enabled: Boolean) {
        context.ihlDataStore.edit { it[keySnap] = enabled }
    }

    suspend fun setGridSize(dp: Int) {
        context.ihlDataStore.edit { it[keyGridSize] = dp }
    }

    suspend fun setOrientation(mode: ScreenOrientation) {
        context.ihlDataStore.edit { it[keyOrientation] = mode.id }
    }

    suspend fun setAssistMethod(method: AssistMethod) {
        context.ihlDataStore.edit { it[keyAssistMethod] = method.id }
    }

    suspend fun setFavoritesCategoryTabs(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyFavoritesTabs] = enabled }
    }

    /** Apps パネルの種類のタブ（v0.19.0〜） */
    suspend fun setDrawerCategoryTabs(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyDrawerTabs] = enabled }
    }

    suspend fun setRefreshRate(mode: RefreshRateMode) {
        context.ihlDataStore.edit { it[keyRefreshMode] = mode.id }
    }

    suspend fun setPowerSave(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyPowerSave] = enabled }
    }

    suspend fun setPowerSaveAuto(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyPowerSaveAuto] = enabled }
    }

    suspend fun setAnimations(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyAnimations] = enabled }
    }

    suspend fun setSpeedScale(scale: SpeedScale) {
        context.ihlDataStore.edit { it[keySpeedScale] = scale.id }
    }

    /** 速度メーターの数値一覧を出すか（v0.20.0〜） */
    suspend fun setSpeedShowStats(show: Boolean) {
        context.ihlDataStore.edit { it[keySpeedStats] = show }
    }

    suspend fun setPhoneMount(mount: PhoneMount) {
        context.ihlDataStore.edit { it[keyPhoneMount] = mount.id }
    }

    suspend fun setBorderSweep(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyBorderSweep] = enabled }
    }

    /** 起動アニメーション（v0.24.0〜） */
    suspend fun setBootIntro(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyBootIntro] = enabled }
    }

    /** 起動アニメーションのタイプ音（v0.24.0〜） */
    suspend fun setBootIntroSound(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyBootIntroSound] = enabled }
    }

    suspend fun setMusicPulse(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyMusicPulse] = enabled }
    }

    suspend fun setPadTrail(enabled: Boolean) {
        context.ihlDataStore.edit { it[keyPadTrail] = enabled }
    }

    suspend fun setSounds(s: UiSoundSettings) {
        val raw = json.encodeToString(s.custom)
        context.ihlDataStore.edit {
            it[keySoundsEnabled] = s.enabled
            it[keySoundsVolume] = s.volume.coerceIn(0f, 1f)
            it[keySoundsCustom] = raw
            it[keySoundsStream] = s.stream.id
        }
    }

    suspend fun setFavoritesGrid(grid: Boolean) {
        context.ihlDataStore.edit { it[keyFavoritesGrid] = grid }
    }

    /**
     * v0.25.0 の移行（1 回だけ）：背景の左右スワイプが「なし」のままなら、ページの切り替えを割り当てる。
     * 前から自分で何か割り当てていた人の設定は変えない
     */
    suspend fun migrateGesturesForPages() {
        context.ihlDataStore.edit { prefs ->
            if (prefs[keyGesturesPagesMigrated] == true) return@edit
            prefs[keyGesturesPagesMigrated] = true
            val raw = prefs[keyGestures] ?: return@edit
            val stored = runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() ?: return@edit
            val updated = stored.toMutableMap()
            if ((stored[GestureType.SWIPE_LEFT.id] ?: GestureAction.NONE.id) == GestureAction.NONE.id) {
                updated[GestureType.SWIPE_LEFT.id] = GestureAction.PAGE_NEXT.id
            }
            if ((stored[GestureType.SWIPE_RIGHT.id] ?: GestureAction.NONE.id) == GestureAction.NONE.id) {
                updated[GestureType.SWIPE_RIGHT.id] = GestureAction.PAGE_PREV.id
            }
            prefs[keyGestures] = json.encodeToString(updated)
        }
    }

    suspend fun setGestures(map: Map<GestureType, GestureAction>) {
        val raw = json.encodeToString(map.entries.associate { it.key.id to it.value.id })
        context.ihlDataStore.edit { it[keyGestures] = raw }
    }
}
