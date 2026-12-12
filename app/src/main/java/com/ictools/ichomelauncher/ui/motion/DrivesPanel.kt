package com.ictools.ichomelauncher.ui.motion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.data.DrivePoint
import com.ictools.ichomelauncher.data.DriveRecord
import com.ictools.ichomelauncher.data.PermissionState
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.theme.IhlColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max

/** ドライブ記録パネルの操作 */
class DriveActions(
    val delete: (String) -> Unit,   // 1 件消す
    val clear: () -> Unit,          // 全部消す
    val finishNow: () -> Unit       // 走行中の記録を今すぐ終える
)

/**
 * ドライブ記録パネル（v0.20.0〜）：走るたびに自動で残した距離・時間・平均／最高速度の一覧。
 * 行をタップすると走った道を出す。del は 2 回押し。
 * 記録は GPS が動いている間（速度メーター・コンパス・軌跡などのパネルを表示している間）だけ。
 */
@Composable
fun DrivesPanel(
    log: List<DriveRecord>,
    current: DriveRecord?,
    actions: DriveActions,
    permissions: PermissionState,
    motionActions: MotionActions
) {
    // このパネルを出している間も GPS を動かす（他の GPS パネルを閉じていても記録できるように）
    KeepMonitoring(motionActions, permissions.fineLocation)
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 8.dp)) {
        // ---- 見出し：件数と合計 ----
        val totalKm = log.sumOf { it.meters } / 1000.0
        Text("${log.size} drives · 合計 %.1f km".format(totalKm), color = IhlColors.TextDim, fontSize = 11.sp)
        if (!(permissions.fineLocation && permissions.locationEnabled)) {
            Spacer(Modifier.height(4.dp))
            GpsNotice(permissions, motionActions, compact = true)
        }
        // ---- 走行中 ----
        if (current != null) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "● 走行中  %.1f km  %s  最高 %.0f".format(current.meters / 1000.0, formatDuration(current.movingMillis), current.maxKmh),
                    color = IhlColors.Accent, fontSize = 12.sp, modifier = Modifier.weight(1f)
                )
                Text(
                    "end", color = IhlColors.TextDim, fontSize = 11.sp,
                    modifier = Modifier.clickable(onClick = actions.finishNow).padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        if (log.isEmpty()) {
            Text(
                "まだ記録がありません。速度メーターなど GPS を使うパネルを出したまま走ると、自動で記録します（止まって 5 分で 1 回分）",
                color = IhlColors.TextDim, fontSize = 11.sp, lineHeight = 15.sp
            )
            return@Column
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(log, key = { it.id }) { d ->
                val open = expanded == d.id
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { expanded = if (open) null else d.id; confirmDelete = null }
                        .padding(vertical = 4.dp)
                ) {
                    Text(formatStart(d), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "%.1f km  %s  平均 %.0f / 最高 %.0f km/h".format(d.meters / 1000.0, formatDuration(d.movingMillis), d.avgKmh, d.maxKmh),
                        color = IhlColors.TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (open) {
                        Spacer(Modifier.height(4.dp))
                        if (d.points.size >= 2) {
                            RouteCanvas(d.points, Modifier.fillMaxWidth().height(160.dp))
                        } else {
                            Text("道の記録がありません", color = IhlColors.TextDim, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row {
                            WireButton(if (confirmDelete == d.id) "もう一度で削除" else "del", onClick = {
                                if (confirmDelete == d.id) {
                                    actions.delete(d.id)
                                    confirmDelete = null
                                    expanded = null
                                } else {
                                    confirmDelete = d.id
                                }
                            })
                        }
                    }
                }
            }
            item(key = "clear") {
                Spacer(Modifier.height(8.dp))
                WireButton(if (confirmClear) "もう一度で全部消す" else "全部消す", onClick = {
                    if (confirmClear) {
                        actions.clear()
                        confirmClear = false
                    } else {
                        confirmClear = true
                    }
                })
            }
        }
    }
}

/** 走った道を描く（全体がパネルに収まる縮尺。出発点は丸、終点は塗り） */
@Composable
private fun RouteCanvas(points: List<DrivePoint>, modifier: Modifier) {
    val wire = IhlColors.BorderFocused
    val accent = IhlColors.Accent
    val dim = IhlColors.TextDim
    // 緯度経度 → 基準点からの東西・南北のメートル（狭い範囲なので平面とみなす）
    val meters = remember(points) {
        val lat0 = points.first().lat
        val lon0 = points.first().lon
        val mPerLat = 111_320.0
        val mPerLon = 111_320.0 * cos(lat0 * PI / 180.0)
        points.map { Offset(((it.lon - lon0) * mPerLon).toFloat(), ((it.lat - lat0) * mPerLat).toFloat()) }
    }
    Canvas(modifier) {
        val pad = 8.dp.toPx()
        val minX = meters.minOf { it.x }
        val maxX = meters.maxOf { it.x }
        val minY = meters.minOf { it.y }
        val maxY = meters.maxOf { it.y }
        val spanX = max(maxX - minX, 100f)
        val spanY = max(maxY - minY, 100f)
        val scale = minOf((size.width - pad * 2) / spanX, (size.height - pad * 2) / spanY)
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        fun toPx(p: Offset) = Offset(size.width / 2f + (p.x - cx) * scale, size.height / 2f - (p.y - cy) * scale)
        val path = Path()
        meters.forEachIndexed { i, p ->
            val q = toPx(p)
            if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
        }
        drawPath(path, wire.copy(alpha = 0.25f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, wire, style = Stroke(1.5f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(dim, radius = 4.dp.toPx(), center = toPx(meters.first()), style = Stroke(1.5f.dp.toPx()))
        drawCircle(accent, radius = 4.dp.toPx(), center = toPx(meters.last()))
    }
}

/** 「12/13(日) 08:10〜08:52」 */
private fun formatStart(d: DriveRecord): String {
    val day = SimpleDateFormat("M/d(E) HH:mm", Locale.JAPAN).format(Date(d.startAt))
    val end = SimpleDateFormat("HH:mm", Locale.JAPAN).format(Date(d.endAt))
    return "$day〜$end"
}

/** 動いていた時間（「1時間 05分」「42分」） */
private fun formatDuration(ms: Long): String {
    val min = ms / 60_000L
    return if (min >= 60) "%d時間 %02d分".format(min / 60, min % 60) else "${min}分"
}
