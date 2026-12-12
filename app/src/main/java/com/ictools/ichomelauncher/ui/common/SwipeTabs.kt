package com.ictools.ichomelauncher.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** タブを切り替えるのに必要な横スワイプの距離 */
private val SWIPE_SWITCH_THRESHOLD = 56.dp

/**
 * 左右のスワイプでタブ／ページを切り替える（v0.16.0〜）。
 * 左へスワイプで step = +1（次）、右へで step = -1（前）を onSwitch に渡す。
 * 中のスライダーや横スクロールが先に指を使ったときは反応しない（縦スクロール・タップもそのまま使える）。
 * パネルの移動（タイトルバー）やランチャーのジェスチャーとは場所が別なのでぶつからない。
 */
@Composable
fun Modifier.swipeToSwitch(enabled: Boolean = true, onSwitch: (Int) -> Unit): Modifier {
    val callback by rememberUpdatedState(onSwitch)
    val threshold = with(LocalDensity.current) { SWIPE_SWITCH_THRESHOLD.toPx() }
    if (!enabled) return this
    return this.pointerInput(threshold) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                when {
                    total <= -threshold -> callback(1)
                    total >= threshold -> callback(-1)
                }
            }
        ) { change, amount ->
            change.consume()
            total += amount
        }
    }
}

/** 一覧の中で step だけ移動した先（端まで行ったら反対側に戻る） */
fun <T> List<T>.stepFrom(current: T, step: Int): T {
    if (isEmpty()) return current
    val i = indexOf(current).coerceAtLeast(0)
    return this[((i + step) % size + size) % size]
}

/**
 * タブの中身を、切り替えた向きに横スライドして入れ替える（v0.16.0〜）。
 * order はタブの並び（向きを決めるのに使う）。
 */
@Composable
fun <T> SlideTabContent(
    target: T,
    order: List<T>,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit
) {
    AnimatedContent(
        targetState = target,
        modifier = modifier,
        transitionSpec = {
            val from = order.indexOf(initialState)
            val to = order.indexOf(targetState)
            // 端から反対側へ戻ったときも、スワイプの向きに合わせる
            val d = when {
                from == order.lastIndex && to == 0 -> 1
                from == 0 && to == order.lastIndex && order.size > 2 -> -1
                to >= from -> 1
                else -> -1
            }
            (slideInHorizontally(tween(200)) { w -> w * d } + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(200)) { w -> -w * d } + fadeOut(tween(200)))
        },
        label = "tab-slide"
    ) { t -> content(t) }
}
