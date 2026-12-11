package com.ictools.ichomelauncher.ui.panel

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.PanelMetrics
import com.ictools.ichomelauncher.ui.theme.IhlColors
import com.ictools.ichomelauncher.ui.theme.PanelShape
import kotlin.math.PI
import kotlin.math.sin

/**
 * フローティングパネルの共通部品。
 * タイトルバーのドラッグで移動、右下の三角ハンドルのドラッグでリサイズ、タッチでフォーカス。
 * 座標・サイズはすべて dp。
 */
@Composable
fun FloatingPanel(
    title: String,
    xDp: Float,
    yDp: Float,
    widthDp: Float,
    heightDp: Float,
    focused: Boolean,
    positionLocked: Boolean,
    sizeLocked: Boolean,
    onToggleLockPosition: () -> Unit,
    onToggleLockSize: () -> Unit,
    onFocus: () -> Unit,
    onClose: () -> Unit,
    onMove: (dxDp: Float, dyDp: Float) -> Unit,
    onResize: (dwDp: Float, dhDp: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
    appear: () -> Float = { 1f },   // 開閉のアニメーションの進み具合（0：閉じている〜1：開いている）
    animations: Boolean = true,     // フォーカスの枠の色などをなめらかに変える
    sweep: () -> Float = { -1f },   // 枠を走る光の進み具合（0〜1。負なら走っていない。v0.14.0〜）
    sweepPhase: Float = 0f,         // 光が走り出す位置（枠の周の割合 0〜1。パネルごとにずらす）
    pulse: () -> Float = { 0f },    // 音楽に合わせた枠の光の強さ（0〜1。v0.14.0〜）
    content: @Composable () -> Unit
) {
    // フォーカスが移ったら枠とタイトルの色をなめらかに変え、フォーカスした瞬間は枠を少し太くする（v0.13.0〜）
    val colorSpec = tween<Color>(if (animations) 180 else 0)
    val borderColor by animateColorAsState(if (focused) IhlColors.BorderFocused else IhlColors.Border, colorSpec, label = "panel-border")
    val titleColor by animateColorAsState(if (focused) IhlColors.Accent else IhlColors.TextDim, colorSpec, label = "panel-title")
    val borderWidth = remember { Animatable(1f) }
    LaunchedEffect(focused, animations) {
        if (focused && animations) {
            borderWidth.snapTo(2.5f)
            borderWidth.animateTo(1f, tween(320))
        } else {
            borderWidth.snapTo(1f)
        }
    }

    // pointerInput 内から常に最新のコールバックを呼ぶため
    val currentOnFocus by rememberUpdatedState(onFocus)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnResize by rememberUpdatedState(onResize)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    Column(
        modifier
            .offset { IntOffset(xDp.dp.roundToPx(), yDp.dp.roundToPx()) }
            // 開くときは少し小さい・下からふわっと出て、閉じるときは逆に消える
            .graphicsLayer {
                val a = appear()
                alpha = a
                val s = 0.94f + 0.06f * a
                scaleX = s
                scaleY = s
                translationY = (1f - a) * 10.dp.toPx()
            }
            .size(widthDp.dp, heightDp.dp)
            // パネル内のどこを触ってもフォーカス（最前面）にする。イベントは消費しない
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    currentOnFocus()
                }
            }
            .clip(PanelShape)
            .background(IhlColors.PanelBackground)
            .border(borderWidth.value.dp, borderColor, PanelShape)
            // 枠の光（音楽の強さ・ときどき走る光）。値は描くときだけ読むので、毎フレームの再構成は起きない
            .drawWithCache {
                val outline = PanelShape.createOutline(size, layoutDirection, this)
                val path = Path().apply { addOutline(outline) }
                val measure = PathMeasure().apply { setPath(path, true) }
                val length = measure.length
                val segment = Path()
                val glowColor = IhlColors.BorderFocused
                onDrawWithContent {
                    drawContent()
                    // 音楽の強さに合わせて枠を光らせる
                    val p = pulse().coerceIn(0f, 1f)
                    if (p > 0.02f) {
                        drawPath(path, glowColor.copy(alpha = 0.18f * p), style = Stroke((2f + 6f * p).dp.toPx()))
                        drawPath(path, glowColor.copy(alpha = 0.35f + 0.6f * p), style = Stroke((1f + 1.5f * p).dp.toPx()))
                    }
                    // 枠を一周する短い光（始まりと終わりはふわっと）
                    val t = sweep()
                    if (t in 0f..1f && length > 0f) {
                        val segLen = length * 0.15f
                        val start = ((sweepPhase + t) % 1f) * length
                        val end = start + segLen
                        segment.reset()
                        measure.getSegment(start, minOf(end, length), segment, true)
                        if (end > length) measure.getSegment(0f, end - length, segment, true)
                        val a = sin(t * PI).toFloat()
                        drawPath(segment, glowColor.copy(alpha = 0.22f * a), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                        drawPath(segment, glowColor.copy(alpha = 0.9f * a), style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
    ) {
        // ---- タイトルバー（ドラッグで移動。位置固定中は動かない） ----
        Row(
            Modifier
                .fillMaxWidth()
                .height(PanelMetrics.TITLE_BAR_HEIGHT.dp)
                .pointerInput(positionLocked) {
                    if (positionLocked) return@pointerInput
                    detectDragGestures(
                        onDragEnd = { currentOnDragEnd() },
                        onDragCancel = { currentOnDragEnd() }
                    ) { change, amount ->
                        change.consume()
                        currentOnMove(amount.x.toDp().value, amount.y.toDp().value)
                    }
                }
                .padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // タイトルと固定中の印は残りの幅をすべて使う（ボタンを右端に寄せるため）
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f, fill = false),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // 固定中の印
                val lockTag = when {
                    positionLocked && sizeLocked -> " [fixed]"
                    positionLocked -> " [pos]"
                    sizeLocked -> " [size]"
                    else -> ""
                }
                if (lockTag.isNotEmpty()) Text(lockTag, color = IhlColors.TextDim, fontSize = 10.sp, maxLines = 1)
            }
            // パネルメニュー（位置・サイズの固定）
            var menu by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .size(width = 26.dp, height = PanelMetrics.TITLE_BAR_HEIGHT.dp)
                    .clickable { menu = true },
                contentAlignment = Alignment.Center
            ) {
                Text("⋮", color = IhlColors.TextDim)
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text((if (positionLocked) "[x] " else "[ ] ") + "位置を固定") },
                        onClick = { menu = false; onToggleLockPosition() }
                    )
                    DropdownMenuItem(
                        text = { Text((if (sizeLocked) "[x] " else "[ ] ") + "サイズを固定") },
                        onClick = { menu = false; onToggleLockSize() }
                    )
                }
            }
            // 閉じるボタン（右上はカットされているので少し内側に置く）。固定中は押せない
            val closable = !positionLocked && !sizeLocked
            Box(
                Modifier
                    .size(PanelMetrics.TITLE_BAR_HEIGHT.dp)
                    .padding(end = 6.dp)
                    .clickable(enabled = closable, onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Text("✕", color = if (closable) IhlColors.TextDim else IhlColors.Line)
            }
        }
        // タイトルバー下の区切り線
        Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))

        // ---- 本体 ----
        Box(Modifier.weight(1f).fillMaxWidth()) {
            content()

            // ---- リサイズハンドル（右下の小さな三角。サイズ固定中は出さない） ----
            if (!sizeLocked) Canvas(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = { currentOnDragEnd() },
                            onDragCancel = { currentOnDragEnd() }
                        ) { change, amount ->
                            change.consume()
                            currentOnResize(amount.x.toDp().value, amount.y.toDp().value)
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w - 3.dp.toPx(), h * 0.4f)
                    lineTo(w - 3.dp.toPx(), h - 3.dp.toPx())
                    lineTo(w * 0.4f, h - 3.dp.toPx())
                    close()
                }
                drawPath(path, color = if (focused) IhlColors.BorderFocused else IhlColors.Border)
            }
        }
    }
}

/** パネル本体の標準的な内側余白付きコンテナ */
@Composable
fun PanelBody(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().padding(8.dp)) { content() }
}
