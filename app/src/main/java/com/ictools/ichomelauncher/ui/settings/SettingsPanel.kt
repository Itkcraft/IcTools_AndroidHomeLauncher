package com.ictools.ichomelauncher.ui.settings

import com.ictools.ichomelauncher.ui.common.SlideTabContent
import com.ictools.ichomelauncher.ui.common.stepFrom
import com.ictools.ichomelauncher.ui.common.swipeToSwitch
import com.ictools.ichomelauncher.data.RefreshRateMode
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.BuildConfig
import com.ictools.ichomelauncher.DisplayRates
import com.ictools.ichomelauncher.PageInfo
import com.ictools.ichomelauncher.data.PanelRepository
import com.ictools.ichomelauncher.data.MediaApp
import com.ictools.ichomelauncher.data.Appearance
import com.ictools.ichomelauncher.data.UiSoundEvent
import com.ictools.ichomelauncher.data.UiSoundSettings
import com.ictools.ichomelauncher.data.UiSoundStream
import com.ictools.ichomelauncher.data.AssistMethod
import com.ictools.ichomelauncher.data.LauncherSettings
import com.ictools.ichomelauncher.data.HomeAction
import android.Manifest
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import com.ictools.ichomelauncher.ui.theme.IhlTextStyle
import com.ictools.ichomelauncher.data.LayoutPreset
import com.ictools.ichomelauncher.data.ScreenOrientation
import com.ictools.ichomelauncher.data.CarMode
import com.ictools.ichomelauncher.data.MediaSettings
import com.ictools.ichomelauncher.data.PanelShapeType
import com.ictools.ichomelauncher.data.PermissionState
import com.ictools.ichomelauncher.data.PhoneMount
import com.ictools.ichomelauncher.data.SpeedScale
import com.ictools.ichomelauncher.data.VisualizerMode
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.gesture.GestureAction
import com.ictools.ichomelauncher.gesture.GestureType
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** 設定パネルから呼ぶ操作 */
class SettingsActions(
    val setBlurEnabled: (Boolean) -> Unit,
    val setBlurRadius: (Float) -> Unit,
    val setSmoke: (Float) -> Unit,
    val setGestureAction: (GestureType, GestureAction) -> Unit,
    val resetGestures: () -> Unit,
    val setPadGestureAction: (GestureType, GestureAction) -> Unit,
    val resetPadGestures: () -> Unit,
    val resetLayout: () -> Unit,
    val openHomeSettings: () -> Unit,
    // v0.20.0〜：設定の書き出し・読み込み（結果の文を返す）
    val exportSettings: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    val importSettings: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    val setScheduleDays: (Int) -> Unit,
    val requestNotificationAccess: () -> Unit,
    val openAppInfo: () -> Unit,
    val setAppearance: (Appearance) -> Unit,
    val setMediaSettings: (MediaSettings) -> Unit,
    val requestAllFiles: () -> Unit,
    val requestUsageAccess: () -> Unit,
    val requestWriteSettings: () -> Unit,
    val setAssistMethod: (AssistMethod) -> Unit,
    val setSnap: (Boolean) -> Unit,
    val setGridSize: (Int) -> Unit,
    val alignAllToGrid: () -> Unit,
    val setOrientation: (ScreenOrientation) -> Unit,
    val applyDashboard: () -> Unit,
    val setFavoritesCategoryTabs: (Boolean) -> Unit,
    val setDrawerCategoryTabs: (Boolean) -> Unit = {},   // v0.19.0〜
    // v0.13.0〜
    val setRefreshRate: (RefreshRateMode) -> Unit,
    val setAnimations: (Boolean) -> Unit,
    val setSounds: (UiSoundSettings) -> Unit,
    val pickSound: (UiSoundEvent, Uri) -> Unit,
    val resetSound: (UiSoundEvent) -> Unit,
    val previewSound: (UiSoundEvent) -> Unit,
    // v0.14.0〜
    val setBorderSweep: (Boolean) -> Unit,
    val setMusicPulse: (Boolean) -> Unit,
    val setPadTrail: (Boolean) -> Unit,
    val setPhoneMount: (PhoneMount) -> Unit,
    val setSpeedScale: (SpeedScale) -> Unit,
    val setSpeedShowStats: (Boolean) -> Unit = {},   // v0.20.0〜
    // v0.27.0〜
    val setDriveBackground: (Boolean) -> Unit = {},
    val setHomeAction: (HomeAction) -> Unit = {},
    val setGestureCommand: (Boolean, GestureType, String) -> Unit = { _, _, _ -> },
    // v0.14.1〜
    val setPowerSave: (Boolean) -> Unit = {},
    val setPowerSaveAuto: (Boolean) -> Unit = {},
    // v0.24.0〜
    val setBootIntro: (Boolean) -> Unit = {},
    val setBootIntroSound: (Boolean) -> Unit = {},
    val playBootIntro: () -> Unit = {},
    // ページ（v0.25.0〜）
    val switchPage: (Int) -> Unit = {},
    val addPage: () -> Unit = {},
    val deleteCurrentPage: () -> Unit = {}
)

/** 省電力モードの今の状態（v0.14.1〜） */
data class PowerSaveInfo(
    val active: Boolean = false,     // 省電力モードが効いているか
    val systemSaver: Boolean = false // 端末のバッテリーセーバーが ON か
)

/** 設定パネルの中身：表示／操作／音／パネル／情報 のタブ（v0.14.0〜） */
@Composable
fun SettingsPanel(
    settings: LauncherSettings,
    blurAvailable: Boolean,
    permissions: PermissionState,
    rates: DisplayRates,
    actions: SettingsActions,
    power: PowerSaveInfo = PowerSaveInfo(),
    presets: List<LayoutPreset> = emptyList(),
    presetActions: PresetActions = PresetActions(),
    carMode: CarMode = CarMode(),
    pages: PageInfo = PageInfo(0, 1),
    mediaApps: List<MediaApp> = emptyList()
) {
    // 項目が増えたので、5 つのタブに分ける（v0.14.0〜）
    var tab by rememberSaveable { mutableStateOf(SettingsTab.DISPLAY) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 6.dp, top = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsTab.entries.forEach { t ->
                val selected = t == tab
                Text(
                    if (selected) "[${t.label}]" else " ${t.label} ",
                    color = if (selected) IhlColors.Accent else IhlColors.TextDim,
                    modifier = Modifier.clickable { tab = t }.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))
        // タブごとにスクロール位置を分ける。左右のスワイプでもタブを切り替える（v0.16.0〜）
        SlideTabContent(
            target = tab,
            order = SettingsTab.entries,
            modifier = Modifier
                .fillMaxSize()
                .swipeToSwitch { step -> tab = SettingsTab.entries.stepFrom(tab, step) }
        ) { t ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 10.dp, top = 4.dp, end = 10.dp, bottom = 24.dp)
            ) {
                when (t) {
                    SettingsTab.DISPLAY -> DisplayTab(settings, blurAvailable, permissions, rates, actions, power)
                    SettingsTab.CONTROL -> ControlTab(settings, blurAvailable, permissions, rates, actions)
                    SettingsTab.SOUND -> SoundTab(settings, blurAvailable, permissions, rates, actions, mediaApps)
                    SettingsTab.PANELS -> PanelsTab(settings, blurAvailable, permissions, rates, actions, presets, presetActions, carMode, pages)
                    SettingsTab.INFO -> InfoTab(settings, blurAvailable, permissions, rates, actions)
                }
            }
        }
    }
}

/** 設定のタブ（v0.14.0〜） */
private enum class SettingsTab(val label: String) {
    DISPLAY("表示"),
    CONTROL("操作"),
    SOUND("音"),
    PANELS("パネル"),
    INFO("情報")
}

/** 表示：背景・見た目・画面と演出 */
@Suppress("UNUSED_PARAMETER")
@Composable
private fun ColumnScope.DisplayTab(
    settings: LauncherSettings,
    blurAvailable: Boolean,
    permissions: PermissionState,
    rates: DisplayRates,
    actions: SettingsActions,
    power: PowerSaveInfo
) {
    // ---- 省電力モード（v0.14.1〜） ----
    SectionHeader("省電力モード")
    Text(
        when {
            power.active && power.systemSaver && !settings.powerSave -> "いま ON（端末のバッテリーセーバーと連動）"
            power.active -> "いま ON"
            else -> "いま OFF"
        },
        color = if (power.active) IhlColors.Accent else IhlColors.TextDim
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("省電力モード", Modifier.weight(1f))
        ToggleButton(settings.powerSave) { actions.setPowerSave(it) }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("バッテリーセーバーと連動", Modifier.weight(1f))
        ToggleButton(settings.powerSaveAuto) { actions.setPowerSaveAuto(it) }
    }
    Text(
        "ON の間は、リフレッシュレートを 60Hz にし、背景のぼかし・アニメーション・枠の光・音楽の波形と枠の光・Pad の指の跡を止めます。" +
            "下の設定はそのまま残り、OFF に戻すと元どおりです。GPS・コンパスは変えません。ターミナルの eco でも切り替えられます",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    if (power.active) {
        Text("省電力モード中は、下の一部の設定が一時的に効きません", color = IhlColors.Accent, fontSize = 10.sp, lineHeight = 13.sp)
    }

    // ---- 背景 ----
    SectionHeader("背景")
    val bg = settings.background
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("ぼかし", Modifier.weight(1f))
        ToggleButton(bg.blurEnabled) { actions.setBlurEnabled(it) }
    }
    if (!blurAvailable) {
        Text("この端末／状態ではぼかしが無効です", color = IhlColors.TextDim, fontSize = 11.sp)
    }
    LabeledSlider(
        label = "ぼかし半径",
        value = bg.blurRadiusDp,
        range = 0f..100f,
        valueText = "${bg.blurRadiusDp.roundToInt()}",
        enabled = bg.blurEnabled && blurAvailable,
        onChange = actions.setBlurRadius
    )
    LabeledSlider(
        label = "スモーク（暗さ）",
        value = bg.smokePercent,
        range = 0f..90f,
        valueText = "${bg.smokePercent.roundToInt()}%",
        enabled = true,
        onChange = actions.setSmoke
    )

    // ---- 見た目 ----
    SectionHeader("見た目")
    AppearanceSection(settings.appearance, actions.setAppearance)

    // ---- 画面・演出（v0.13.0〜） ----
    SectionHeader("画面・演出")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("リフレッシュレート", Modifier.weight(1f))
        OptionDropdown(
            current = settings.refreshRate.label,
            options = RefreshRateMode.entries.map { it.label to it },
            onSelect = actions.setRefreshRate
        )
    }
    val rateText = if (rates.max > 0f) "今 %.0fHz ／ この端末の最大 %.0fHz".format(rates.current, rates.max) else "リフレッシュレートを取得できません"
    Text(rateText, color = IhlColors.TextDim, fontSize = 11.sp)
    Text(
        "IHL を表示している間、選んだリフレッシュレートで動かすよう OS に頼みます。60Hz は電池が長持ち、最大はなめらかですが電池の減りが早くなります。実際に切り替わるかは端末の設定しだいです",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("アニメーション", Modifier.weight(1f))
        ToggleButton(settings.animations) { actions.setAnimations(it) }
    }
    Text("パネルの開閉・フォーカスの枠などの動き", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)

    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("枠を光が走る", Modifier.weight(1f))
        ToggleButton(settings.borderSweep) { actions.setBorderSweep(it) }
    }
    Text("ときどきパネルの枠を短い光が一周します（アニメーションが ON のときだけ）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("音楽に合わせて枠が光る", Modifier.weight(1f))
        ToggleButton(settings.musicPulse) { actions.setMusicPulse(it) }
    }
    Text(
        if (permissions.recordAudio) "再生中、フォーカスしているパネルの枠が音の強さで光ります"
        else "再生中、フォーカスしているパネルの枠が音の強さで光ります。「マイク」権限が必要です（情報タブの権限から許可。録音はしません）",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Pad のタッチトレイル", Modifier.weight(1f))
        ToggleButton(settings.padTrail) { actions.setPadTrail(it) }
    }
    Text("Pad パネルで指でなぞった跡を光の線で残します", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)

    // ---- 起動アニメーション（v0.24.0〜） ----
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("起動アニメーション", Modifier.weight(1f))
        ToggleButton(settings.bootIntro) { actions.setBootIntro(it) }
    }
    Text(
        "スマホを起動したあと、最初に IHL を出したときに流します。「IcTools Home Launcher」がホログラム風に打ち出され、置いてあるパネルが順番に現れます。画面をタップで飛ばせます",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("起動アニメーションの音", Modifier.weight(1f))
        ToggleButton(settings.bootIntroSound) { actions.setBootIntroSound(it) }
    }
    Text("文字を打つたびにタイプ音を鳴らします（操作音の ON/OFF とは別。音量と音の差し替えは「音」タブ）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(4.dp))
    WireButton("起動アニメーションを今すぐ再生", onClick = actions.playBootIntro)
}

/** 操作：ジェスチャー・アシスタント・タッチパッド */
@Suppress("UNUSED_PARAMETER")
@Composable
private fun ColumnScope.ControlTab(
    settings: LauncherSettings,
    blurAvailable: Boolean,
    permissions: PermissionState,
    rates: DisplayRates,
    actions: SettingsActions
) {
    // ---- ジェスチャー ----
    SectionHeader("ジェスチャー")
    Text("背景（ピンチは画面全体）", color = IhlColors.TextDim, fontSize = 11.sp)
    GestureType.entries.filter { it.onBackground }.forEach { type ->
        GestureRow(
            type, settings.gestures[type] ?: GestureAction.NONE,
            command = settings.gestureCommands[type].orEmpty(),
            onCommand = { actions.setGestureCommand(false, type, it) }
        ) { actions.setGestureAction(type, it) }
    }
    Text("run command を選ぶと、ターミナルのコマンドを 1 つ入れられます（例：preset 運転、rotate toggle、timer 3m）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(6.dp))
    WireButton("初期値に戻す", onClick = actions.resetGestures)

    // ---- ホームボタン（v0.27.0〜） ----
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("IHL を出しているときのホームボタン", Modifier.weight(1f))
        OptionDropdown(
            current = settings.homeAction.label,
            options = HomeAction.entries.map { it.label to it },
            onSelect = actions.setHomeAction
        )
    }

    Spacer(Modifier.height(8.dp))
    Text("アシスタントの起動方法（assist）")
    OptionDropdown(
        current = settings.assistMethod.id,
        options = AssistMethod.entries.map { "${it.id}  ${it.label}" to it },
        onSelect = actions.setAssistMethod
    )
    Text(
        "Gemini のアシスタント表示を直接呼ぶ公開 API は無いため、端末で効く方法を選んでください（ターミナルの assist <方法> で試せます）",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )

    // ---- タッチパッド ----
    SectionHeader("タッチパッド")
    Text("Pad パネル内での操作（ターミナルの pad で開く）", color = IhlColors.TextDim, fontSize = 11.sp)
    GestureType.entries.filter { it.onPad }.forEach { type ->
        GestureRow(
            type, settings.padGestures[type] ?: GestureAction.NONE,
            command = settings.padGestureCommands[type].orEmpty(),
            onCommand = { actions.setGestureCommand(true, type, it) }
        ) { actions.setPadGestureAction(type, it) }
    }
    Spacer(Modifier.height(6.dp))
    WireButton("初期値に戻す", onClick = actions.resetPadGestures)
}

/** 音：操作音・メディア */
@Suppress("UNUSED_PARAMETER")
@Composable
private fun ColumnScope.SoundTab(
    settings: LauncherSettings,
    blurAvailable: Boolean,
    permissions: PermissionState,
    rates: DisplayRates,
    actions: SettingsActions,
    mediaApps: List<MediaApp>
) {
    // ---- 操作音（v0.13.0〜） ----
    SectionHeader("操作音")
    SoundSection(settings.sounds, actions)

    // ---- メディア ----
    SectionHeader("メディア")
    val media = settings.media
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("キュー表示", Modifier.weight(1f))
        ToggleButton(media.showQueue) { actions.setMediaSettings(media.copy(showQueue = it)) }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("音楽波形", Modifier.weight(1f))
        ToggleButton(media.visualizerEnabled) { actions.setMediaSettings(media.copy(visualizerEnabled = it)) }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("波形の種類", Modifier.weight(1f))
        OptionDropdown(
            current = media.visualizerMode.label,
            options = VisualizerMode.entries.map { it.label to it },
            onSelect = { actions.setMediaSettings(media.copy(visualizerMode = it)) }
        )
    }
    // ---- 拾うアプリ（v0.26.0〜） ----
    Spacer(Modifier.height(10.dp))
    Text("Media に出すアプリ", color = IhlColors.Accent, fontSize = 12.sp)
    Text(
        "再生したことのあるアプリが並びます。OFF にしたアプリは Media パネルに出さず、再生ボタンなどの操作の対象にもしません（Telegram の音声メッセージなど）",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    // 外したアプリは、一覧にまだ無くても（入れ直し前など）並べて戻せるようにする
    val rows = mediaApps + media.ignoredApps.filter { pkg -> mediaApps.none { it.packageName == pkg } }.map { MediaApp(it, it) }
    if (rows.isEmpty()) {
        Text("まだありません（何か再生すると並びます）", color = IhlColors.TextDim, fontSize = 11.sp)
    }
    rows.forEach { app ->
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(app.label, maxLines = 1)
                if (app.label != app.packageName) Text(app.packageName, color = IhlColors.TextDim, fontSize = 9.sp, maxLines = 1)
            }
            ToggleButton(app.packageName !in media.ignoredApps) { on ->
                val next = if (on) media.ignoredApps - app.packageName else media.ignoredApps + app.packageName
                actions.setMediaSettings(media.copy(ignoredApps = next))
            }
        }
    }
}

/** パネル：配置・グリッド・お気に入り・スケジュール・コンパス */
@Suppress("UNUSED_PARAMETER")
@Composable
private fun ColumnScope.PanelsTab(
    settings: LauncherSettings,
    blurAvailable: Boolean,
    permissions: PermissionState,
    rates: DisplayRates,
    actions: SettingsActions,
    presets: List<LayoutPreset>,
    presetActions: PresetActions,
    carMode: CarMode,
    pages: PageInfo
) {
    // ---- ページ（v0.25.0〜） ----
    Spacer(Modifier.height(12.dp))
    PageSection(pages, actions)
    // ---- 画面プリセット（v0.18.0〜） ----
    Spacer(Modifier.height(12.dp))
    PresetSection(presets, presetActions)
    // ---- 車で自動プリセット（v0.20.0〜） ----
    Spacer(Modifier.height(12.dp))
    CarModeSection(carMode, presets, presetActions)

    // ---- パネル ----
    SectionHeader("パネル")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("グリッド（スナップ）", Modifier.weight(1f))
        ToggleButton(settings.snapEnabled) { actions.setSnap(it) }
    }
    Text("移動・リサイズでパネルの位置と端がグリッドに吸着します（ドラッグ中はグリッド線を表示）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("グリッドの間隔", Modifier.weight(1f))
        OptionDropdown(
            current = "${settings.gridSizeDp}dp",
            options = LauncherSettings.GRID_SIZE_OPTIONS.map { "${it}dp" to it },
            onSelect = actions.setGridSize
        )
    }
    Spacer(Modifier.height(4.dp))
    WireButton("今のパネルをグリッドに揃える", onClick = actions.alignAllToGrid)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("画面の向き", Modifier.weight(1f))
        OptionDropdown(settings.orientation.label, ScreenOrientation.entries.map { it.label to it }) { actions.setOrientation(it) }
    }
    Text(
        "自動回転に従う：端末の自動回転のとおり（回転ロック中はその向きのまま）／横に固定：回転ロック中でも横（スマホの向きで左右どちらの横にもなる）／縦に固定。縦と横で配置は別々に保存し、初めての向きはもう一方の配置を引き継ぐ",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    Spacer(Modifier.height(10.dp))
    WireButton("パネル配置をリセット（今の向き）", onClick = actions.resetLayout)
    Spacer(Modifier.height(6.dp))
    WireButton("ダッシュボード配置にする（今の向き）", onClick = actions.applyDashboard)
    Text("ターミナル・速度メーター・コンパス・時計を画面いっぱいに並べます（横画面は 3 列）。ほかのパネルは閉じます（固定中のパネルはそのまま）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("お気に入りのタブ", Modifier.weight(1f))
        ToggleButton(settings.favoritesCategoryTabs) { actions.setFavoritesCategoryTabs(it) }
    }
    Text("お気に入りでアプリを長押し →「グループに入れる」で専用のグループを作れます。グループが 1 つもないときはアプリの種類で分けます（種類は Apps パネルで長押し →「種類を変更」）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Apps のタブ", Modifier.weight(1f))
        ToggleButton(settings.drawerCategoryTabs) { actions.setDrawerCategoryTabs(it) }
    }
    Text("Apps パネルをアプリの種類（ゲーム・SNS など）で分けます。< > か左右のスワイプで切り替え。検索中は全部から探します", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("スケジュールの表示日数", Modifier.weight(1f))
        OptionDropdown(
            current = "${settings.scheduleDays}d",
            options = LauncherSettings.SCHEDULE_DAY_OPTIONS.map { "${it}d" to it },
            onSelect = actions.setScheduleDays
        )
    }

    // ---- 速度メーター・コンパス（v0.14.0〜） ----
    SectionHeader("速度・コンパス")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("速度メーターの目盛り", Modifier.weight(1f))
        OptionDropdown(
            current = settings.speedScale.label,
            options = SpeedScale.entries.map { it.label to it },
            onSelect = actions.setSpeedScale
        )
    }
    Text("自動：その回の最高速度に合わせて 60→120→180→240 と広がります。固定にすると走り出しに目盛りが変わりません（超えた分も数字は出ます）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("速度メーターの数値一覧", Modifier.weight(1f))
        ToggleButton(settings.speedShowStats) { actions.setSpeedShowStats(it) }
    }
    Text("OFF にするとメーターだけを大きく出します。メーターをタップしても切り替えられます（長押しで trip reset）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(8.dp))
    // 裏でもドライブ記録（v0.27.0〜）。ON にするとき通知の許可を聞く（記録中の通知を出すため）
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("走り出したら裏でもドライブ記録", Modifier.weight(1f))
        ToggleButton(settings.driveBackground) { on ->
            actions.setDriveBackground(on)
            if (on) notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Text("ドライブ記録が始まったら、通知を出して記録を続けます。ほかのアプリを開いても、画面を消しても距離と道が途切れません。止まって 5 分たつと記録は終わり、通知も消えます。通知の「記録を終える」でも止められます", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("スマホの置き方", Modifier.weight(1f))
        OptionDropdown(
            current = settings.phoneMount.label,
            options = PhoneMount.entries.map { it.label to it },
            onSelect = actions.setPhoneMount
        )
    }
    Text(
        "止まっているときのコンパスの基準です。立てて置く：スマホの背面（カメラ側）が向いている方角。縦でも横でも同じです。寝かせて置く：画面の上が向いている方角。自動：傾きから判断します。走っているときは GPS の進行方向を使います",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
}

/** 情報：権限・バージョン・ライブラリ・データの出典 */
@Suppress("UNUSED_PARAMETER")
@Composable
private fun ColumnScope.InfoTab(
    settings: LauncherSettings,
    blurAvailable: Boolean,
    permissions: PermissionState,
    rates: DisplayRates,
    actions: SettingsActions
) {
    // ---- 権限 ----
    SectionHeader("権限")
    PermissionRow("通知へのアクセス", permissions.notificationAccess, actions.requestNotificationAccess)
    Text("メディア・通知履歴で使用", color = IhlColors.TextDim, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    PermissionRow("カレンダー", permissions.calendar, actions.openAppInfo)
    Text("スケジュール・カレンダーで使用（パネルからも許可できます）", color = IhlColors.TextDim, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    PermissionRow("マイク", permissions.recordAudio, actions.openAppInfo)
    Text("音楽波形で使用（音の出力を解析するだけで録音はしません）", color = IhlColors.TextDim, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    PermissionRow("すべてのファイル", permissions.allFiles, actions.requestAllFiles)
    Text("ターミナルのファイル操作で使用", color = IhlColors.TextDim, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    PermissionRow("使用状況へのアクセス", permissions.usageStats, actions.requestUsageAccess)
    Text("稼働状況の「最近使ったアプリ」で使用", color = IhlColors.TextDim, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    PermissionRow("位置情報", permissions.fineLocation, actions.openAppInfo)
    Text("通信パネルの SSID 表示で使用（位置情報サービスの ON も必要）", color = IhlColors.TextDim, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    PermissionRow("電話", permissions.phoneState, actions.openAppInfo)
    Text("通信パネルの回線種別（5G/LTE）表示で使用", color = IhlColors.TextDim, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    PermissionRow("システム設定の変更", permissions.writeSettings, actions.requestWriteSettings)
    Text("画面の明るさの変更（Sound パネル・bright コマンド）で使用", color = IhlColors.TextDim, fontSize = 11.sp)

    // ---- バックアップ（v0.20.0〜） ----
    SectionHeader("バックアップ")
    BackupSection(actions)

    // ---- 情報 ----
    SectionHeader("情報")
    Text("IcHomeLauncher v${BuildConfig.VERSION_NAME}")
    Text("by IcTools", color = IhlColors.TextDim)
    Spacer(Modifier.height(8.dp))
    WireButton("デフォルトのホームアプリを変更", onClick = actions.openHomeSettings)
    Spacer(Modifier.height(10.dp))
    Text("使用ライブラリ", fontWeight = FontWeight.Bold)
    USED_LIBRARIES.forEach { lib ->
        Text("・${lib.name}")
        Text("    ${lib.license}", color = IhlColors.TextDim)
    }
    Spacer(Modifier.height(8.dp))
    LicenseViewer()
    Spacer(Modifier.height(10.dp))
    Text("データの出典", fontWeight = FontWeight.Bold)
    Text("・天気：Open-Meteo.com（CC BY 4.0）")
}

/**
 * 設定の書き出し・読み込み（v0.20.0〜）。
 * 書き出しは保存先を選んで JSON に。読み込みは 2 回押しで確認してから、今の設定と入れ替えて IHL を再起動する。
 */
@Composable
private fun BackupSection(actions: SettingsActions) {
    var message by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            message = "書き出し中…"
            actions.exportSettings(uri) { message = it }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        confirmImport = false
        if (uri != null) {
            message = "読み込み中…"
            actions.importSettings(uri) { message = it }
        }
    }
    Text(
        "パネル配置・プリセット・見た目・メモ・お気に入り・種類・隠したアプリ・Web の登録などをまとめて 1 つのファイルにします。ウィジェットは端末ごとなので含みません",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    Spacer(Modifier.height(6.dp))
    Row {
        WireButton("書き出す", onClick = {
            val date = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())
            exporter.launch("ihl_settings_$date.json")
        })
        Spacer(Modifier.width(6.dp))
        WireButton(if (confirmImport) "もう一度押して読み込む" else "読み込む", onClick = {
            if (confirmImport) importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            else confirmImport = true
        })
    }
    if (confirmImport) {
        Text("今の設定は読み込んだ内容に置き換わります", color = IhlColors.TextDim, fontSize = 10.sp)
    }
    message?.let { Text(it, color = IhlColors.TextDim, fontSize = 11.sp) }
}

/** 操作音：ON/OFF・音量・場面ごとの音（内蔵の電子音か、自分で選んだファイル） */
@Composable
private fun SoundSection(sounds: UiSoundSettings, actions: SettingsActions) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("操作音を鳴らす", Modifier.weight(1f))
        ToggleButton(sounds.enabled) { actions.setSounds(sounds.copy(enabled = it)) }
    }
    LabeledSlider(
        label = "音量",
        value = sounds.volume * 100f,
        range = 0f..100f,
        valueText = "${(sounds.volume * 100).roundToInt()}%",
        enabled = sounds.enabled,
        onChange = { actions.setSounds(sounds.copy(volume = it / 100f)) }
    )
    // どの音量で鳴らすか（v0.13.1〜）
    Spacer(Modifier.height(6.dp))
    Text("鳴らす音量")
    OptionDropdown(
        current = sounds.stream.label,
        options = UiSoundStream.entries.map { it.label to it },
        onSelect = { actions.setSounds(sounds.copy(stream = it)) }
    )
    // どの場面の音を選んでいるか（ファイルピッカーから戻ったときに使う）
    var picking by remember { mutableStateOf<UiSoundEvent?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val event = picking
        picking = null
        if (uri != null && event != null) actions.pickSound(event, uri)
    }
    UiSoundEvent.entries.forEach { event ->
        Spacer(Modifier.height(6.dp))
        val custom = sounds.custom[event.id]
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(event.label)
                Text(
                    custom?.name ?: "内蔵（電子音）",
                    color = IhlColors.TextDim, fontSize = 10.sp, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            WireButton("▶") { actions.previewSound(event) }
            Spacer(Modifier.width(4.dp))
            WireButton("選ぶ") {
                picking = event
                picker.launch(arrayOf("audio/*"))
            }
            if (custom != null) {
                Spacer(Modifier.width(4.dp))
                WireButton("内蔵") { actions.resetSound(event) }
            }
        }
    }
    Text(
        "「選ぶ」で端末にある音のファイル（魔王魂などからダウンロードしたもの）を場面ごとに割り当てられます。短い効果音向けです（長いファイルは途中で切れることがあります）。ファイルは端末から読むだけで、IHL の中には入れません",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
}

@Composable
private fun SectionHeader(title: String) {
    Spacer(Modifier.height(12.dp))
    Text("[ $title ]", color = IhlColors.Accent, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(6.dp))
}

/** ON/OFF 切り替え */
@Composable
internal fun ToggleButton(checked: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .border(1.dp, if (checked) IhlColors.BorderFocused else IhlColors.Border, SmallCutShape)
            .clickable { onChange(!checked) }
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(if (checked) "ON " else "OFF", color = if (checked) IhlColors.Accent else IhlColors.TextDim)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    enabled: Boolean,
    onChange: (Float) -> Unit
) {
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), color = if (enabled) IhlColors.Text else IhlColors.TextDim)
        Text(valueText, color = IhlColors.TextDim)
    }
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        enabled = enabled,
        colors = SliderDefaults.colors(
            thumbColor = IhlColors.Accent,
            activeTrackColor = IhlColors.BorderFocused,
            inactiveTrackColor = IhlColors.Line,
            disabledThumbColor = IhlColors.TextDim,
            disabledActiveTrackColor = IhlColors.Border,
            disabledInactiveTrackColor = IhlColors.Line
        )
    )
}

/** 見た目のカスタマイズ：ワイヤー色・強調色・パネル背景・形 */
@Composable
private fun AppearanceSection(a: Appearance, onChange: (Appearance) -> Unit) {
    // ワイヤーの色
    Text("ワイヤーの色")
    ColorPicker(a.wireColor, WIRE_PRESETS) { onChange(a.copy(wireColor = it)) }
    // 強調色（v0.20.0〜）：パネルのタイトル・数字・< > などの色
    Spacer(Modifier.height(8.dp))
    Text("強調色（タイトル・数字・ボタン）")
    ColorPicker(a.accentColor, WIRE_PRESETS) { onChange(a.copy(accentColor = it)) }
    // パネル背景
    Spacer(Modifier.height(8.dp))
    Text("パネル背景の色")
    ColorPicker(a.panelColor, PANEL_PRESETS) { onChange(a.copy(panelColor = it)) }
    LabeledSlider(
        label = "パネル背景の不透明度",
        value = a.panelAlpha * 100f,
        range = 10f..100f,
        valueText = "${(a.panelAlpha * 100).roundToInt()}%",
        enabled = true,
        onChange = { onChange(a.copy(panelAlpha = it / 100f)) }
    )
    // 形
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("パネルの形", Modifier.weight(1f))
        OptionDropdown(
            current = a.shape.label,
            options = PanelShapeType.entries.map { it.label to it },
            onSelect = { onChange(a.copy(shape = it)) }
        )
    }
    LabeledSlider(
        label = if (a.shape == PanelShapeType.ROUND) "角丸の大きさ" else "カットの大きさ",
        value = a.cornerDp,
        range = 0f..24f,
        valueText = "${a.cornerDp.roundToInt()}dp",
        enabled = a.shape != PanelShapeType.SQUARE,
        onChange = { onChange(a.copy(cornerDp = it)) }
    )
    Spacer(Modifier.height(6.dp))
    WireButton("見た目を初期値に戻す", onClick = { onChange(Appearance()) })
}

private val WIRE_PRESETS = listOf(
    0xFFE6E6E6, 0xFFFFFFFF, 0xFF9E9E9E, 0xFF4DD0E1, 0xFF64FFDA, 0xFF69F0AE,
    0xFFFFD740, 0xFFFF9100, 0xFFFF5252, 0xFFFF4081, 0xFFB388FF, 0xFF448AFF
).map { it.toInt() }

private val PANEL_PRESETS = listOf(
    0xFF000000, 0xFF101010, 0xFF1A1A2E, 0xFF0D1B2A, 0xFF102018, 0xFF2A1010, 0xFF202020, 0xFFFFFFFF
).map { it.toInt() }

/** 色の選択：プリセットの色見本＋RGB スライダー */
@Composable
private fun ColorPicker(color: Int, presets: List<Int>, onChange: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        presets.forEach { p ->
            Box(
                Modifier
                    .padding(end = 4.dp)
                    .size(20.dp)
                    .background(Color(p), SmallCutShape)
                    .border(1.dp, if (p == color) IhlColors.Accent else IhlColors.Line, SmallCutShape)
                    .clickable { onChange(p) }
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(20.dp).background(Color(color), SmallCutShape).border(1.dp, IhlColors.Line, SmallCutShape))
        Spacer(Modifier.width(6.dp))
        Text("#%06X".format(color and 0xFFFFFF), color = IhlColors.TextDim, modifier = Modifier.weight(1f))
        Text(
            if (expanded) "RGB ▴" else "RGB ▾",
            color = IhlColors.TextDim,
            modifier = Modifier.clickable { expanded = !expanded }.padding(4.dp)
        )
    }
    if (expanded) {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        fun rgb(nr: Int, ng: Int, nb: Int) = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        LabeledSlider("R", r.toFloat(), 0f..255f, "$r", true) { onChange(rgb(it.roundToInt(), g, b)) }
        LabeledSlider("G", g.toFloat(), 0f..255f, "$g", true) { onChange(rgb(r, it.roundToInt(), b)) }
        LabeledSlider("B", b.toFloat(), 0f..255f, "$b", true) { onChange(rgb(r, g, it.roundToInt())) }
    }
}

/** ジェスチャー1件分：名前とアクション選択ドロップダウン。run command のときは、その下にコマンドの入力欄 */
@Composable
private fun GestureRow(
    type: GestureType,
    action: GestureAction,
    command: String = "",
    onCommand: (String) -> Unit = {},
    onSelect: (GestureAction) -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(type.id, Modifier.weight(1f))
        OptionDropdown(
            current = action.id,
            options = GestureAction.entries.map { it.id to it },
            dim = action == GestureAction.NONE,
            onSelect = onSelect
        )
    }
    if (action == GestureAction.RUN_COMMAND) {
        // 打っている間は手元で持ち、確定（キーボードの完了）か欄を離れたときに保存する
        var text by remember(type, command) { mutableStateOf(command) }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, bottom = 4.dp)
                .border(1.dp, IhlColors.Border, SmallCutShape)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("ihl: ", color = IhlColors.Accent, fontSize = 12.sp)
            Box(Modifier.weight(1f)) {
                if (text.isEmpty()) Text("コマンド（例：preset 運転）", color = IhlColors.TextDim, fontSize = 12.sp)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.replace("\n", " ") },
                    singleLine = true,
                    textStyle = IhlTextStyle,
                    cursorBrush = SolidColor(IhlColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onCommand(text.trim()) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { if (!it.isFocused && text.trim() != command) onCommand(text.trim()) }
                )
            }
        }
    }
}

/** 選択肢のドロップダウン */
@Composable
internal fun <T> OptionDropdown(current: String, options: List<Pair<String, T>>, dim: Boolean = false, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .border(1.dp, IhlColors.Border, SmallCutShape)
                .clickable { expanded = true }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text("$current ▾", color = if (dim) IhlColors.TextDim else IhlColors.Text)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (label, value) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    }
                )
            }
        }
    }
}

/** 権限1件分：状態と設定ボタン */
@Composable
private fun PermissionRow(label: String, granted: Boolean, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text(if (granted) "OK " else "未許可", color = if (granted) IhlColors.Accent else IhlColors.TextDim)
        Spacer(Modifier.width(8.dp))
        WireButton("設定", onClick = onOpen)
    }
}

/** ライセンス全文（assets に同梱）の表示・非表示 */
@Composable
private fun LicenseViewer() {
    var shown by remember { mutableStateOf(false) }
    val context = LocalContext.current
    WireButton(if (shown) "ライセンス全文を閉じる" else "ライセンス全文（Apache 2.0）", onClick = { shown = !shown })
    if (shown) {
        val text by produceState("loading...") {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open(APACHE_LICENSE_ASSET).bufferedReader().use { it.readText() }
                }.getOrDefault("ライセンスファイルを読み込めませんでした")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(text, fontSize = 10.sp, lineHeight = 13.sp, color = IhlColors.TextDim)
    }
}

/** ページ（v0.25.0〜）：今のページ・ページを足す・今のページを消す */
@Composable
private fun PageSection(pages: PageInfo, actions: SettingsActions) {
    SectionHeader("ページ")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("今のページ", Modifier.weight(1f))
        Text("<", color = if (pages.current > 0) IhlColors.Accent else IhlColors.TextDim,
            modifier = Modifier.clickable(enabled = pages.current > 0) { actions.switchPage(pages.current - 1) }.padding(horizontal = 10.dp, vertical = 4.dp))
        Text("${pages.current + 1} / ${pages.count}", color = IhlColors.Accent)
        Text(">", color = if (pages.current < pages.count - 1) IhlColors.Accent else IhlColors.TextDim,
            modifier = Modifier.clickable(enabled = pages.current < pages.count - 1) { actions.switchPage(pages.current + 1) }.padding(horizontal = 10.dp, vertical = 4.dp))
    }
    Text(
        "ページごとにパネルの配置（縦・横それぞれ）を持てます。空いた所を左右にスワイプ、画面の下の点をタップ、ターミナルの page コマンド、Pad で切り替え。画面プリセットは今のページに当てはまります",
        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
    )
    Spacer(Modifier.height(4.dp))
    if (pages.count < PanelRepository.MAX_PAGES) {
        WireButton("ページを足す（${pages.count + 1} ページ目）", onClick = actions.addPage)
    } else {
        Text("ページは ${PanelRepository.MAX_PAGES} つまでです", color = IhlColors.TextDim, fontSize = 11.sp)
    }
    if (pages.count > 1) {
        Spacer(Modifier.height(6.dp))
        // 押し間違えで配置が消えないよう、2 回押しで消す（ページが変わったら取り消し）
        var confirm by remember(pages) { mutableStateOf(false) }
        WireButton(if (confirm) "もう一度押すと ${pages.current + 1} ページ目を消します" else "今のページを消す（${pages.current + 1} ページ目）") {
            if (confirm) { confirm = false; actions.deleteCurrentPage() } else confirm = true
        }
        Text("消したページの配置と、そのページ専用のお気に入りは元に戻せません（共通のお気に入りはそのまま）", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    }
}
