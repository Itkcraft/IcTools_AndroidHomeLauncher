package com.ictools.ichomelauncher.data

import android.app.Notification
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 今通知バーに出ている通知の、アプリ（パッケージ）ごとの件数（v0.12.0〜）。
 * お気に入りのアイコンに件数のバッジを付けるのに使う。
 * 通知リスナーが更新し、画面はそれを見るだけ。プロセス内で 1 つだけ持つ。
 */
object ActiveNotifications {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** パッケージ名 → 通知の件数（0 件のアプリは入らない） */
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    /**
     * 今出ている通知の一覧から数え直す。
     * 常駐通知（音楽の操作など）・グループのまとめ通知・自分自身の通知は数えない（Android のバッジと同じ考え方）。
     */
    fun update(active: Array<StatusBarNotification>?, ownPackage: String) {
        _counts.value = active.orEmpty()
            .filter { sbn ->
                sbn.packageName != ownPackage &&
                    !sbn.isOngoing &&
                    sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
            }
            .groupingBy { it.packageName }
            .eachCount()
    }

    /** 通知リスナーが切れたとき（件数が分からなくなるので消す） */
    fun clear() {
        _counts.value = emptyMap()
    }
}
