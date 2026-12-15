package com.ictools.ichomelauncher.ui.motion

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ictools.ichomelauncher.data.HeadingSource
import com.ictools.ichomelauncher.data.MotionState
import com.ictools.ichomelauncher.data.PermissionState
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.theme.IhlColors
import kotlin.math.abs
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import kotlin.math.max
import androidx.compose.runtime.remember
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** コンパス・速度メーターのパネルから呼ぶ操作 */
class MotionActions(
    val acquire: () -> Unit,              // 監視を始める（表示中）
    val release: () -> Unit,              // 監視を止める（非表示）
    val resetTrip: () -> Unit,            // 最高速度・距離・時間を 0 に
    val onPermissionResult: () -> Unit,   // 権限ダイアログから戻ったとき
    val openLocationSettings: () -> Unit, // 位置情報サービスの設定画面
    val openAppInfo: () -> Unit           // アプリ情報（権限を手動で許可する用）
)

/** 横長のパネルとして扱う縦横比（幅 ÷ 高さ） */
private const val WIDE_RATIO = 1.15f

/** 横並びのとき、右側の文字情報に最低限とる幅（dp）。これより狭いと文字が折り返して切れる */
private const val SIDE_INFO_MIN_W = 140f

/** 横並びのときの図の最小サイズ（dp）。これより小さくなるなら縦並びにする */
private const val SIDE_DIAL_MIN = 110f

/**
 * 横並び（図を左・文字を右）にするときの図の大きさを返す。
 * 右側の文字に [SIDE_INFO_MIN_W] を残せないとき（図が小さくなりすぎるとき）は null を返し、縦並びにする
 */
private fun sideDialSize(boxW: Float, boxH: Float): Float? {
    if (boxW <= boxH * WIDE_RATIO) return null
    val dial = min(boxH, boxW - SIDE_INFO_MIN_W - 10f)
    return if (dial >= SIDE_DIAL_MIN) dial else null
}

// ================================================================
// 共通：表示中だけセンサー・GPS を動かす
// ================================================================

/** パネルが画面に出ている（アプリが前面にある）間だけ監視する */
@Composable
internal fun KeepMonitoring(actions: MotionActions, fineLocation: Boolean) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    // 権限が変わったら監視をやり直す（許可した直後から GPS を使う）
    DisposableEffect(started, fineLocation) {
        if (started) actions.acquire()
        onDispose { if (started) actions.release() }
    }
}

/** GPS が使えないときの案内（許可していない／位置情報が OFF） */
@Composable
internal fun GpsNotice(permissions: PermissionState, actions: MotionActions, compact: Boolean) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        actions.onPermissionResult()
    }
    when {
        !permissions.fineLocation -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (compact) "GPS を使うには位置情報の許可が必要です" else "速度・距離・GPS の方位には「正確な位置情報」の許可が必要です（ドライブ記録の道は端末の中にだけ保存し、外には送りません）",
                color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp
            )
            Row {
                WireButton("許可する", onClick = {
                    launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                })
                Spacer(Modifier.width(6.dp))
                WireButton("アプリ情報", onClick = actions.openAppInfo)
            }
        }
        !permissions.locationEnabled -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("端末の位置情報（GPS）が OFF です", color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp)
            WireButton("位置情報の設定を開く", onClick = actions.openLocationSettings)
        }
    }
}

// ================================================================
// コンパス
// ================================================================

/**
 * コンパスパネル：方位の文字盤と、方位・緯度経度・高度。
 * 止まっているときは磁気センサー、動いているときは GPS の進行方向を使う。
 * 横長のパネルなら文字盤を左・情報を右に、縦長なら上下に並べる。
 */
@Composable
fun CompassPanel(state: MotionState, permissions: PermissionState, actions: MotionActions) {
    KeepMonitoring(actions, permissions.fineLocation)
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 8.dp, top = 6.dp, end = 8.dp, bottom = 20.dp)) {
        // 中の Row / Column から参照できるよう、パネル内の大きさを先に取り出しておく
        val boxW = maxWidth.value
        val boxH = maxHeight.value
        // 右側の文字に十分な幅がとれるときだけ横並び（v0.11.1〜：文字の折り返し・切れ対策）
        val sideDial = sideDialSize(boxW, boxH)
        if (sideDial != null) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                CompassDial(state.heading, Modifier.size(sideDial.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    CompassInfo(state, permissions, actions)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                val dial: Dp = min(boxW, boxH * 0.62f).dp
                CompassDial(state.heading, Modifier.size(dial))
                Spacer(Modifier.height(6.dp))
                Column(Modifier.fillMaxWidth()) { CompassInfo(state, permissions, actions) }
            }
        }
    }
}

/** コンパスの文字情報 */
@Composable
private fun CompassInfo(state: MotionState, permissions: PermissionState, actions: MotionActions) {
    val h = state.heading
    Row(verticalAlignment = Alignment.Bottom) {
        Text(if (h == null) "---°" else "%03d°".format(Math.round(h) % 360), color = IhlColors.Accent, fontSize = 30.sp, lineHeight = 32.sp)
        Spacer(Modifier.width(8.dp))
        Text(if (h == null) "" else directionName(h), fontSize = 18.sp, lineHeight = 22.sp)
    }
    Text("src ${state.headingSource.label}" + sourceNote(state.headingSource), color = IhlColors.TextDim, fontSize = 11.sp)
    if (state.sensorAccuracyLow && state.headingSource != HeadingSource.GPS) {
        Text("磁気センサーの精度が低め：端末を 8 の字に振ると直ります", color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 13.sp)
    }
    Spacer(Modifier.height(6.dp))
    val lat = state.latitude
    val lon = state.longitude
    if (lat != null && lon != null) {
        InfoLine("LAT", "%.5f %s".format(abs(lat), if (lat >= 0) "N" else "S"))
        InfoLine("LON", "%.5f %s".format(abs(lon), if (lon >= 0) "E" else "W"))
        InfoLine("ALT", state.altitudeM?.let { "%.0f m".format(it) } ?: "-")
        InfoLine("ACC", state.accuracyM?.let { "±%.0f m".format(it) } ?: "-")
    } else if (permissions.fineLocation && permissions.locationEnabled) {
        Text("GPS を探しています…", color = IhlColors.TextDim, fontSize = 11.sp)
    }
    if (permissions.fineLocation && permissions.locationEnabled) {
        InfoLine("SAT", "${state.satsUsed} / ${state.satsVisible}")
    }
    Spacer(Modifier.height(4.dp))
    GpsNotice(permissions, actions, compact = true)
}

private fun sourceNote(source: HeadingSource): String = when (source) {
    HeadingSource.GPS -> "（進行方向）"
    HeadingSource.MAG -> "（真北に補正）"
    HeadingSource.NONE -> ""
}

/** 方位の文字盤。目盛り板が回り、上の三角が今向いている方位を指す */
@Composable
private fun CompassDial(heading: Float?, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val wire = IhlColors.BorderFocused
    val line = IhlColors.Line
    val dim = IhlColors.TextDim
    val accent = IhlColors.Accent
    Canvas(modifier) {
        val radius = size.minDimension / 2f - 4.dp.toPx()
        val c = center
        val rot = heading ?: 0f
        // 外周
        drawCircle(wire, radius, c, style = Stroke(1.dp.toPx()))
        drawCircle(line, radius * 0.62f, c, style = Stroke(1.dp.toPx()))
        // 目盛り（5° ごと、30° ごとに長く）
        for (deg in 0 until 360 step 5) {
            val a = Math.toRadians((deg - rot).toDouble())
            val long = deg % 30 == 0
            val inner = radius * (if (long) 0.84f else if (deg % 10 == 0) 0.9f else 0.94f)
            val color = if (long) wire else line
            drawLine(
                color,
                Offset(c.x + inner * sin(a).toFloat(), c.y - inner * cos(a).toFloat()),
                Offset(c.x + radius * sin(a).toFloat(), c.y - radius * cos(a).toFloat()),
                strokeWidth = (if (long) 1.5f else 1f).dp.toPx()
            )
        }
        // 方位の文字（文字自体は回さず、位置だけ回す）
        val labelR = radius * 0.73f
        val labels = listOf(0 to "N", 45 to "NE", 90 to "E", 135 to "SE", 180 to "S", 225 to "SW", 270 to "W", 315 to "NW")
        val bigSize = (radius * 0.16f).coerceIn(9.sp.toPx(), 40.sp.toPx())
        labels.forEach { (deg, name) ->
            val a = Math.toRadians((deg - rot).toDouble())
            val major = deg % 90 == 0
            val style = baseStyle.copy(
                color = if (deg == 0) accent else if (major) Color(0xFFCFCFCF) else dim,
                fontSize = (if (major) bigSize else bigSize * 0.7f).toSp()
            )
            drawCentered(measurer, name, style, Offset(c.x + labelR * sin(a).toFloat(), c.y - labelR * cos(a).toFloat()))
        }
        // 北を指す針（文字盤と一緒に回る）
        val na = Math.toRadians((-rot).toDouble())
        val tip = Offset(c.x + radius * 0.55f * sin(na).toFloat(), c.y - radius * 0.55f * cos(na).toFloat())
        drawLine(accent, c, tip, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(wire, 3.dp.toPx(), c)
        // 上の固定マーク（今向いている方位）
        val mark = Path().apply {
            val w = 7.dp.toPx()
            moveTo(c.x, c.y - radius + 1.dp.toPx())
            lineTo(c.x - w, c.y - radius - 6.dp.toPx() + w)
            lineTo(c.x + w, c.y - radius - 6.dp.toPx() + w)
            close()
        }
        if (heading != null) drawPath(mark, accent)
    }
}

// ================================================================
// 速度メーター
// ================================================================

/**
 * 速度メーターパネル：GPS の速度を弧のメーターと数字で表示し、最高・平均速度、距離、時間なども出す。
 * 横長なら左にメーター・右に数値、縦長なら上にメーター・下に数値を並べる。
 */
/** これより狭い（幅か高さが下回る）パネルでは数値一覧を出さず、メーターだけにする（dp。v0.20.0〜） */
private const val SPEED_STATS_MIN = 150f

/**
 * 速度メーターパネル：弧メーターと数値一覧（MAX・AVG・TRIP など）。
 * [showStats] が false か、パネルが小さいときはメーターだけを大きく出す（v0.20.0〜）。
 * メーターのタップで数値一覧の表示を切り替え、長押しで trip reset。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpeedPanel(
    state: MotionState,
    permissions: PermissionState,
    actions: MotionActions,
    fixedMax: Int? = null,
    showStats: Boolean = true,
    onShowStats: (Boolean) -> Unit = {}
) {
    KeepMonitoring(actions, permissions.fineLocation)
    val gpsReady = permissions.fineLocation && permissions.locationEnabled
    // メーターのタップ・長押し
    val gaugeTouch = Modifier.combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = { onShowStats(!showStats) },
        onLongClick = actions.resetTrip
    )
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 8.dp, top = 6.dp, end = 8.dp, bottom = 20.dp)) {
        // 中の Row / Column から参照できるよう、パネル内の大きさを先に取り出しておく
        val boxW = maxWidth.value
        val boxH = maxHeight.value
        // 端末の文字の大きさ設定（数値一覧の行の高さの見積もりに使う）
        val fontScale = LocalDensity.current.fontScale
        // 数値一覧を出すか（設定で OFF、またはパネルが小さすぎるときはメーターだけ）
        val statsVisible = showStats && min(boxW, boxH) >= SPEED_STATS_MIN
        // 右側の文字に十分な幅がとれるときだけ横並び（v0.11.1〜）
        val sideDial = if (statsVisible) sideDialSize(boxW, boxH) else null
        if (!gpsReady) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Text("SPEED", color = IhlColors.Accent)
                Spacer(Modifier.height(6.dp))
                GpsNotice(permissions, actions, compact = boxW < 220f)
            }
        } else if (!statsVisible) {
            // メーターだけ：パネルいっぱいに大きく
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SpeedGauge(state, Modifier.size(max(0f, min(boxW, boxH)).dp).then(gaugeTouch), fixedMax)
            }
        } else if (sideDial != null) {
            // 横並び：右の数値一覧（8 行）の下に trip reset が入りきるときだけボタンを出す（v0.21.1〜）
            val showButton = boxH >= statsHeight(8, fontScale) + RESET_BUTTON_H * fontScale + 6f
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                SpeedGauge(state, Modifier.size(sideDial.dp).then(gaugeTouch), fixedMax)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    SpeedStats(state, twoColumns = false, actions = actions, showResetButton = showButton)
                }
            }
        } else {
            // 縦並び：先に数値一覧の高さをとり、残りにメーターを入れる（v0.21.1〜）。
            // 以前はメーターを高さの 62% で固定していたため、低いパネルでは一覧の下の trip reset が
            // 途中で切れて、枠の上の線だけが見えていた。ボタンを入れるとメーターが小さくなりすぎるときは
            // ボタンを省く（trip reset はメーターの長押しでもできる）
            val twoColumns = boxW >= 220f
            val statsH = statsHeight(if (twoColumns) 4 else 8, fontScale)
            val buttonH = RESET_BUTTON_H * fontScale + 6f
            val showButton = boxH - statsH - buttonH >= GAUGE_MIN_WITH_BUTTON
            val room = boxH - statsH - (if (showButton) buttonH else 0f)
            val gauge = max(0f, min(boxW, min(boxH * 0.62f, room)))
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                SpeedGauge(state, Modifier.size(gauge.dp).then(gaugeTouch), fixedMax)
                Column(Modifier.fillMaxWidth()) { SpeedStats(state, twoColumns = twoColumns, actions = actions, showResetButton = showButton) }
            }
        }
    }
}

/** 速度の数値一覧（2 列にできる幅なら 2 列） */
@Composable
private fun SpeedStats(state: MotionState, twoColumns: Boolean, actions: MotionActions, showResetButton: Boolean = true) {
    val items = listOf(
        "MAX" to "%.0f km/h".format(state.maxKmh),
        "AVG" to "%.0f km/h".format(state.avgKmh),
        "TRIP" to "%.2f km".format(state.tripMeters / 1000.0),
        "TIME" to formatHms(state.movingMillis),
        "HDG" to (state.heading?.let { "%03d° %s".format(Math.round(it) % 360, directionName(it)) } ?: "-"),
        "ALT" to (state.altitudeM?.let { "%.0f m".format(it) } ?: "-"),
        "ACC" to (state.accuracyM?.let { "±%.0f m".format(it) } ?: "-"),
        "SAT" to "${state.satsUsed} / ${state.satsVisible}"
    )
    if (twoColumns) {
        items.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth()) {
                pair.forEach { (k, v) -> Box(Modifier.weight(1f)) { InfoLine(k, v) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        items.forEach { (k, v) -> InfoLine(k, v) }
    }
    if (showResetButton) {
        Spacer(Modifier.height(6.dp))
        WireButton("trip reset", onClick = actions.resetTrip)
    }
}

/** 数値一覧 [rows] 行分の高さ（dp）の見積もり。1 行はテーマの行の高さ 18sp */
private fun statsHeight(rows: Int, fontScale: Float): Float = rows * 18f * fontScale

/** trip reset ボタンの高さ（dp、文字 18sp ＋上下の余白 12dp）の見積もり。文字の倍率をかけて使う */
private const val RESET_BUTTON_H = 30f

/** trip reset ボタンを出すときに、メーターに最低限残す大きさ（dp） */
private const val GAUGE_MIN_WITH_BUTTON = 100f

/**
 * 速度の弧メーター（左下から右下まで 240°）。目盛りの上限は最高速度に合わせて 60/120/180/240 で切り替える。
 * [fixedMax] があるときはその値で固定（v0.14.0〜。走り出しに目盛りが変わらないように）。
 */
@Composable
private fun SpeedGauge(state: MotionState, modifier: Modifier, fixedMax: Int? = null) {
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val wire = IhlColors.BorderFocused
    val line = IhlColors.Line
    val dim = IhlColors.TextDim
    val accent = IhlColors.Accent
    val top = fixedMax ?: gaugeMax(maxOf(state.maxKmh, state.speedKmh))
    Canvas(modifier) {
        val stroke = (size.minDimension * 0.035f).coerceIn(2.dp.toPx(), 10.dp.toPx())
        val radius = size.minDimension / 2f - stroke
        // 小さすぎて描けないときは何もしない（v0.20.0〜）
        if (radius <= 4.dp.toPx()) return@Canvas
        // 半径（dp）で、小さいときに省く要素を決める（文字が重ならないように。v0.20.0〜）
        val radiusDp = radius / density
        val showScaleNumbers = radiusDp >= 50f   // 目盛りの数字
        val showUnit = radiusDp >= 32f           // km/h
        val showGps = radiusDp >= 44f            // GPS ●
        val c = center
        val arcTopLeft = Offset(c.x - radius, c.y - radius)
        val arcSize = Size(radius * 2, radius * 2)
        val start = 150f
        val sweep = 240f
        // 下地の弧
        drawArc(line, start, sweep, false, arcTopLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
        // 最高速度の位置（細い線）
        if (state.maxKmh > 0f) {
            val ma = start + sweep * (state.maxKmh / top).coerceIn(0f, 1f)
            drawTick(c, radius + stroke / 2f, max(0f, radius - stroke * 1.6f), ma, dim, 1.5f.dp.toPx())
        }
        // 今の速度の弧
        val frac = if (state.hasFix) (state.speedKmh / top).coerceIn(0f, 1f) else 0f
        if (frac > 0f) drawArc(wire, start, sweep * frac, false, arcTopLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
        // 目盛りと数字（6 等分）。文字の大きさは半径に比例させ、下限で大きくしすぎない
        val labelStyle = baseStyle.copy(color = dim, fontSize = (radius * 0.1f).coerceIn(7.sp.toPx(), 18.sp.toPx()).toSp())
        for (i in 0..6) {
            val a = start + sweep * i / 6f
            drawTick(c, radius - stroke / 2f, max(0f, radius - stroke * 2.2f), a, wire, 1.dp.toPx())
            if (showScaleNumbers) {
                val rad = Math.toRadians(a.toDouble())
                val lr = radius - stroke * 2.2f - radius * 0.11f
                drawCentered(measurer, "${top * i / 6}", labelStyle, Offset(c.x + lr * cos(rad).toFloat(), c.y + lr * sin(rad).toFloat()))
            }
        }
        // 中央の数字（下限を小さくして、小さいメーターでもはみ出さないように）
        val speedText = if (state.hasFix) "${Math.round(state.speedKmh)}" else "--"
        val bigStyle = baseStyle.copy(color = if (state.hasFix) accent else dim, fontSize = (radius * 0.42f).coerceIn(8.sp.toPx(), 120.sp.toPx()).toSp())
        val bigY = if (showUnit) c.y - radius * 0.02f else c.y
        drawCentered(measurer, speedText, bigStyle, Offset(c.x, bigY))
        val unitStyle = baseStyle.copy(color = dim, fontSize = (radius * 0.12f).coerceIn(7.sp.toPx(), 24.sp.toPx()).toSp())
        if (showUnit) drawCentered(measurer, if (state.hasFix) "km/h" else if (state.estimating) "GPS 推定中" else "GPS 待ち", unitStyle, Offset(c.x, c.y + radius * 0.32f))
        if (showGps) drawCentered(measurer, "GPS ${if (state.hasFix) "●" else "○"}", unitStyle, Offset(c.x, c.y + radius * 0.62f))
    }
}

/** メーターの上限（km/h） */
private fun gaugeMax(kmh: Float): Int = when {
    kmh < 55f -> 60
    kmh < 110f -> 120
    kmh < 170f -> 180
    else -> 240
}

// ================================================================
// 部品
// ================================================================

/** 「ラベル  値」の 1 行 */
@Composable
private fun InfoLine(label: String, value: String) {
    Row {
        Text(label, Modifier.width(44.dp), color = IhlColors.TextDim, fontSize = 12.sp)
        Text(value, fontSize = 12.sp)
    }
}

/** 中心から [angleDeg] 方向（時計回り・3 時の位置が 0°）に目盛りの線を引く */
private fun DrawScope.drawTick(c: Offset, outer: Float, inner: Float, angleDeg: Float, color: Color, width: Float) {
    val r = Math.toRadians(angleDeg.toDouble())
    val dx = cos(r).toFloat()
    val dy = sin(r).toFloat()
    drawLine(color, Offset(c.x + inner * dx, c.y + inner * dy), Offset(c.x + outer * dx, c.y + outer * dy), strokeWidth = width)
}

/** 文字を指定した点の中央に描く */
private fun DrawScope.drawCentered(measurer: TextMeasurer, text: String, style: androidx.compose.ui.text.TextStyle, at: Offset) {
    val layout = measurer.measure(text, style)
    drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y - layout.size.height / 2f))
}

/** 方位を 16 方位の名前に（N, NNE, NE …） */
fun directionName(deg: Float): String {
    val names = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    val i = Math.round(((deg % 360f) + 360f) % 360f / 22.5f) % 16
    return names[i]
}

/** ミリ秒を h:mm:ss に */
private fun formatHms(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}

// ================================================================
// 帯状の方位計（FPS ゲーム風、v0.12.0〜）
// ================================================================

/**
 * 帯状の方位計パネル：横に流れる目盛りの帯と、真ん中の今の方位。
 * 方位の取り方はコンパスと同じ（止まっているときは磁気センサー、動いているときは GPS の進行方向）。
 * パネルに高さがあるときは、下に方位の出どころと速度も出す。
 */
@Composable
fun HeadingPanel(state: MotionState, permissions: PermissionState, actions: MotionActions) {
    KeepMonitoring(actions, permissions.fineLocation)
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 6.dp, top = 4.dp, end = 6.dp, bottom = 14.dp)) {
        val boxH = maxHeight.value
        // 下の情報行は高さに余裕があるときだけ（帯を優先する）
        val showInfo = boxH >= 78f
        Column(Modifier.fillMaxSize()) {
            HeadingTape(state.heading, Modifier.fillMaxWidth().weight(1f))
            if (showInfo) {
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "src ${state.headingSource.label}",
                        color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    // GPS の位置が取れているときだけ速度を出す
                    if (state.hasFix) {
                        Text("%.0f km/h".format(state.speedKmh), color = IhlColors.TextDim, fontSize = 10.sp, lineHeight = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * 方位の帯。今の方位が真ん中に来るように目盛りが左右に流れる。
 * ・5° ごとに短い目盛り、15° ごとに長い目盛りと数字、45° ごとに方位の文字（N は強調色）
 * ・帯の端に行くほど薄くして、帯が奥に回り込んでいるように見せる
 * ・上の真ん中に 3 桁の方位を枠付きで出し、下向きの三角で帯の今の位置を指す
 */
@Composable
private fun HeadingTape(heading: Float?, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val wire = IhlColors.BorderFocused
    val line = IhlColors.Line
    val dim = IhlColors.TextDim
    val accent = IhlColors.Accent
    val bright = Color(0xFFCFCFCF)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val now = heading ?: 0f
        // 見える角度の幅：パネルの幅に合わせて 60°〜160°（1° あたり約 4dp）
        val spanDeg = (w / 4.dp.toPx()).coerceIn(60f, 160f)
        val pxPerDeg = w / spanDeg

        // ---- 上：今の方位の数字（枠付き） ----
        val readoutH = h * 0.42f
        val readoutSize = (readoutH * 0.62f).coerceIn(12.sp.toPx(), 40.sp.toPx())
        val readoutText = if (heading == null) "---" else "%03d".format(Math.round(now) % 360)
        val readoutLayout = measurer.measure(readoutText, baseStyle.copy(color = accent, fontSize = readoutSize.toSp()))
        val boxW = readoutLayout.size.width + 14.dp.toPx()
        val boxTop = 1.dp.toPx()
        val boxBottom = readoutH - 2.dp.toPx()
        drawRect(
            wire,
            topLeft = Offset(cx - boxW / 2f, boxTop),
            size = Size(boxW, boxBottom - boxTop),
            style = Stroke(1.dp.toPx())
        )
        drawText(
            readoutLayout,
            topLeft = Offset(cx - readoutLayout.size.width / 2f, (boxTop + boxBottom) / 2f - readoutLayout.size.height / 2f)
        )

        // ---- 帯：基準線と目盛り ----
        val tapeTop = readoutH + 4.dp.toPx()
        val restH = h - tapeTop
        val longTick = restH * 0.32f
        val shortTick = restH * 0.16f
        val labelSize = (restH * 0.3f).coerceIn(8.sp.toPx(), 20.sp.toPx())
        val labelY = tapeTop + longTick + labelSize * 0.75f
        drawLine(line, Offset(0f, tapeTop), Offset(w, tapeTop), strokeWidth = 1.dp.toPx())

        // 端に行くほど薄く（真ん中 1.0 → 端 0.15）
        fun fade(x: Float): Float {
            val t = abs(x - cx) / (w / 2f)
            return (1f - t * t * 0.85f).coerceIn(0f, 1f)
        }

        val first = (kotlin.math.floor((now - spanDeg / 2f) / 5f) * 5f).toInt()
        val last = (kotlin.math.ceil((now + spanDeg / 2f) / 5f) * 5f).toInt()
        var d = first
        while (d <= last) {
            val x = cx + (d - now) * pxPerDeg
            if (x in -20f..(w + 20f)) {
                val norm = ((d % 360) + 360) % 360
                val major = norm % 15 == 0
                val alpha = fade(x)
                val tickColor = (if (major) wire else line).copy(alpha = alpha)
                drawLine(
                    tickColor,
                    Offset(x, tapeTop),
                    Offset(x, tapeTop + if (major) longTick else shortTick),
                    strokeWidth = (if (major) 1.5f else 1f).dp.toPx()
                )
                if (major) {
                    // 45° ごとは方位の文字、それ以外の 15° ごとは数字
                    val name = when (norm) {
                        0 -> "N"; 45 -> "NE"; 90 -> "E"; 135 -> "SE"
                        180 -> "S"; 225 -> "SW"; 270 -> "W"; 315 -> "NW"
                        else -> null
                    }
                    val color = when {
                        norm == 0 -> accent
                        name != null && norm % 90 == 0 -> bright
                        name != null -> dim
                        else -> dim
                    }.copy(alpha = alpha)
                    val text = name ?: norm.toString()
                    val fs = if (name != null) labelSize else labelSize * 0.78f
                    drawCentered(measurer, text, baseStyle.copy(color = color, fontSize = fs.toSp()), Offset(x, labelY))
                }
            }
            d += 5
        }

        // ---- 真ん中：今の位置を指す下向きの三角と線 ----
        if (heading != null) {
            val tri = Path().apply {
                val tw = 6.dp.toPx()
                moveTo(cx, tapeTop + 1.dp.toPx())
                lineTo(cx - tw, tapeTop - tw + 1.dp.toPx())
                lineTo(cx + tw, tapeTop - tw + 1.dp.toPx())
                close()
            }
            drawPath(tri, accent)
            drawLine(accent, Offset(cx, tapeTop), Offset(cx, tapeTop + longTick * 1.1f), strokeWidth = 2.dp.toPx())
        }
    }
}
