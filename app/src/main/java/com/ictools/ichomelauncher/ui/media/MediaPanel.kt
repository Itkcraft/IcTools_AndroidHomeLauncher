package com.ictools.ichomelauncher.ui.media

import com.ictools.ichomelauncher.ui.common.SlideTabContent
import com.ictools.ichomelauncher.ui.common.stepFrom
import com.ictools.ichomelauncher.ui.common.swipeToSwitch
import com.ictools.ichomelauncher.ui.common.rememberIsStarted
import android.Manifest
import android.os.SystemClock
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ictools.ichomelauncher.data.VisualizerHub
import com.ictools.ichomelauncher.data.EqState
import com.ictools.ichomelauncher.data.MediaInfo
import com.ictools.ichomelauncher.data.MediaSettings
import com.ictools.ichomelauncher.data.VisualizerMode
import com.ictools.ichomelauncher.ui.common.PermissionPrompt
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.common.formatDuration
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** メディアパネルから呼ぶ操作 */
class MediaActions(
    val playPause: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val seek: (Long) -> Unit,
    val skipToQueueItem: (Long) -> Unit,
    val openPlayer: () -> Unit,
    val requestAccess: () -> Unit,
    val openAppInfo: () -> Unit,
    val onPermissionResult: () -> Unit,
    val eqSetEnabled: (Boolean) -> Unit,
    val eqSelectPreset: (Int) -> Unit,
    val eqSetBand: (Int, Int) -> Unit,
    val eqReset: () -> Unit
)

/** メディアパネルの状態 */
class MediaPanelState(
    val media: MediaInfo?,
    val hasNotificationAccess: Boolean,
    val hasRecordAudio: Boolean,
    val settings: MediaSettings,
    val eq: EqState,
    val visualizer: VisualizerHub     // 音の解析（共有。v0.14.0〜）
)

private enum class MediaTab(val label: String) { QUEUE("Queue"), EQ("EQ") }

/** 曲情報の並べ方（パネルの形で切り替える。v0.12.0〜） */
private enum class MediaLayout {
    COMPACT, // 小さめ：アートは小さく横に、文字を右に（従来の形）
    BIG_ART, // 縦長で背が高い：アートを大きく上に、文字は中央寄せ
    WIDE,    // 横長：アートを左に大きく、文字と操作を右に（横画面向け）
    MINI,    // 低い：アート｜曲名・細い再生バー・小さい操作ボタン（波形は背景に薄く。v0.14.0〜）
    STRIP    // とても低い：1 行に曲名と操作ボタン、下端に再生位置の線（v0.14.0〜）
}

/**
 * メディアパネルの中身。
 * 曲情報 → 波形 → 再生バー → 操作ボタン → キュー／EQ のタブ。
 * パネルの形に合わせて、アートの大きさと並べ方を変える（v0.12.0〜）。
 * アートの色を取り出して、光（グロー）・再生バー・再生ボタン・波形の色に使う。
 */
@Composable
fun MediaPanel(state: MediaPanelState, actions: MediaActions) {
    if (!state.hasNotificationAccess) {
        NotificationAccessPrompt(actions.requestAccess, actions.openAppInfo)
        return
    }
    val media = state.media
    // アートから取り出した色（無ければ枠線の色）。曲が変わったらゆっくり色を変える
    val artColor = rememberArtColor(media?.art)
    val tint by animateColorAsState(artColor ?: IhlColors.BorderFocused, animationSpec = tween(600), label = "media-tint")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        // 波形（許可済みなら 46dp、未許可なら説明 126dp）の分
        val visualizerHeight = when {
            !state.settings.visualizerEnabled -> 0.dp
            state.hasRecordAudio -> 46.dp
            else -> 126.dp
        }
        // 従来の形（COMPACT）が切れずに入る高さ。これより低いときは小さい形にする
        val compactNeed = (if (state.settings.visualizerEnabled && state.hasRecordAudio) 212.dp else 166.dp)
        val layout = when {
            h < 96.dp -> MediaLayout.STRIP
            w > h * 1.25f && w >= 340.dp && h >= 150.dp -> MediaLayout.WIDE
            h < compactNeed && !(w > h * 1.25f && w >= 340.dp && h >= 150.dp) -> MediaLayout.MINI
            h >= 460.dp && w >= 220.dp -> MediaLayout.BIG_ART
            else -> MediaLayout.COMPACT
        }
        // 各形で Queue / EQ のタブを出せるか（形の中の判定と同じ条件）
        val wideSideTabs = w >= 620.dp
        val wideTabsBelow = !wideSideTabs && h >= 300.dp + visualizerHeight
        val bigArtSize = minOf(w - 40.dp, h * 0.36f, 260.dp)
        val bigArtTabs = h >= bigArtSize + 330.dp + visualizerHeight
        val compactTabs = h >= TABS_MIN_PANEL_HEIGHT + visualizerHeight
        val tabsVisible = when (layout) {
            MediaLayout.WIDE -> wideSideTabs || wideTabsBelow
            MediaLayout.BIG_ART -> bigArtTabs
            MediaLayout.COMPACT -> compactTabs
            MediaLayout.MINI, MediaLayout.STRIP -> false
        }
        // タブが見えないときは、左にスワイプでキューの画面、右にスワイプで再生画面に戻る（v0.22.0〜）
        val queuePage = !tabsVisible && state.settings.showQueue
        var page by rememberSaveable { mutableStateOf(MediaPage.PLAYER) }
        val shownPage = if (queuePage) page else MediaPage.PLAYER
        SlideTabContent(
            target = shownPage,
            order = MediaPage.entries,
            modifier = Modifier
                .fillMaxSize()
                .swipeToSwitch(enabled = queuePage) { step -> page = if (step > 0) MediaPage.QUEUE else MediaPage.PLAYER }
        ) { p ->
            if (p == MediaPage.QUEUE) {
                QueuePage(media, actions) { page = MediaPage.PLAYER }
                return@SlideTabContent
            }
        when (layout) {
            MediaLayout.WIDE -> {
                // 横長：アート｜曲情報と操作｜（十分に広ければ）キュー／EQ
                val sideTabs = wideSideTabs
                val artSize = minOf(h - 20.dp, w * (if (sideTabs) 0.3f else 0.4f))
                Row(
                    Modifier.fillMaxSize().padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlbumArt(media, artSize, tint, actions.openPlayer)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        // 縦に余裕があれば、曲情報の下にタブも出す
                        val tabsBelow = wideTabsBelow
                        NowPlaying(state, media, actions, tint, centered = false, showTabs = tabsBelow, compactHint = false)
                    }
                    if (sideTabs) {
                        Spacer(Modifier.width(12.dp))
                        Box(Modifier.width(1.dp).fillMaxHeight().background(IhlColors.Line))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(0.8f).fillMaxHeight()) { MediaTabs(state, media, actions) }
                    }
                }
            }
            MediaLayout.BIG_ART -> {
                // 縦長：アートを大きく上に
                val artSize = bigArtSize
                val showTabs = bigArtTabs
                Column(
                    Modifier.fillMaxSize().padding(start = 10.dp, top = 12.dp, end = 10.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AlbumArt(media, artSize, tint, actions.openPlayer)
                    Spacer(Modifier.height(12.dp))
                    NowPlaying(state, media, actions, tint, centered = true, showTabs = showTabs, compactHint = !showTabs)
                }
            }
            MediaLayout.MINI -> MiniPlayer(state, media, actions, tint, w, h)
            MediaLayout.STRIP -> StripPlayer(state, media, actions, tint, w, h)
            MediaLayout.COMPACT -> {
                // パネルが低いときは Queue / EQ を出さない（はみ出して途中で切れるため）
                val showTabs = compactTabs
                Column(Modifier.fillMaxSize().padding(start = 10.dp, top = 8.dp, end = 10.dp, bottom = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        AlbumArt(media, 56.dp, tint, actions.openPlayer)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) { TrackText(media, actions.openPlayer, centered = false) }
                    }
                    NowPlaying(state, media, actions, tint, centered = false, showTabs = showTabs, compactHint = !showTabs, showText = false)
                }
            }
        }
        }
    }
}

/** 再生画面とキューの画面（タブが出せない小さいパネル用、v0.22.0〜） */
private enum class MediaPage { PLAYER, QUEUE }

/** キューの画面（パネル全体）。見出しの「← 再生」を押すか右にスワイプで再生画面に戻る */
@Composable
private fun QueuePage(media: MediaInfo?, actions: MediaActions, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(start = 10.dp, top = 6.dp, end = 10.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("[Queue]", color = IhlColors.Accent, modifier = Modifier.weight(1f))
            Text(
                "← 再生",
                color = IhlColors.TextDim,
                modifier = Modifier.clickable(onClick = onBack).padding(start = 8.dp, top = 2.dp, bottom = 2.dp)
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))
        Box(Modifier.weight(1f).fillMaxWidth()) { QueueView(media, actions.skipToQueueItem) }
    }
}

/** Queue / EQ タブを表示するのに必要なパネル本体の高さ（波形を除く。これより低いと曲情報と操作ボタンだけ） */
private val TABS_MIN_PANEL_HEIGHT = 250.dp

/**
 * 曲情報（任意）・波形・再生バー・操作ボタン・タブをまとめて縦に並べる。
 * Column の中で呼ぶ（タブは残りの高さをすべて使う）。
 */
@Composable
private fun ColumnScope.NowPlaying(
    state: MediaPanelState,
    media: MediaInfo?,
    actions: MediaActions,
    tint: Color,
    centered: Boolean,
    showTabs: Boolean,
    compactHint: Boolean,
    showText: Boolean = true
) {
    // ---- 曲情報（タップで再生アプリを開く） ----
    if (showText) TrackText(media, actions.openPlayer, centered)
    // ---- 音楽波形 ----
    if (state.settings.visualizerEnabled) {
        Spacer(Modifier.height(6.dp))
        VisualizerView(
            hub = state.visualizer,
            mode = state.settings.visualizerMode,
            hasPermission = state.hasRecordAudio,
            color = tint,
            onPermissionResult = actions.onPermissionResult,
            openAppInfo = actions.openAppInfo
        )
    }
    // ---- 再生バー ----
    Spacer(Modifier.height(6.dp))
    if (media != null) ProgressBar(media, tint, actions.seek)
    // ---- 操作ボタン ----
    Spacer(Modifier.height(4.dp))
    Controls(media, tint, actions)
    // ---- キュー／EQ ----
    if (showTabs) {
        Spacer(Modifier.height(6.dp))
        Column(Modifier.weight(1f).fillMaxWidth()) { MediaTabs(state, media, actions) }
    } else if (compactHint) {
        Spacer(Modifier.weight(1f))
        Text(
            if (state.settings.showQueue) "左にスワイプで Queue（広げると EQ も表示）" else "パネルを広げると Queue / EQ を表示します",
            color = IhlColors.TextDim,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 16.dp)
        )
    }
}

/** Queue / EQ のタブと中身（残りの高さをすべて使う） */
@Composable
private fun ColumnScope.MediaTabs(state: MediaPanelState, media: MediaInfo?, actions: MediaActions) {
    val tabs = if (state.settings.showQueue) MediaTab.entries else listOf(MediaTab.EQ)
    var tab by rememberSaveable { mutableStateOf(MediaTab.QUEUE) }
    val current = if (tab in tabs) tab else tabs.first()
    Row(verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { t ->
            val selected = t == current
            Text(
                if (selected) "[${t.label}]" else " ${t.label} ",
                color = if (selected) IhlColors.Accent else IhlColors.TextDim,
                modifier = Modifier.clickable { tab = t }.padding(end = 4.dp, top = 2.dp, bottom = 2.dp)
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))
    // 左右のスワイプでも Queue / EQ を切り替える（v0.16.0〜。EQ のスライダーを動かしているときは反応しない）
    SlideTabContent(
        target = current,
        order = tabs,
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .swipeToSwitch(enabled = tabs.size > 1) { step -> tab = tabs.stepFrom(current, step) }
    ) { t ->
        Box(Modifier.fillMaxSize()) {
            when (t) {
                MediaTab.QUEUE -> QueueView(media, actions.skipToQueueItem)
                MediaTab.EQ -> EqView(media, state.eq, actions)
            }
        }
    }
}

/** アルバムアート。後ろにアートの色でぼんやり光らせる（タップで再生アプリを開く） */
@Composable
private fun AlbumArt(media: MediaInfo?, size: Dp, tint: Color, onOpen: () -> Unit) {
    val playing = media?.isPlaying == true
    // 再生中は光を強く、止まっているときは弱く
    val glow by animateFloatAsState(if (playing) 0.45f else 0.18f, animationSpec = tween(500), label = "art-glow")
    Box(
        Modifier
            .size(size)
            .drawBehind {
                // アートより一回り大きい円形のグラデーション（枠の外まで光る）
                val r = this.size.maxDimension * 0.85f
                drawCircle(
                    Brush.radialGradient(
                        listOf(tint.copy(alpha = glow), Color.Transparent),
                        center = center,
                        radius = r
                    ),
                    radius = r,
                    center = center
                )
            }
            .clip(SmallCutShape)
            .border(1.dp, tint.copy(alpha = 0.7f), SmallCutShape)
            .clickable(onClick = onOpen)
    ) {
        val art = media?.art
        if (art != null) {
            Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            // アートが無いときは音符の代わりに波線を描く
            Canvas(Modifier.fillMaxSize().background(IhlColors.Line)) {
                val y = this.size.height / 2
                val path = Path()
                val steps = 24
                for (i in 0..steps) {
                    val x = this.size.width * i / steps
                    val yy = y + sin(i / steps.toFloat() * Math.PI * 4).toFloat() * this.size.height * 0.12f
                    if (i == 0) path.moveTo(x, yy) else path.lineTo(x, yy)
                }
                drawPath(path, tint.copy(alpha = 0.6f), style = Stroke(width = 1.5.dp.toPx()))
            }
        }
    }
}

/** 曲名（長いときは流れる）・アーティスト・再生アプリ */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackText(media: MediaInfo?, onOpen: () -> Unit, centered: Boolean) {
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    ) {
        if (media == null) {
            Text("no media yet", color = IhlColors.TextDim, textAlign = align)
            return@Column
        }
        Text(
            media.title.ifEmpty { "(unknown)" },
            color = IhlColors.Accent,
            fontSize = 16.sp,
            maxLines = 1,
            textAlign = align,
            // 入りきらない曲名は横に流す（再生中のみ。止まっているときは途中で切る）
            modifier = if (media.isPlaying) Modifier.basicMarquee(initialDelayMillis = 1500) else Modifier,
            overflow = if (media.isPlaying) TextOverflow.Clip else TextOverflow.Ellipsis
        )
        Text(media.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align)
        val suffix = if (media.active) "" else "  (stopped)"
        Text(
            media.appLabel + suffix,
            color = IhlColors.TextDim,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align
        )
    }
}

/**
 * 小さいパネル用（v0.14.0〜）：アート｜曲名・アーティスト・細い再生バー・小さい操作ボタン。
 * 波形は背景に薄く描く（場所を取らないように）。幅が狭いときはアートを省く。
 */
@Composable
private fun MiniPlayer(state: MediaPanelState, media: MediaInfo?, actions: MediaActions, tint: Color, w: Dp, h: Dp) {
    Box(Modifier.fillMaxSize()) {
        if (state.settings.visualizerEnabled && state.hasRecordAudio) {
            VisualizerCanvas(
                state.visualizer, state.settings.visualizerMode, tint.copy(alpha = 0.28f),
                Modifier.fillMaxWidth().fillMaxHeight(0.6f).align(Alignment.Center), strokeDp = 1.5f, showStatus = false
            )
        }
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (w >= 200.dp) {
                AlbumArt(media, minOf(h - 16.dp, 84.dp, w * 0.3f), tint, actions.openPlayer)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                MiniTrackText(media, actions.openPlayer)
                if (media != null) ProgressBar(media, tint, actions.seek, barHeight = 14.dp, showTimes = false, thin = true)
                MiniControls(media, tint, actions, if (h >= 120.dp) 42.dp else 36.dp)
            }
        }
    }
}

/** とても低いパネル用（v0.14.0〜）：1 行に曲名と操作ボタン、下端に再生位置の線 */
@Composable
private fun StripPlayer(state: MediaPanelState, media: MediaInfo?, actions: MediaActions, tint: Color, w: Dp, h: Dp) {
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxSize().padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (w >= 200.dp && h >= 44.dp) {
                AlbumArt(media, minOf(h - 18.dp, 56.dp), tint, actions.openPlayer)
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) { MiniTrackText(media, actions.openPlayer) }
            val size = minOf(h - 18.dp, 40.dp).coerceAtLeast(24.dp)
            if (w >= 170.dp) ControlButton(ControlIcon.PREVIOUS, size * 0.8f, tint, actions.previous)
            ControlButton(if (media?.isPlaying == true) ControlIcon.PAUSE else ControlIcon.PLAY, size, tint, actions.playPause, primary = true)
            ControlButton(ControlIcon.NEXT, size * 0.8f, tint, actions.next)
        }
        if (media != null) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp)) {
                ProgressBar(media, tint, actions.seek, barHeight = 12.dp, showTimes = false, thin = true)
            }
        }
    }
}

/** 小さい形の曲名（14sp、再生中は流れる）とアーティスト（1 行） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniTrackText(media: MediaInfo?, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        if (media == null) {
            Text("no media yet", color = IhlColors.TextDim, fontSize = 12.sp, maxLines = 1)
            return@Column
        }
        Text(
            media.title.ifEmpty { "(unknown)" },
            color = IhlColors.Accent,
            fontSize = 14.sp,
            maxLines = 1,
            modifier = if (media.isPlaying) Modifier.basicMarquee(initialDelayMillis = 1500) else Modifier,
            overflow = if (media.isPlaying) TextOverflow.Clip else TextOverflow.Ellipsis
        )
        val sub = listOf(media.artist, media.appLabel).filter { it.isNotEmpty() }.joinToString(" · ")
        Text(sub, color = IhlColors.TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 小さい形の操作ボタン（前の曲・再生／一時停止・次の曲） */
@Composable
private fun MiniControls(media: MediaInfo?, tint: Color, actions: MediaActions, playSize: Dp) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ControlButton(ControlIcon.PREVIOUS, playSize * 0.8f, tint, actions.previous)
        ControlButton(if (media?.isPlaying == true) ControlIcon.PAUSE else ControlIcon.PLAY, playSize, tint, actions.playPause, primary = true)
        ControlButton(ControlIcon.NEXT, playSize * 0.8f, tint, actions.next)
    }
}

/** 再生位置バー（長さが分かる場合のみ）。タップ、または左右にドラッグした位置へシーク */
@Composable
private fun ProgressBar(
    media: MediaInfo,
    tint: Color,
    onSeek: (Long) -> Unit,
    barHeight: Dp = 22.dp,     // 触れる高さ
    showTimes: Boolean = true, // 下に経過・残り時間を出す
    thin: Boolean = false      // 線とつまみを細く（小さいパネル用）
) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // 再生中は 0.5 秒ごとに表示を更新（IHL が裏に回っている間は止める：v0.14.1〜）
    val started = rememberIsStarted()
    LaunchedEffect(media.isPlaying, media.positionUpdatedAt, started) {
        while (media.isPlaying && started) {
            now = SystemClock.elapsedRealtime()
            delay(500)
        }
        now = SystemClock.elapsedRealtime()
    }
    val duration = media.durationMs
    val position = media.currentPosition(now)
    if (duration <= 0) {
        if (showTimes) Text(formatDuration(position), color = IhlColors.TextDim)
        return
    }
    // ドラッグ中の位置（0〜1）。指を離したらシークして null に戻す
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    val line = IhlColors.Line
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(barHeight)
            .pointerInput(duration, media.active) {
                if (!media.active) return@pointerInput
                detectTapGestures { offset -> onSeek((offset.x / size.width * duration).toLong().coerceIn(0, duration)) }
            }
            .pointerInput(duration, media.active) {
                if (!media.active) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset -> dragFraction = (offset.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = {
                        dragFraction?.let { onSeek((it * duration).toLong().coerceIn(0, duration)) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null }
                ) { change, _ ->
                    change.consume()
                    dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            }
    ) {
        val y = size.height / 2
        val x = size.width * fraction
        val stroke = (if (thin) 2 else 3).dp.toPx()
        drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(0f, y), Offset(x, y), strokeWidth = stroke, cap = StrokeCap.Round)
        // つまみ：ドラッグ中は大きく
        val knob = if (dragFraction != null) (if (thin) 6 else 8) else (if (thin) 3 else 5)
        drawCircle(tint, radius = knob.dp.toPx(), center = Offset(x, y))
    }
    if (dragFraction != null && !showTimes) {
        // 時間を出さない形でも、ドラッグ中だけは指の位置の時間を出す
        Text(formatDuration((dragFraction!! * duration).toLong()), color = IhlColors.Accent, fontSize = 10.sp)
    }
    if (showTimes) Row(Modifier.fillMaxWidth()) {
        // ドラッグ中は指の位置の時間を出す
        val shown = dragFraction?.let { (it * duration).toLong() } ?: position
        Text(formatDuration(shown), color = if (dragFraction != null) IhlColors.Accent else IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
        Text("-" + formatDuration((duration - shown).coerceAtLeast(0)), color = IhlColors.TextDim, fontSize = 11.sp)
    }
}

/** 操作ボタンの種類（記号は Canvas で描く） */
private enum class ControlIcon { PREVIOUS, BACK10, PLAY, PAUSE, FORWARD10, NEXT }

/** 操作ボタンの列：前の曲・10 秒戻る・再生／一時停止・10 秒進む・次の曲（狭いときは 10 秒の 2 つを省く） */
@Composable
private fun Controls(media: MediaInfo?, tint: Color, actions: MediaActions) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val canSeek = media != null && media.active && media.durationMs > 0
        val showSkip10 = canSeek && maxWidth >= 260.dp
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlButton(ControlIcon.PREVIOUS, 40.dp, tint, actions.previous)
            if (showSkip10) {
                ControlButton(ControlIcon.BACK10, 36.dp, tint, onClick = {
                    actions.seek((media.currentPosition() - 10_000).coerceAtLeast(0))
                })
            }
            ControlButton(if (media?.isPlaying == true) ControlIcon.PAUSE else ControlIcon.PLAY, 52.dp, tint, actions.playPause, primary = true)
            if (showSkip10) {
                ControlButton(ControlIcon.FORWARD10, 36.dp, tint, onClick = {
                    actions.seek((media.currentPosition() + 10_000).coerceAtMost(media.durationMs))
                })
            }
            ControlButton(ControlIcon.NEXT, 40.dp, tint, actions.next)
        }
    }
}

/**
 * 操作ボタン 1 つ。押している間は少し縮む。
 * [primary]（再生／一時停止）はアートの色の丸枠で囲んで大きく見せる。
 */
@Composable
private fun ControlButton(icon: ControlIcon, size: Dp, tint: Color, onClick: () -> Unit, primary: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, animationSpec = tween(90), label = "control-press")
    val textStyle = LocalTextStyle.current
    val measurer = rememberTextMeasurer()
    val iconColor = IhlColors.Accent
    Canvas(
        Modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        val c = center
        val s = this.size.minDimension
        if (primary) {
            drawCircle(tint.copy(alpha = 0.18f), radius = s / 2f - 1.dp.toPx(), center = c)
            drawCircle(tint, radius = s / 2f - 1.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
        }
        val u = s * (if (primary) 0.2f else 0.24f)   // 記号の大きさの基準
        when (icon) {
            ControlIcon.PLAY -> {
                // 右向きの三角（見た目の重心を合わせるため少し右へ）
                val p = Path().apply {
                    moveTo(c.x - u * 0.7f, c.y - u)
                    lineTo(c.x + u * 1.0f, c.y)
                    lineTo(c.x - u * 0.7f, c.y + u)
                    close()
                }
                drawPath(p, iconColor)
            }
            ControlIcon.PAUSE -> {
                val bw = u * 0.55f
                drawRect(iconColor, Offset(c.x - u * 0.75f, c.y - u), Size(bw, u * 2))
                drawRect(iconColor, Offset(c.x + u * 0.2f, c.y - u), Size(bw, u * 2))
            }
            ControlIcon.PREVIOUS, ControlIcon.NEXT -> {
                // 縦棒＋三角（前の曲は左向き、次の曲は右向き）
                val dir = if (icon == ControlIcon.NEXT) 1f else -1f
                val p = Path().apply {
                    moveTo(c.x - dir * u * 0.8f, c.y - u * 0.9f)
                    lineTo(c.x + dir * u * 0.6f, c.y)
                    lineTo(c.x - dir * u * 0.8f, c.y + u * 0.9f)
                    close()
                }
                drawPath(p, iconColor)
                val barX = c.x + dir * u * 0.75f - u * 0.15f
                drawRect(iconColor, Offset(barX, c.y - u * 0.9f), Size(u * 0.3f, u * 1.8f))
            }
            ControlIcon.BACK10, ControlIcon.FORWARD10 -> {
                // 円弧の矢印と「10」
                val dir = if (icon == ControlIcon.FORWARD10) 1f else -1f
                val r = s * 0.32f
                val start = if (dir > 0) -60f else -120f
                val sweep = 300f * dir
                drawArc(
                    iconColor.copy(alpha = 0.85f),
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2, r * 2),
                    style = Stroke(1.2.dp.toPx())
                )
                // 矢印の先（円弧の始点に小さな三角）
                val a = Math.toRadians(start.toDouble())
                val tip = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
                val head = Path().apply {
                    moveTo(tip.x + dir * 4.dp.toPx(), tip.y)
                    lineTo(tip.x - dir * 1.dp.toPx(), tip.y - 3.5.dp.toPx())
                    lineTo(tip.x - dir * 1.dp.toPx(), tip.y + 3.5.dp.toPx())
                    close()
                }
                drawPath(head, iconColor.copy(alpha = 0.85f))
                val layout = measurer.measure("10", textStyle.copy(color = iconColor, fontSize = (s * 0.26f).toSp()))
                drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f))
            }
        }
    }
}

/**
 * アルバムアートから「その曲らしい色」を取り出す（追加ライブラリなし）。
 * 16×16 に縮めて、鮮やかな画素ほど重く平均し、暗すぎる・薄すぎる色は見やすく持ち上げる。
 * アートが無い・読めないときは null。
 */
@Composable
private fun rememberArtColor(art: ImageBitmap?): Color? {
    val result by produceState<Color?>(null, art) {
        value = if (art == null) null else withContext(Dispatchers.Default) { extractArtColor(art) }
    }
    return result
}

private fun extractArtColor(art: ImageBitmap): Color? = runCatching {
    var src = art.asAndroidBitmap()
    // ハードウェア上の画像は画素を読めないので、ふつうの画像に写す
    if (src.config == Bitmap.Config.HARDWARE) src = src.copy(Bitmap.Config.ARGB_8888, false)
    val small = Bitmap.createScaledBitmap(src, 16, 16, true)
    var r = 0.0
    var g = 0.0
    var b = 0.0
    var total = 0.0
    val hsv = FloatArray(3)
    for (y in 0 until small.height) {
        for (x in 0 until small.width) {
            val p = small.getPixel(x, y)
            android.graphics.Color.colorToHSV(p, hsv)
            // 鮮やかで、暗すぎない画素ほど重く数える
            val weight = (hsv[1] * hsv[1] * hsv[2]).toDouble() + 0.02
            r += android.graphics.Color.red(p) * weight
            g += android.graphics.Color.green(p) * weight
            b += android.graphics.Color.blue(p) * weight
            total += weight
        }
    }
    if (total <= 0.0) return null
    val avg = android.graphics.Color.rgb((r / total).toInt(), (g / total).toInt(), (b / total).toInt())
    android.graphics.Color.colorToHSV(avg, hsv)
    // 暗い背景の上で見えるよう、明るさと鮮やかさの下限をつける
    hsv[1] = hsv[1].coerceIn(0.25f, 0.85f)
    hsv[2] = hsv[2].coerceIn(0.75f, 1f)
    Color(android.graphics.Color.HSVToColor(hsv))
}.getOrNull()

// ---- キュー ----

@Composable
private fun QueueView(media: MediaInfo?, onSkip: (Long) -> Unit) {
    val queue = media?.queue
    if (queue == null || queue.items.isEmpty()) {
        Text("キュー情報を取得できません", color = IhlColors.TextDim, modifier = Modifier.padding(top = 6.dp))
        return
    }
    Column(Modifier.fillMaxSize()) {
        val next = queue.next
        Text(
            "next: ${next?.title ?: "-"}",
            color = IhlColors.Accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (queue.title.isNotEmpty()) Text(queue.title, color = IhlColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(queue.items, key = { it.id }) { item ->
                val playing = item.id == queue.activeId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = media.active) { onSkip(item.id) }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (playing) "> " else "  ", color = IhlColors.Accent)
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = if (playing) IhlColors.Accent else IhlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (item.subtitle.isNotEmpty()) {
                            Text(item.subtitle, color = IhlColors.TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

// ---- EQ ----

@Composable
private fun EqView(media: MediaInfo?, eq: EqState, actions: MediaActions) {
    val settings = eq.settings
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 6.dp, end = 14.dp, bottom = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("EQ", Modifier.weight(1f))
            WireButton(if (settings.enabled) "ON " else "OFF", onClick = { actions.eqSetEnabled(!settings.enabled) })
        }
        // 対応状況
        val supported = media != null && eq.sessions.containsKey(media.packageName)
        val status = when {
            media == null -> "再生中のアプリがありません"
            !supported -> "このアプリはEQに対応していません"
            else -> "対象: ${media.appLabel}"
        }
        Text(status, color = if (supported) IhlColors.Text else IhlColors.TextDim, fontSize = 11.sp)
        if (!supported) {
            Text(
                "※ 再生開始時に通知を送るアプリのみ対応。IHL 起動前に再生を始めた場合は、曲を変えるか再生し直してください。",
                color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp
            )
        }
        eq.error?.let { Text(it, color = IhlColors.Accent, fontSize = 11.sp) }

        if (eq.bands.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("対応アプリの再生中に EQ を ON にすると、バンドを調整できます", color = IhlColors.TextDim, fontSize = 11.sp)
            return@Column
        }
        // プリセット
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("preset", Modifier.weight(1f))
            var expanded by remember { mutableStateOf(false) }
            Box {
                WireButton("${eq.presets.getOrNull(settings.preset) ?: "custom"} ▾", onClick = { expanded = true })
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("custom") }, onClick = { expanded = false; actions.eqSelectPreset(-1) })
                    eq.presets.forEachIndexed { i, name ->
                        DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; actions.eqSelectPreset(i) })
                    }
                }
            }
        }
        // バンドごとのスライダー
        eq.bands.forEachIndexed { i, band ->
            val level = settings.levels.getOrNull(i) ?: 0
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(formatHz(band.centerHz), Modifier.width(52.dp), fontSize = 11.sp)
                Slider(
                    value = level.toFloat(),
                    onValueChange = { actions.eqSetBand(i, it.roundToInt()) },
                    valueRange = eq.levelRange.first.toFloat()..eq.levelRange.last.toFloat(),
                    enabled = settings.enabled,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = IhlColors.BorderFocused,
                        activeTrackColor = IhlColors.BorderFocused,
                        inactiveTrackColor = IhlColors.Line
                    )
                )
                Text("%+.1f".format(level / 100f), Modifier.width(40.dp), fontSize = 11.sp, color = IhlColors.TextDim)
            }
        }
        WireButton("フラットに戻す", onClick = actions.eqReset)
    }
}

private fun formatHz(hz: Int): String = if (hz >= 1000) "%.1fk".format(hz / 1000f) else "$hz"

// ---- 音楽波形 ----

/**
 * 出力音声の波形／スペクトラム。
 * パネル表示中・アプリが前面・再生中のときだけ Visualizer を動かす（電池消費を抑える）。
 */
@Composable
private fun VisualizerView(
    hub: VisualizerHub,
    mode: VisualizerMode,
    hasPermission: Boolean,
    color: Color,                 // 線の色（アートの色。v0.12.0〜）
    onPermissionResult: () -> Unit,
    openAppInfo: () -> Unit
) {
    if (!hasPermission) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onPermissionResult() }
        Box(Modifier.fillMaxWidth().height(120.dp)) {
            PermissionPrompt(
                message = "音楽波形の表示には「マイク」権限が必要です。",
                buttons = listOf(
                    "許可する" to { launcher.launch(Manifest.permission.RECORD_AUDIO) },
                    "アプリ情報を開く" to openAppInfo
                ),
                note = "端末から出ている音の波形を解析するために Android の仕様上必要な権限です。マイクで録音することはありません。不要なら設定で波形表示を OFF にできます。"
            )
        }
        return
    }
    Box(Modifier.fillMaxWidth().height(40.dp)) {
        VisualizerCanvas(hub, mode, color, Modifier.fillMaxSize())
    }
}

/**
 * 波形／スペクトラムを描く（v0.14.0〜：解析は [VisualizerHub] で共有。表示中だけ使う）。
 * 再生中・IHL が前面・マイク権限ありのときだけ動く（それ以外は横線）。
 */
@Composable
private fun VisualizerCanvas(hub: VisualizerHub, mode: VisualizerMode, color: Color, modifier: Modifier, strokeDp: Float = 1f, showStatus: Boolean = true) {
    DisposableEffect(hub) {
        hub.acquire()
        onDispose { hub.release() }
    }
    val wave by hub.waveform.collectAsStateWithLifecycle()
    val spectrum by hub.spectrum.collectAsStateWithLifecycle()
    val error by hub.error.collectAsStateWithLifecycle()
    val data = if (mode == VisualizerMode.SPECTRUM) spectrum else wave
    val wire = color
    val line = IhlColors.Line
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val values = data
            val midY = size.height / 2
            if (values == null || values.isEmpty()) {
                // 背景に使うとき（showStatus=false）は止まっている間は何も描かない
                if (showStatus) drawLine(line, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.dp.toPx())
                return@Canvas
            }
            if (mode == VisualizerMode.WAVEFORM) {
                val path = Path()
                val step = size.width / (values.size - 1).coerceAtLeast(1)
                values.forEachIndexed { i, v ->
                    val x = i * step
                    val y = size.height * (1f - v)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, wire, style = Stroke(width = strokeDp.dp.toPx()))
            } else {
                val barW = size.width / values.size
                values.forEachIndexed { i, v ->
                    val h = (size.height * v).coerceAtLeast(1f)
                    val x = i * barW + barW / 2
                    drawLine(wire, Offset(x, size.height), Offset(x, size.height - h), strokeWidth = (barW * 0.6f).coerceAtLeast(1f))
                }
            }
        }
        if (showStatus) error?.let {
            Text("波形を取得できません（$it）", color = IhlColors.TextDim, fontSize = 10.sp, modifier = Modifier.align(Alignment.Center))
        }
    }
}

/** 「通知へのアクセス」が無いときの案内（メディア・通知履歴で共通） */
@Composable
fun NotificationAccessPrompt(requestAccess: () -> Unit, openAppInfo: () -> Unit) {
    PermissionPrompt(
        message = "「通知へのアクセス」の許可が必要です",
        buttons = listOf(
            "許可する" to requestAccess,
            "アプリ情報を開く" to openAppInfo
        ),
        note = "再生中の曲情報の取得と操作に使います。許可できない（グレーアウトしている）場合：アプリ情報 → 右上の︙ →「制限付き設定を許可」を行ってから、もう一度許可してください。"
    )
}
