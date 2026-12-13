package com.ictools.ichomelauncher.ui.motion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.data.MotionState
import com.ictools.ichomelauncher.data.PermissionState
import com.ictools.ichomelauncher.data.TrackPoint
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.theme.IhlColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.floor
import kotlin.math.log10

/**
 * 軌跡パネル（v0.14.0〜）：走った道を線で描く。地図は出さず、北が上・縮尺つき。
 * 記録は GPS を見ている間（位置のパネルを開いている間）だけ。保存はせず、trip reset で消える。
 */
@Composable
fun TrackPanel(state: MotionState, track: List<TrackPoint>, permissions: PermissionState, actions: MotionActions) {
    KeepMonitoring(actions, permissions.fineLocation)
    val gpsReady = permissions.fineLocation && permissions.locationEnabled
    if (!gpsReady) {
        Column(Modifier.fillMaxSize().padding(8.dp).verticalScroll(rememberScrollState())) {
            Text("TRACK", color = IhlColors.Accent)
            Spacer(Modifier.padding(top = 6.dp))
            GpsNotice(permissions, actions, compact = false)
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("%.2f km".format(state.tripMeters / 1000.0), color = IhlColors.Accent)
            Spacer(Modifier.width(8.dp))
            Text(if (state.hasFix) "GPS ●" else if (state.estimating) "GPS ○ 推定中" else "GPS ○", color = IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.weight(1f))
            WireButton("reset", onClick = actions.resetTrip)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            TrackCanvas(state, track, Modifier.fillMaxSize())
            if (track.size < 2) {
                Text(
                    if (state.hasFix) "走り始めると軌跡を描きます" else "GPS を待っています…",
                    color = IhlColors.TextDim, fontSize = 11.sp, modifier = Modifier.align(Alignment.Center)
                )
            }
        }
    }
}

/** 軌跡を描く。全体がパネルに収まるように縮尺を決め、左下に縮尺の目安を出す */
@Composable
private fun TrackCanvas(state: MotionState, track: List<TrackPoint>, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val baseStyle = LocalTextStyle.current
    val accent = IhlColors.Accent
    val wire = IhlColors.BorderFocused
    val dim = IhlColors.TextDim
    val line = IhlColors.Line
    // 緯度経度 → 基準点からの東西・南北のメートル（狭い範囲なので平面とみなす）
    val meters = remember(track) {
        if (track.isEmpty()) return@remember emptyList<Offset>()
        val lat0 = track.first().lat
        val lon0 = track.first().lon
        val mPerLat = 111_320.0
        val mPerLon = 111_320.0 * cos(lat0 * PI / 180.0)
        track.map { Offset(((it.lon - lon0) * mPerLon).toFloat(), ((it.lat - lat0) * mPerLat).toFloat()) }
    }
    Canvas(modifier) {
        val pad = 14.dp.toPx()
        if (meters.isEmpty()) return@Canvas
        val minX = meters.minOf { it.x }
        val maxX = meters.maxOf { it.x }
        val minY = meters.minOf { it.y }
        val maxY = meters.maxOf { it.y }
        // 範囲が狭すぎるときは 100m 四方を最低限にする（止まっているときに拡大しすぎない）
        val spanM = max(max(maxX - minX, maxY - minY), 100f)
        val scale = (minOf(size.width, size.height) - pad * 2) / spanM   // px / m
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        fun toPx(p: Offset) = Offset(size.width / 2f + (p.x - cx) * scale, size.height / 2f - (p.y - cy) * scale)

        // 北の印（右上）
        val nStyle = baseStyle.copy(color = dim, fontSize = 10.sp)
        val n = measurer.measure("N ↑", nStyle)
        drawText(n, topLeft = Offset(size.width - n.size.width - 2.dp.toPx(), 0f))

        // 線（外側にぼんやりした光、内側に細い線）
        if (meters.size >= 2) {
            val path = Path()
            meters.forEachIndexed { i, p ->
                val q = toPx(p)
                if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
            }
            drawPath(path, wire.copy(alpha = 0.25f), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, wire, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        // 出発点
        drawCircle(dim, radius = 4.dp.toPx(), center = toPx(meters.first()), style = Stroke(1.5.dp.toPx()))
        // 今の位置と向き
        val here = toPx(meters.last())
        val heading = state.heading
        if (heading != null) {
            rotate(heading, pivot = here) {
                val s = 7.dp.toPx()
                val arrow = Path().apply {
                    moveTo(here.x, here.y - s * 1.4f)
                    lineTo(here.x + s, here.y + s)
                    lineTo(here.x, here.y + s * 0.4f)
                    lineTo(here.x - s, here.y + s)
                    close()
                }
                drawPath(arrow, accent)
            }
        } else {
            drawCircle(accent, radius = 5.dp.toPx(), center = here)
        }

        // 縮尺の目安（左下）：パネル幅の 1/4 くらいに収まるきりのよい長さ
        val targetM = (size.width / 4f) / scale
        val barM = niceLength(targetM)
        val barPx = barM * scale
        val y = size.height - 4.dp.toPx()
        val x0 = 2.dp.toPx()
        drawLine(line, Offset(x0, y), Offset(x0 + barPx, y), strokeWidth = 2.dp.toPx())
        drawLine(line, Offset(x0, y - 4.dp.toPx()), Offset(x0, y), strokeWidth = 1.dp.toPx())
        drawLine(line, Offset(x0 + barPx, y - 4.dp.toPx()), Offset(x0 + barPx, y), strokeWidth = 1.dp.toPx())
        val label = if (barM >= 1000f) "%.0f km".format(barM / 1000f) else "%.0f m".format(barM)
        val l = measurer.measure(label, nStyle)
        drawText(l, topLeft = Offset(x0 + barPx + 4.dp.toPx(), y - l.size.height + 2.dp.toPx()))
    }
}

/** 1・2・5 × 10 のべき乗のうち、[m] 以下で一番大きい長さ（m） */
private fun niceLength(m: Float): Float {
    if (m <= 1f) return 1f
    val p = 10.0.pow(floor(log10(m.toDouble()))).toFloat()
    val d = m / p
    return p * when {
        d >= 5f -> 5f
        d >= 2f -> 2f
        else -> 1f
    }
}
