package com.ictools.ichomelauncher.ui.boot

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.BuildConfig
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.random.Random

/** 起動アニメーションで打ち出す文字 */
private const val TITLE = "IcTools Home Launcher"

/** ホログラムの色（青緑の光） */
private val Holo = Color(0xFF7FE9FF)

/**
 * 起動アニメーションの進み具合（v0.24.0〜）。
 * 1. 暗い幕の上に「IcTools Home Launcher」をタイプ音つきで 1 文字ずつ打ち出す（ホログラム風）
 * 2. 幕が消えたあと、開いているパネルを上から順（同じ高さなら左から）に 1 枚ずつちらつかせて出す
 * 画面をタップすると最後まで飛ばす。
 */
@Stable
class BootIntroController {
    /** 流している間 true（幕を出す・パネルの表示を止める） */
    var running by mutableStateOf(false)
        private set
    /** 幕と文字を出しているか */
    var titleVisible by mutableStateOf(false)
        private set
    /** 打ち出した文字数 */
    var typedChars by mutableIntStateOf(0)
        private set
    /** 下の小さい行（バージョン）の濃さ 0〜1 */
    var subtitleAlpha by mutableFloatStateOf(0f)
        private set
    /** 幕全体の濃さ 0〜1（最後にフェードアウト） */
    var overlayAlpha by mutableFloatStateOf(1f)
        private set
    /** もう出してよいパネル（流している間だけ使う） */
    var revealed by mutableStateOf<Set<String>>(emptySet())
        private set

    private var skipRequested = false

    /** このパネルを今は隠しておくか */
    fun holds(panelId: String): Boolean = running && panelId !in revealed

    /** タップで飛ばす */
    fun skip() {
        skipRequested = true
    }

    /**
     * 1 回流す。
     * @param panelOrder 開いているパネルを出す順に並べたもの（幕が消える時点で読む）
     * @param onType 1 文字打つたびに呼ぶ（タイプ音）
     */
    suspend fun run(panelOrder: () -> List<String>, onType: () -> Unit) {
        skipRequested = false
        revealed = emptySet()
        typedChars = 0
        subtitleAlpha = 0f
        overlayAlpha = 1f
        titleVisible = true
        running = true
        try {
            // 少し待ってから打ち始める（音の読み込みと画面の準備のため）
            if (!wait(350)) return
            for (i in 1..TITLE.length) {
                typedChars = i
                if (TITLE[i - 1] != ' ') onType()
                // 少しだけ間隔をばらつかせて、人が打っているように見せる
                if (!wait(48L + Random.nextLong(0, 30))) return
            }
            // バージョンの行をふわっと出す
            for (step in 1..6) {
                subtitleAlpha = step / 6f
                if (!wait(40)) return
            }
            if (!wait(550)) return
            // 幕を消す
            for (step in 1..8) {
                overlayAlpha = 1f - step / 8f
                if (!wait(35)) return
            }
            titleVisible = false
            // パネルを順番に出す
            for (id in panelOrder()) {
                revealed = revealed + id
                if (!wait(120)) return
            }
            wait(400)
        } finally {
            // 飛ばした・途中で止まったときも全部出して終える
            titleVisible = false
            overlayAlpha = 0f
            running = false
            revealed = emptySet()
        }
    }

    /** ms だけ待つ。飛ばされたら false */
    private suspend fun wait(ms: Long): Boolean {
        var left = ms
        while (left > 0) {
            if (skipRequested) return false
            val step = min(left, 20L)
            delay(step)
            left -= step
        }
        return !skipRequested
    }
}

/** 起動アニメーションの幕と文字（流している間、画面全体を覆う。タップで飛ばす） */
@Composable
fun BootIntroOverlay(controller: BootIntroController, modifier: Modifier = Modifier) {
    if (!controller.running) return
    Box(
        modifier
            .fillMaxSize()
            // 流している間の操作はすべて受け止め、タップで飛ばす
            .pointerInput(controller) { detectTapGestures { controller.skip() } }
    ) {
        if (controller.titleVisible) {
            HoloTitle(controller)
        }
    }
}

/** ホログラム風の文字：光のにじみ・色ずれ・走査線・ちらつき */
@Composable
private fun HoloTitle(controller: BootIntroController) {
    // ちらつきと色ずれは、短い間隔でランダムに変える
    var flicker by remember { mutableFloatStateOf(1f) }
    var jitter by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            flicker = if (Random.nextFloat() < 0.08f) 0.55f else 0.88f + Random.nextFloat() * 0.12f
            jitter = if (Random.nextFloat() < 0.15f) (Random.nextFloat() - 0.5f) * 6f else 0f
            delay(70)
        }
    }
    // 上から下へ流れる明るい帯
    val scan by rememberInfiniteTransition(label = "scan").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "scanY"
    )
    // カーソルの点滅
    val cursorOn by rememberInfiniteTransition(label = "cursor").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse),
        label = "cursorBlink"
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = controller.overlayAlpha }
            .background(Color.Black.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) {
        // 画面の幅に収まる文字の大きさ（等幅なので 1 文字はおよそ 0.6 倍の幅）
        val fontSp = min(28f, maxWidth.value * 0.86f / (TITLE.length * 0.6f))
        val typed = TITLE.take(controller.typedChars)
        val cursor = if (controller.typedChars < TITLE.length || cursorOn > 0.5f) "█" else " "
        val text = typed + cursor
        // 打っていない分は空白で埋め、文字の位置が動かないようにする
        val padded = text.padEnd(TITLE.length + 1, ' ')
        val base = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSp.sp)

        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer { alpha = flicker }) {
            Box {
                // 色ずれ（赤と青の影を左右に少しずらす）
                Text(padded, style = base.copy(color = Color(0x66FF3B6B)), modifier = Modifier.offset(x = (-1.5f + jitter).dp))
                Text(padded, style = base.copy(color = Color(0x663B8BFF)), modifier = Modifier.offset(x = (1.5f - jitter).dp))
                // 本体（光のにじみつき）
                Text(
                    padded,
                    style = base.copy(color = Holo, shadow = Shadow(Holo, Offset.Zero, blurRadius = 18f)),
                    modifier = Modifier.offset(x = jitter.dp * 0.5f)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "ver ${BuildConfig.VERSION_NAME}  //  IcTools",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                    color = Holo.copy(alpha = 0.75f * controller.subtitleAlpha),
                    shadow = Shadow(Holo.copy(alpha = 0.6f * controller.subtitleAlpha), Offset.Zero, blurRadius = 10f)
                )
            )
        }

        // 走査線（細い横線を等間隔に）と、流れる明るい帯
        Canvas(Modifier.fillMaxSize()) {
            val gap = 3.dp.toPx()
            var y = 0f
            val lineColor = Color.Black.copy(alpha = 0.28f)
            while (y < size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                y += gap
            }
            val bandY = scan * size.height
            val bandH = 40.dp.toPx()
            drawRect(
                color = Holo.copy(alpha = 0.06f),
                topLeft = Offset(0f, bandY - bandH / 2f),
                size = androidx.compose.ui.geometry.Size(size.width, bandH)
            )
        }
    }
}
