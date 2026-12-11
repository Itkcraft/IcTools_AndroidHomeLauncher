package com.ictools.ichomelauncher.ui.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ictools.ichomelauncher.DisplayRates
import com.ictools.ichomelauncher.data.AppEntry
import com.ictools.ichomelauncher.data.SystemSnapshot
import com.ictools.ichomelauncher.data.thermalLabel
import com.ictools.ichomelauncher.ui.terminal.formatSize
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.SmallCutShape
import kotlinx.coroutines.delay
import kotlin.math.max

/** ゲームパネルに渡すデータ */
class GamesState(
    val games: List<AppEntry>,
    val selected: Int,
    val controllerConnected: Boolean,
    val rates: DisplayRates,
    val highRefreshRate: Boolean
)

/** ゲームパネルの操作 */
class GamesActions(
    val loadSnapshot: suspend () -> SystemSnapshot,
    val loadIcon: suspend (AppEntry, Int) -> ImageBitmap?,
    val launch: (AppEntry) -> Unit,
    val select: (Int) -> Unit,
    val setColumns: (Int) -> Unit
)

/**
 * ゲームパネル（v0.13.0〜）：上に端末の状態（バッテリー・温度・RAM・発熱・リフレッシュレート）、
 * 下に種類が「ゲーム」のアプリ。ゲームパッドでは十字キーで選び A で起動する。
 */
@Composable
fun GamesPanel(state: GamesState, actions: GamesActions) {
    // パネル表示中かつアプリが前面の間だけ 2 秒ごとに状態を読む
    var snap by remember { mutableStateOf<SystemSnapshot?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(resumed) {
        while (resumed) {
            snap = actions.loadSnapshot()
            delay(2000)
        }
    }

    Column(Modifier.fillMaxSize().padding(start = 8.dp, top = 6.dp, end = 8.dp, bottom = 4.dp)) {
        StatsRow(snap, state.rates, state.highRefreshRate)
        if (state.controllerConnected) {
            Spacer(Modifier.height(4.dp))
            Text(
                "PAD  ✛ 選ぶ  A 起動  B 閉じる  L1/R1 パネル切替",
                color = IhlColors.TextDim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))
        Spacer(Modifier.height(4.dp))
        if (state.games.isEmpty()) {
            Text(
                "種類が「ゲーム」のアプリがありません。Apps パネルでアプリを長押し →「種類を変更」で「ゲーム」にすると、ここに並びます。",
                color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp
            )
        } else {
            GameGrid(state, actions)
        }
    }
}

/** 端末の状態を 4 つの小さな枠で並べる */
@Composable
private fun StatsRow(s: SystemSnapshot?, rates: DisplayRates, high: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val bat = s?.batteryPercent ?: -1
        val temp = s?.batteryTempC
        Stat(
            label = if (s?.charging == true) "BAT+" else "BAT",
            value = if (bat >= 0) "$bat%" else "--",
            sub = temp?.let { "%.1f℃".format(it) } ?: "",
            fraction = if (bat >= 0) bat / 100f else 0f,
            // 温度が高いときは目立たせる（40℃以上）
            warn = (temp ?: 0f) >= 40f,
            modifier = Modifier.weight(1f)
        )
        val ramUsed = s?.let { it.ramTotal - it.ramAvailable }
        Stat(
            label = "RAM",
            value = s?.let { "${(ramUsed!! * 100 / it.ramTotal.coerceAtLeast(1))}%" } ?: "--",
            sub = s?.let { formatSize(it.ramAvailable) + " free" } ?: "",
            fraction = s?.let { ramUsed!!.toFloat() / it.ramTotal.coerceAtLeast(1) } ?: 0f,
            warn = s?.lowMemory == true,
            modifier = Modifier.weight(1f)
        )
        // 発熱：headroom（1.0 で発熱制限の閾値）があればメーターにする
        val headroom = s?.thermalHeadroom
        Stat(
            label = "HEAT",
            value = s?.let { thermalLabel(it.thermalStatus) } ?: "--",
            sub = headroom?.let { "%.2f".format(it) } ?: "",
            fraction = (headroom ?: 0f).coerceIn(0f, 1f),
            warn = (s?.thermalStatus ?: 0) >= android.os.PowerManager.THERMAL_STATUS_MODERATE || (headroom ?: 0f) >= 0.85f,
            modifier = Modifier.weight(1f)
        )
        Stat(
            label = "Hz",
            value = if (rates.current > 0f) "%.0f".format(rates.current) else "--",
            sub = if (rates.max > 0f) "max %.0f".format(rates.max) + (if (high) " ON" else "") else "",
            fraction = if (rates.max > 0f) rates.current / rates.max else 0f,
            warn = false,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun Stat(label: String, value: String, sub: String, fraction: Float, warn: Boolean, modifier: Modifier) {
    val wire = IhlColors.BorderFocused
    val line = IhlColors.Line
    val warnColor = Color(0xFFFF6B5A)
    // 値が変わったらメーターをなめらかに動かす
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), animationSpec = tween(500), label = "stat")
    val barColor by animateColorAsState(if (warn) warnColor else wire, label = "stat-color")
    Column(
        modifier
            .border(1.dp, IhlColors.Border, SmallCutShape)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(label, color = IhlColors.TextDim, fontSize = 9.sp, lineHeight = 10.sp, maxLines = 1)
        Text(value, color = if (warn) warnColor else IhlColors.Accent, fontSize = 14.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Clip)
        Text(sub.ifEmpty { " " }, color = IhlColors.TextDim, fontSize = 9.sp, lineHeight = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(3.dp))
        Canvas(Modifier.fillMaxWidth().height(3.dp)) {
            val y = size.height / 2
            drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = size.height)
            drawLine(barColor, Offset(0f, y), Offset(size.width * shown, y), strokeWidth = size.height)
        }
    }
}

@Composable
private fun GameGrid(state: GamesState, actions: GamesActions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // セルの幅は 84dp 以上になるように列数を決める
        val columns = max(1, (maxWidth / 84.dp).toInt())
        LaunchedEffect(columns) { actions.setColumns(columns) }
        val gridState = rememberLazyGridState()
        // コントローラーで選んだゲームが見えるようにスクロールする
        LaunchedEffect(state.selected) {
            if (state.selected in state.games.indices) gridState.animateScrollToItem(state.selected)
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(state.games, key = { _, app -> app.key }) { i, app ->
                GameCell(
                    app = app,
                    // 選択の枠はゲームパッドがつながっているときだけ出す
                    selected = state.controllerConnected && i == state.selected,
                    loadIcon = actions.loadIcon,
                    onClick = { actions.select(i); actions.launch(app) }
                )
            }
        }
    }
}

@Composable
private fun GameCell(app: AppEntry, selected: Boolean, loadIcon: suspend (AppEntry, Int) -> ImageBitmap?, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // 押すと縮み、選ばれると少し大きくなる
    val scale by animateFloatAsState(
        when {
            pressed -> 0.9f
            selected -> 1.06f
            else -> 1f
        },
        animationSpec = tween(120), label = "game-cell"
    )
    val border by animateColorAsState(if (selected) IhlColors.BorderFocused else Color.Transparent, label = "game-border")
    Column(
        Modifier
            .padding(3.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(1.dp, border, SmallCutShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        GameIcon(app, 48.dp, loadIcon)
        Spacer(Modifier.height(4.dp))
        Text(
            app.label,
            modifier = Modifier.padding(horizontal = 2.dp),
            fontSize = 10.sp,
            lineHeight = 12.sp,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = if (selected) IhlColors.Accent else IhlColors.Text
        )
    }
}

@Composable
private fun GameIcon(app: AppEntry, size: Dp, loadIcon: suspend (AppEntry, Int) -> ImageBitmap?) {
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, app.key, sizePx) { value = loadIcon(app, sizePx) }
    Box(Modifier.size(size)) {
        val bitmap = icon
        if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(IhlColors.Line, SmallCutShape))
    }
}
