package com.ictools.ichomelauncher.ui.clock

import com.ictools.ichomelauncher.ui.common.rememberIsStarted
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.ui.theme.IhlColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * 時計パネル：時刻・日付・曜日。文字の大きさはパネルの幅に合わせる。
 * [animate] が true のときは、変わった数字だけ下から上へ切り替わる（v0.14.0〜）。
 */
@Composable
fun ClockPanel(animate: Boolean = true) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // 秒の切り替わりに合わせて更新（IHL が裏に回っている間は止める：v0.14.1〜）
    val started = rememberIsStarted()
    LaunchedEffect(started) {
        while (started) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    // 書式は一度だけ作って使い回す（v0.22.0〜。以前は毎秒作り直していた）
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()) }
    val dayFormat = remember { SimpleDateFormat("EEEE", Locale.getDefault()) }
    val time = remember(now) { timeFormat.format(Date(now)) }
    val date = remember(now / 60_000) { dateFormat.format(Date(now)) }
    val day = remember(now / 60_000) { dayFormat.format(Date(now)) }

    BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
        // 等幅 8 文字（HH:mm:ss）が幅に収まり、かつ時刻・日付・曜日の 3 行が高さに収まる大きさ
        // （v0.11.1〜：高さも見るようにした。横長で背の低いパネルだと曜日が下で切れていたため）
        // 3 行の高さ ≒ 時刻 1.1 ＋ 日付 0.32×1.3 ＋ 曜日 0.26×1.3 ≒ 文字サイズ × 1.86（少し余裕を見て 1.95 で割る）
        // 端末の文字の大きさ設定（sp の倍率）の分も割っておく
        val fontScale = LocalDensity.current.fontScale
        val byWidth = maxWidth.value / 5.6f / fontScale
        val byHeight = maxHeight.value / 1.95f / fontScale
        val timeSize = min(byWidth, byHeight).coerceIn(14f, 96f)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            RollingText(time, timeSize, animate)
            // 行の高さも文字サイズに合わせる（既定の行の高さだと、小さい文字でも行が高くなり下が切れる）
            val dateSize = (timeSize * 0.32f).coerceAtLeast(11f)
            val daySize = (timeSize * 0.26f).coerceAtLeast(10f)
            Text(date, fontSize = dateSize.sp, lineHeight = (dateSize * 1.3f).sp)
            Text(day, color = IhlColors.TextDim, fontSize = daySize.sp, lineHeight = (daySize * 1.3f).sp)
        }
    }
}

/** 1 文字ずつ切り替える時刻表示。変わった文字だけ、新しい数字が下から入り、古い数字が上へ抜ける */
@Composable
private fun RollingText(text: String, size: Float, animate: Boolean) {
    // テーマの文字（等幅）を引き継ぐ
    val style = LocalTextStyle.current.merge(TextStyle(color = IhlColors.Accent, fontSize = size.sp, lineHeight = (size * 1.1f).sp))
    if (!animate) {
        Text(text, style = style, maxLines = 1, softWrap = false)
        return
    }
    Row {
        text.forEachIndexed { i, ch ->
            key(i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(tween(280)) { it } + fadeIn(tween(280))) togetherWith
                            (slideOutVertically(tween(280)) { -it } + fadeOut(tween(200))) using
                            SizeTransform(clip = true)
                    },
                    modifier = Modifier.clipToBounds(),
                    label = "clock-digit"
                ) { c ->
                    Text(c.toString(), style = style, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
