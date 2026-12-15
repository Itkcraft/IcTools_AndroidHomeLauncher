package com.ictools.ichomelauncher

import android.app.Activity
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast
import com.ictools.ichomelauncher.data.PinnedShortcutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 他のアプリの「ホーム画面に追加」（v0.27.0〜）。OS はホームアプリにだけこの画面を開くので、
 * ショートカットを受け取って保存し、Apps パネルの上に出す。画面は持たず、受け取ったらすぐ閉じる。
 * ウィジェットの追加（REQUEST_TYPE_APPWIDGET）はここでは受け取らない（ウィジェットパネルから足す）
 */
class PinShortcutActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launcherApps = getSystemService(LauncherApps::class.java)
        val request = runCatching { launcherApps.getPinItemRequest(intent) }.getOrNull()
        val info = request?.takeIf { it.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT }?.shortcutInfo
        if (request == null || info == null || !request.isValid) {
            Toast.makeText(this, "IHL はショートカットだけ追加できます", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val accepted = runCatching { request.accept() }.getOrDefault(false)
        if (accepted) {
            val label = (info.shortLabel ?: info.longLabel ?: info.id).toString()
            val repo = PinnedShortcutRepository(applicationContext)
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { repo.add(info) }
            Toast.makeText(this, "「$label」を Apps パネルに追加しました", Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
