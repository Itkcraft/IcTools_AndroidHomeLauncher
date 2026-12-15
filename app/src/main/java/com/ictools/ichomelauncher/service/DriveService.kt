package com.ictools.ichomelauncher.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.ictools.ichomelauncher.MainActivity
import com.ictools.ichomelauncher.R
import com.ictools.ichomelauncher.data.DriveRecord
import com.ictools.ichomelauncher.data.MotionHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 裏でもドライブ記録（v0.27.0〜）。
 * 走り出して記録が始まったら、通知を出して GPS を動かし続ける（フォアグラウンドサービス）。
 * 地図アプリを前に出しても、画面を消しても、別のページに移っても、距離とドライブ記録が続く。
 * ドライブが終わる（止まって 5 分たつ）か、通知の「記録を終える」で止まる。
 */
class DriveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private var holding = false   // GPS の監視を持っているか

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val hub = MotionHub.get(this)
        if (intent?.action == ACTION_STOP) {
            // 通知の「記録を終える」：今のドライブを保存して止める
            hub.recorder.finishNow()
            stopSelf()
            return START_NOT_STICKY
        }
        // 位置の許可が無いとフォアグラウンドサービスにできない
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return START_NOT_STICKY
        }
        val started = runCatching {
            startForeground(NOTIFICATION_ID, buildNotification(hub.recorder.current.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        }.isSuccess
        if (!started) {
            // 裏から始めようとしたなど、OS に断られたときは何もしない
            stopSelf()
            return START_NOT_STICKY
        }
        running = true
        if (!holding) {
            hub.monitor.acquire()
            holding = true
        }
        if (watcher == null) {
            watcher = scope.launch {
                var seenDrive = false
                hub.recorder.current.collect { cur ->
                    if (cur != null) {
                        seenDrive = true
                        // 走った距離と時間を通知に出す
                        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(cur))
                    } else if (seenDrive) {
                        // ドライブが終わったら止める
                        stopSelf()
                    }
                }
            }
        }
        // 走り出す前に呼ばれて、そのまま走らなかったときに備えて、しばらくしても始まらなければ止める
        scope.launch {
            kotlinx.coroutines.delay(START_TIMEOUT_MS)
            if (hub.recorder.current.value == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        watcher?.cancel()
        scope.cancel()
        if (holding) {
            MotionHub.get(this).monitor.release()
            holding = false
        }
        super.onDestroy()
    }

    /** 通知の中身（走行中なら距離と時間） */
    private fun buildNotification(cur: DriveRecord?): Notification {
        ensureChannel(this)
        val text = if (cur == null) {
            "走り出すと記録します"
        } else {
            val km = cur.meters / 1000.0
            val min = cur.movingMillis / 60_000L
            "%.1f km・%d 分".format(km, min)
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, DriveService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("IHL：ドライブを記録中")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "記録を終える", stop).build())
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "drive"
        private const val NOTIFICATION_ID = 2701
        private const val ACTION_STOP = "com.ictools.ichomelauncher.action.STOP_DRIVE"

        /** 呼ばれてから走り出すまで待つ長さ（ミリ秒） */
        private const val START_TIMEOUT_MS = 10 * 60_000L

        /** 動いているか（同じ呼び出しを何度もしないため） */
        @Volatile
        var running = false
            private set

        /** 通知のチャンネル（設定アプリに「ドライブ記録」として出る） */
        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "ドライブ記録", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "裏でドライブを記録している間に出す通知"
                    setShowBadge(false)
                }
            )
        }

        /**
         * 裏での記録を始める（IHL が前にある間に呼ぶこと。裏からは OS が許さない）。
         * 動いていれば何もしない。始められたら true
         */
        fun start(context: Context): Boolean {
            if (running) return true
            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return false
            return runCatching {
                context.startForegroundService(Intent(context, DriveService::class.java))
                true
            }.getOrDefault(false)
        }

        /** 裏での記録を止める（設定で OFF にしたとき） */
        fun stop(context: Context) {
            if (!running) return
            context.stopService(Intent(context, DriveService::class.java))
        }
    }
}
