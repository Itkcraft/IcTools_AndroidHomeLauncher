package com.ictools.ichomelauncher

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * 共有メニューの「IHL で開く」（v0.17.0〜。v0.17.0 では「IHL で再生」）。
 * 共有された文字列を IHL のホーム画面（MainActivity）に渡す。YouTube の動画は動画パネル、ほかの URL は Web パネルで開く。
 * 画面は持たず、渡したらすぐ閉じる
 */
class ShareToVideoActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)
        if (!text.isNullOrBlank()) {
            val home = Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_VIDEO_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { startActivity(home) }
        }
        finish()
    }
}
