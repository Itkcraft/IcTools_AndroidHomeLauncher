package com.ictools.ichomelauncher.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * GPS の監視（[MotionMonitor]）とドライブ記録（[DriveRecorder]）を、アプリ全体で 1 つだけ持つ（v0.27.0〜）。
 * 画面（LauncherViewModel）と、裏でドライブを記録するサービス（DriveService）の両方から同じものを使う。
 * 画面が閉じられても、サービスが動いている間は記録が続く。
 */
class MotionHub private constructor(context: Context) {

    /** アプリが動いている間ずっと使うスコープ（画面の寿命とは別） */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val monitor = MotionMonitor(context)
    val recorder = DriveRecorder(scope, DriveRepository(context))

    init {
        // 保存分を読んでから、速度・位置の変化をドライブ記録に流し込む
        scope.launch {
            recorder.load()
            monitor.state.collect { recorder.onMotion(it) }
        }
    }

    companion object {
        @Volatile
        private var instance: MotionHub? = null

        /** アプリで 1 つの MotionHub を返す（初めてなら作る） */
        fun get(context: Context): MotionHub =
            instance ?: synchronized(this) {
                instance ?: MotionHub(context.applicationContext).also { instance = it }
            }
    }
}
