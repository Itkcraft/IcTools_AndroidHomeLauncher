package com.ictools.ichomelauncher.ui.pad

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import android.os.SystemClock
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.gesture.GestureAction
import com.ictools.ichomelauncher.gesture.GestureType
import com.ictools.ichomelauncher.gesture.backgroundGestures
import com.ictools.ichomelauncher.ui.theme.IhlColors
import kotlinx.coroutines.delay

/**
 * タッチパッドパネル：中でスワイプ・タップ・ダブルタップ・長押しをすると、
 * タッチパッド用に割り当てたアクションを実行する。背景がパネルで隠れていても操作できる。
 */
@Composable
fun PadPanel(onGesture: (GestureType) -> GestureAction, trail: Boolean = true) {
    // 直前に検出したジェスチャーを少しの間表示する
    var last by remember { mutableStateOf<String?>(null) }
    var serial by remember { mutableIntStateOf(0) }
    LaunchedEffect(serial) {
        if (last != null) {
            delay(1500)
            last = null
        }
    }
    val line = IhlColors.Line
    // 指の跡（v0.14.0〜）：点を時刻つきで貯め、古いものから消す。描くのは Canvas の中だけ
    val points = remember { ArrayList<TrailPoint>() }
    var frame by remember { mutableLongStateOf(0L) }    // 描き直しの合図（Canvas の中でだけ読む）
    var fading by remember { mutableStateOf(false) }    // 跡が残っている間だけ毎フレーム動かす
    LaunchedEffect(fading) {
        if (!fading) return@LaunchedEffect
        while (true) {
            withFrameMillis { }
            val now = SystemClock.uptimeMillis()
            points.removeAll { now - it.time > TRAIL_MS }
            frame = now
            if (points.isEmpty()) break
        }
        fading = false
    }
    val accent = IhlColors.Accent
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (!trail) Modifier else Modifier.pointerInput(Unit) {
                    // ジェスチャーの判定より先に見るだけ（消費しない）
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val now = SystemClock.uptimeMillis()
                            event.changes.forEach { c ->
                                if (c.pressed) points.add(TrailPoint(c.id.value, c.position, now, start = !c.previousPressed))
                            }
                            if (points.size > 400) points.subList(0, points.size - 400).clear()
                            frame = now
                            if (!fading && points.isNotEmpty()) fading = true
                        }
                    }
                }
            )
            .backgroundGestures(onDown = {}, ignoreSystemZones = false, detectTap = true) { type ->
                val action = onGesture(type)
                last = "${type.id} → ${action.id}"
                serial++
            },
        contentAlignment = Alignment.Center
    ) {
        // 操作面であることが分かるよう、点線の十字と枠を描く
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
            val w = size.width
            val h = size.height
            drawLine(line, Offset(w / 2, 0f), Offset(w / 2, h), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            drawLine(line, Offset(0f, h / 2), Offset(w, h / 2), strokeWidth = 1.dp.toPx(), pathEffect = dash)
        }
        if (trail) {
            Canvas(Modifier.fillMaxSize()) {
                val now = frame   // これを読むことで、点が増えたり消えたりするたびに描き直す
                for (i in 1 until points.size) {
                    val a = points[i - 1]
                    val b = points[i]
                    if (a.pointer != b.pointer || b.start) continue
                    val life = (1f - (now - b.time).toFloat() / TRAIL_MS).coerceIn(0f, 1f)
                    if (life <= 0f) continue
                    drawLine(accent.copy(alpha = 0.25f * life), a.position, b.position, strokeWidth = (10f * life).dp.toPx(), cap = StrokeCap.Round)
                    drawLine(accent.copy(alpha = 0.9f * life), a.position, b.position, strokeWidth = (1f + 3f * life).dp.toPx(), cap = StrokeCap.Round)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val text = last
            if (text != null) {
                Text(text, color = IhlColors.Accent)
            } else {
                Text("touch pad", color = IhlColors.TextDim, fontSize = 11.sp)
                Text("swipe / tap / double tap / long press", color = IhlColors.TextDim, fontSize = 9.sp)
            }
        }
    }
}

/** 指の跡の 1 点 */
private class TrailPoint(val pointer: Long, val position: Offset, val time: Long, val start: Boolean)

/** 指の跡が消えるまでの時間（ミリ秒） */
private const val TRAIL_MS = 450L
