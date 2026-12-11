package com.ictools.ichomelauncher.ui.weather

import com.ictools.ichomelauncher.ui.common.rememberIsStarted
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ictools.ichomelauncher.data.PermissionState
import com.ictools.ichomelauncher.data.WeatherData
import com.ictools.ichomelauncher.data.WeatherKind
import com.ictools.ichomelauncher.data.WeatherRepository
import com.ictools.ichomelauncher.data.WeatherState
import com.ictools.ichomelauncher.ui.common.PermissionPrompt
import com.ictools.ichomelauncher.ui.common.WireButton
import com.ictools.ichomelauncher.ui.common.shortTime
import com.ictools.ichomelauncher.ui.theme.IhlColors
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** 天気パネルから呼ぶ操作 */
class WeatherActions(
    val acquire: () -> Unit,              // 表示されたとき（定期的に取り直し始める）
    val release: () -> Unit,              // 隠れたとき
    val refresh: () -> Unit,              // 今すぐ取り直す
    val onPermissionResult: () -> Unit,
    val openLocationSettings: () -> Unit,
    val openAppInfo: () -> Unit
)

// 天気アイコンの色（暗い背景で見やすい色）
private val SunColor = Color(0xFFFFC857)
private val MoonColor = Color(0xFFE8E3C8)
private val RainColor = Color(0xFF6FB7FF)
private val BoltColor = Color(0xFFFFE066)

/**
 * 天気パネル（v0.14.0〜）：今の天気・気温・体感・湿度・風、今日と明日の最高／最低と降水確率、12 時間先まで。
 * 横長のパネルなら今の天気を左、予報を右に並べる。
 * 天気のアイコンは動く（太陽が回る・雨や雪が降る）。アニメーションが OFF なら止まった絵。
 * データは Open-Meteo（CC BY 4.0）。出典はパネルの下に出す。
 */
@Composable
fun WeatherPanel(state: WeatherState, permissions: PermissionState, animations: Boolean, actions: WeatherActions) {
    val hasPermission = permissions.coarseLocation || permissions.fineLocation
    // 表示中で、かつ IHL が画面に見えている間だけ取り直しを続ける（v0.14.1〜）
    val started = rememberIsStarted()
    val active = hasPermission && started
    DisposableEffect(active) {
        if (active) actions.acquire()
        onDispose { if (active) actions.release() }
    }
    if (!hasPermission) {
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            actions.onPermissionResult()
        }
        PermissionPrompt(
            message = "天気を出すには位置情報の許可が必要です",
            buttons = listOf(
                "許可する" to { launcher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)) },
                "アプリ情報を開く" to actions.openAppInfo
            ),
            note = "おおよその位置で十分です。緯度・経度（小数第 3 位まで）を天気の取得のために Open-Meteo へ送ります。IHL には保存しません。"
        )
        return
    }
    val data = state.data
    if (data == null) {
        Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (state.loading) "天気を取得しています…" else "天気をまだ取得できていません", color = IhlColors.TextDim)
            state.error?.let { Text(it, color = IhlColors.TextDim, fontSize = 11.sp) }
            if (!permissions.locationEnabled) WireButton("位置情報の設定を開く", onClick = actions.openLocationSettings)
            WireButton("更新", onClick = actions.refresh)
            Spacer(Modifier.weight(1f))
            Credit()
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val wide = w > h * 1.3f && w >= 380.dp
        if (wide) {
            Row(Modifier.fillMaxSize().padding(start = 10.dp, top = 6.dp, end = 10.dp, bottom = 6.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Header(state, data, actions)
                    Current(data, animations, iconSize = minOf(h * 0.4f, 96.dp))
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.width(1.dp).fillMaxHeight().background(IhlColors.Line))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1.1f).fillMaxHeight()) {
                    Days(data)
                    Spacer(Modifier.height(6.dp))
                    Hours(data)
                    Spacer(Modifier.weight(1f))
                    Credit()
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(start = 10.dp, top = 6.dp, end = 10.dp, bottom = 6.dp)
            ) {
                Header(state, data, actions)
                Current(data, animations, iconSize = minOf(w * 0.3f, 88.dp))
                Spacer(Modifier.height(6.dp))
                Days(data)
                Spacer(Modifier.height(6.dp))
                Hours(data)
                Spacer(Modifier.height(6.dp))
                Credit()
            }
        }
    }
}

/** 地名・取得時刻・更新ボタン */
@Composable
private fun Header(state: WeatherState, data: WeatherData, actions: WeatherActions) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(data.place ?: "現在地", maxLines = 1, overflow = TextOverflow.Ellipsis)
            val status = when {
                state.loading -> "更新中…"
                state.error != null -> "更新できませんでした（${shortTime(data.fetchedAt)} の情報）"
                else -> "${shortTime(data.fetchedAt)} 更新"
            }
            Text(status, color = IhlColors.TextDim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        WireButton("↻", onClick = actions.refresh)
    }
}

/** 今の天気：アイコン・気温・天気の名前・体感・湿度・風 */
@Composable
private fun Current(data: WeatherData, animations: Boolean, iconSize: Dp) {
    val now = data.now
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        WeatherIcon(WeatherRepository.kind(now.code), now.isDay, Modifier.size(iconSize), animate = animations)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("${now.tempC.roundToInt()}°", color = IhlColors.Accent, fontSize = 40.sp, lineHeight = 44.sp)
            Text(WeatherRepository.label(now.code), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "体感 ${now.feelsC.roundToInt()}°  湿度 ${now.humidity}%  風 ${now.windKmh.roundToInt()}km/h",
                color = IhlColors.TextDim, fontSize = 11.sp, maxLines = 2, lineHeight = 14.sp
            )
        }
    }
}

/** 今日・明日の最高／最低と降水確率 */
@Composable
private fun ColumnScope.Days(data: WeatherData) {
    DayLine("今日", data.today.maxC, data.today.minC, data.today.precipPercent, data.today.code)
    data.tomorrow?.let { DayLine("明日", it.maxC, it.minC, it.precipPercent, it.code) }
}

@Composable
private fun DayLine(label: String, max: Double, min: Double, precip: Int?, code: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = IhlColors.TextDim, modifier = Modifier.width(40.dp))
        WeatherIcon(WeatherRepository.kind(code), true, Modifier.size(18.dp), animate = false)
        Spacer(Modifier.width(6.dp))
        Text("${max.roundToInt()}° / ${min.roundToInt()}°", modifier = Modifier.weight(1f))
        Text(precip?.let { "☂ $it%" } ?: "", color = if ((precip ?: 0) >= 50) RainColor else IhlColors.TextDim, fontSize = 12.sp)
    }
}

/** 12 時間先までを横に並べる（横にスクロールできる） */
@Composable
private fun Hours(data: WeatherData) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(IhlColors.Line))
    LazyRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(data.hours) { h ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${h.hour}時", color = IhlColors.TextDim, fontSize = 10.sp)
                WeatherIcon(WeatherRepository.kind(h.code), true, Modifier.size(22.dp).padding(vertical = 2.dp), animate = false)
                Text("${h.tempC.roundToInt()}°", fontSize = 12.sp)
                Text(h.precipPercent?.let { "$it%" } ?: "", color = if ((h.precipPercent ?: 0) >= 50) RainColor else IhlColors.TextDim, fontSize = 9.sp)
            }
        }
    }
}

/** 出典（CC BY 4.0 の表示） */
@Composable
private fun Credit() {
    Text("Weather data by Open-Meteo.com (CC BY 4.0)", color = IhlColors.TextDim, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * 天気のアイコン（Canvas で描く。画像は使わない）。
 * [animate] のとき：太陽がゆっくり回る、雲が揺れる、雨・雪が降る、雷が光る、霧が流れる。
 */
@Composable
fun WeatherIcon(kind: WeatherKind, isDay: Boolean, modifier: Modifier, animate: Boolean) {
    val t = if (animate) {
        val transition = rememberInfiniteTransition(label = "weather-icon")
        val v by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "weather-t"
        )
        v
    } else 0f
    val cloud = IhlColors.Text
    Canvas(modifier) {
        val s = size.minDimension
        when (kind) {
            WeatherKind.CLEAR -> if (isDay) drawSun(center, s * 0.22f, t * 30f) else drawMoon(center, s * 0.28f)
            WeatherKind.PARTLY -> {
                val c = Offset(center.x - s * 0.14f, center.y - s * 0.12f)
                if (isDay) drawSun(c, s * 0.17f, t * 30f) else drawMoon(c, s * 0.2f)
                drawCloud(Offset(center.x + s * 0.06f, center.y + s * 0.1f), s * 0.8f, cloud, sin(t * 2 * PI).toFloat() * s * 0.02f)
            }
            WeatherKind.CLOUDY -> {
                drawCloud(Offset(center.x + s * 0.08f, center.y - s * 0.08f), s * 0.6f, cloud.copy(alpha = 0.5f), 0f)
                drawCloud(Offset(center.x - s * 0.04f, center.y + s * 0.06f), s * 0.85f, cloud, sin(t * 2 * PI).toFloat() * s * 0.02f)
            }
            WeatherKind.FOG -> {
                for (i in 0 until 4) {
                    val y = center.y - s * 0.24f + i * s * 0.16f
                    val shift = sin((t + i * 0.25f) * 2 * PI).toFloat() * s * 0.06f
                    drawLine(cloud.copy(alpha = 0.75f), Offset(s * 0.12f + shift, y), Offset(s * 0.88f + shift, y), strokeWidth = s * 0.05f, cap = StrokeCap.Round)
                }
            }
            WeatherKind.RAIN, WeatherKind.SNOW, WeatherKind.THUNDER -> {
                val cloudCenter = Offset(center.x, center.y - s * 0.14f)
                if (kind == WeatherKind.THUNDER) {
                    // 1 周期のうち短い間だけ明るく光る
                    val flash = if (t in 0.62f..0.7f || t in 0.76f..0.8f) 1f else 0.55f
                    drawBolt(Offset(center.x, center.y + s * 0.12f), s * 0.34f, BoltColor.copy(alpha = flash))
                } else {
                    drawFalling(kind, s, center.y + s * 0.02f, t)
                }
                drawCloud(cloudCenter, s * 0.85f, cloud, 0f)
            }
        }
    }
}

/** 太陽：丸と、回る 8 本の光 */
private fun DrawScope.drawSun(c: Offset, r: Float, angle: Float) {
    drawCircle(SunColor, r, c)
    rotate(angle, pivot = c) {
        for (i in 0 until 8) {
            val a = i * PI / 4
            val from = Offset(c.x + (r * 1.35f) * kotlin.math.cos(a).toFloat(), c.y + (r * 1.35f) * kotlin.math.sin(a).toFloat())
            val to = Offset(c.x + (r * 1.8f) * kotlin.math.cos(a).toFloat(), c.y + (r * 1.8f) * kotlin.math.sin(a).toFloat())
            drawLine(SunColor, from, to, strokeWidth = r * 0.22f, cap = StrokeCap.Round)
        }
    }
}

/** 月：三日月（大きい丸から少しずらした丸をくり抜く） */
private fun DrawScope.drawMoon(c: Offset, r: Float) {
    val full = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.5f, c.y - r * 0.3f), r * 0.9f)) }
    val moon = Path().apply { op(full, cut, PathOperation.Difference) }
    drawPath(moon, MoonColor)
}

/** 雲：丸 3 つと角の丸い四角 */
private fun DrawScope.drawCloud(c: Offset, w: Float, color: Color, dx: Float) {
    val h = w * 0.28f
    val left = c.x - w / 2 + dx
    drawRoundRect(color, Offset(left, c.y), Size(w, h), CornerRadius(h / 2, h / 2))
    drawCircle(color, w * 0.18f, Offset(left + w * 0.3f, c.y))
    drawCircle(color, w * 0.24f, Offset(left + w * 0.55f, c.y - w * 0.04f))
    drawCircle(color, w * 0.14f, Offset(left + w * 0.78f, c.y + w * 0.04f))
}

/** 雨（斜めの線）か雪（点）が雲の下を降る */
private fun DrawScope.drawFalling(kind: WeatherKind, s: Float, top: Float, t: Float) {
    val fall = s * 0.4f
    for (i in 0 until 4) {
        val x = s * (0.26f + i * 0.16f)
        // それぞれ少しずつずらして降らせる
        val p = (t + i * 0.27f) % 1f
        val y = top + p * fall
        val alpha = (1f - p).coerceIn(0f, 1f)
        if (kind == WeatherKind.SNOW) {
            drawCircle(Color.White.copy(alpha = alpha), s * 0.04f, Offset(x + sin(p * 2 * PI).toFloat() * s * 0.03f, y))
        } else {
            drawLine(RainColor.copy(alpha = alpha), Offset(x, y), Offset(x - s * 0.04f, y + s * 0.1f), strokeWidth = s * 0.035f, cap = StrokeCap.Round)
        }
    }
}

/** 稲妻 */
private fun DrawScope.drawBolt(c: Offset, h: Float, color: Color) {
    val p = Path().apply {
        moveTo(c.x + h * 0.08f, c.y - h * 0.5f)
        lineTo(c.x - h * 0.22f, c.y + h * 0.05f)
        lineTo(c.x - h * 0.02f, c.y + h * 0.05f)
        lineTo(c.x - h * 0.12f, c.y + h * 0.5f)
        lineTo(c.x + h * 0.22f, c.y - h * 0.08f)
        lineTo(c.x + h * 0.02f, c.y - h * 0.08f)
        close()
    }
    drawPath(p, color)
}
