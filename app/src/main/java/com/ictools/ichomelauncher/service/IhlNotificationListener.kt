package com.ictools.ichomelauncher.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.ictools.ichomelauncher.data.ActiveNotifications
import com.ictools.ichomelauncher.data.NotificationHistory

/**
 * 通知リスナー。
 * 「通知へのアクセス」を許可すると OS が接続する。
 * ・通知履歴の記録
 * ・再生中メディアセッションの取得（MediaSessionManager がこのコンポーネントの許可を要求するため）
 * ・お気に入りのバッジ用に、今出ている通知の件数を数える（v0.12.0〜）
 */
class IhlNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        refreshCounts()
    }

    override fun onListenerDisconnected() {
        ActiveNotifications.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        NotificationHistory.get(this).record(sbn)
        refreshCounts()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        refreshCounts()
    }

    /** 今出ている通知を数え直す（接続が切れている瞬間などは例外になるので無視する） */
    private fun refreshCounts() {
        runCatching { ActiveNotifications.update(activeNotifications, packageName) }
    }
}
