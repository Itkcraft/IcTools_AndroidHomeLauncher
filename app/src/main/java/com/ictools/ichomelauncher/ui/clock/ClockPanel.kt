package com.ictools.ichomelauncher.ui.clock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.ui.theme.IhlColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/** 時計パネル：時刻・日付・曜日。文字の大きさはパネルの幅に合わせる */
@Composable
fun ClockPanel() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // 秒の切り替わりに合わせて更新
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    val time = remember(now) { SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now)) }
    val date = remember(now / 60_000) { SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(now)) }
    val day = remember(now / 60_000) { SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(now)) }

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
            Text(time, color = IhlColors.Accent, fontSize = timeSize.sp, lineHeight = (timeSize * 1.1f).sp)
            // 行の高さも文字サイズに合わせる（既定の行の高さだと、小さい文字でも行が高くなり下が切れる）
            val dateSize = (timeSize * 0.32f).coerceAtLeast(11f)
            val daySize = (timeSize * 0.26f).coerceAtLeast(10f)
            Text(date, fontSize = dateSize.sp, lineHeight = (dateSize * 1.3f).sp)
            Text(day, color = IhlColors.TextDim, fontSize = daySize.sp, lineHeight = (daySize * 1.3f).sp)
        }
    }
}
