package com.ictools.ichomelauncher.data

import android.content.Context
import android.location.Location
import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

/** ドライブ記録の 1 点（緯度・経度） */
@Serializable
data class DrivePoint(val lat: Double, val lon: Double)

/**
 * ドライブ記録 1 回分（v0.20.0〜）。
 * 走り出し（[DriveRecorder.START_KMH] 以上）から、止まって [DriveRecorder.END_IDLE_MS] たつまでを 1 回とする。
 */
@Serializable
data class DriveRecord(
    val id: String,
    val startAt: Long,              // 走り出した時刻（ミリ秒）
    val endAt: Long,                // 最後に動いていた時刻（ミリ秒）
    val meters: Double,             // 走った距離（m）
    val movingMillis: Long,         // 動いていた時間（ミリ秒）
    val maxKmh: Float,              // 最高速度
    val points: List<DrivePoint> = emptyList()  // 走った道（間引いたもの）
) {
    /** 平均速度（動いていた時間で割る。km/h） */
    val avgKmh: Float
        get() = if (movingMillis <= 0L) 0f else (meters / (movingMillis / 1000.0) * 3.6).toFloat()
}

/** ドライブ記録の保存 */
class DriveRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val keyLog = stringPreferencesKey("drive_log")
    private val keyCurrent = stringPreferencesKey("drive_current")

    suspend fun loadLog(): List<DriveRecord> {
        val raw = context.ihlDataStore.data.first()[keyLog] ?: return emptyList()
        return runCatching { json.decodeFromString<List<DriveRecord>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveLog(list: List<DriveRecord>) {
        val raw = json.encodeToString(list)
        context.ihlDataStore.edit { it[keyLog] = raw }
    }

    /** 走行中の記録（アプリが止められても続きから数えられるように残す） */
    suspend fun loadCurrent(): DriveRecord? {
        val raw = context.ihlDataStore.data.first()[keyCurrent] ?: return null
        return runCatching { json.decodeFromString<DriveRecord>(raw) }.getOrNull()
    }

    suspend fun saveCurrent(record: DriveRecord?) {
        context.ihlDataStore.edit {
            if (record == null) it.remove(keyCurrent) else it[keyCurrent] = json.encodeToString(record)
        }
    }
}

/**
 * GPS の状態（[MotionState]）からドライブを自動で記録する（v0.20.0〜）。
 * GPS は速度メーター・コンパス・軌跡などのパネルが表示されている間だけ動くので、記録もその間だけ。
 * 止まって [END_IDLE_MS] たつか、GPS が止まって同じだけたつと 1 回分として保存する。
 */
class DriveRecorder(
    private val scope: CoroutineScope,
    private val repo: DriveRepository
) {
    private val _log = MutableStateFlow<List<DriveRecord>>(emptyList())

    /** 保存したドライブ（新しい順） */
    val log: StateFlow<List<DriveRecord>> = _log.asStateFlow()

    private val _current = MutableStateFlow<DriveRecord?>(null)

    /** 走行中のドライブ（無ければ null） */
    val current: StateFlow<DriveRecord?> = _current.asStateFlow()

    // MotionState の距離・時間は「表示を開いてから」の値なので、前回との差を足していく
    private var lastTrip: Double? = null
    private var lastMoving: Long? = null
    private var lastMovingWall = 0L         // 最後に動いていた時刻（壁時計）
    private var lastSavedElapsed = 0L
    private var ticker: Job? = null

    /** 起動時に読み込む。前に走行中のまま終わっていた記録は、時間がたっていれば保存する */
    suspend fun load() {
        _log.value = repo.loadLog()
        val cur = repo.loadCurrent() ?: return
        if (System.currentTimeMillis() - cur.endAt > END_IDLE_MS) {
            finish(cur)
        } else {
            _current.value = cur
            lastMovingWall = cur.endAt
            startTicker()
        }
    }

    /** GPS の状態が変わるたびに呼ぶ */
    fun onMotion(s: MotionState) {
        // 距離・時間の差。リセットで 0 に戻ったときは差を 0 にして数え直す。
        // GPS が切れたあとの直し（v0.23.0〜）で少し減ることがあるので、0 以外への減りは差としてそのまま使う
        val dTrip = lastTrip?.let { if (s.tripMeters == 0.0) 0.0 else s.tripMeters - it } ?: 0.0
        val dMoving = lastMoving?.let { if (s.movingMillis == 0L) 0L else s.movingMillis - it } ?: 0L
        lastTrip = s.tripMeters
        lastMoving = s.movingMillis
        if (!s.hasFix) {
            // GPS が切れている間の見積もり分も、走行中の記録に足す
            // 見積もり中は走り続けているとみなし、長いトンネルで記録が終わらないようにする
            val c = _current.value
            if (c != null && (dTrip != 0.0 || dMoving != 0L || s.estimating)) {
                val now = System.currentTimeMillis()
                if (s.estimating) lastMovingWall = now
                _current.value = c.copy(
                    endAt = if (s.estimating) now else c.endAt,
                    meters = (c.meters + dTrip).coerceAtLeast(0.0),
                    movingMillis = (c.movingMillis + dMoving).coerceAtLeast(0L)
                )
            }
            return
        }
        val now = System.currentTimeMillis()
        val goodFix = (s.accuracyM ?: Float.MAX_VALUE) <= GOOD_ACCURACY_M
        var cur = _current.value
        if (cur == null) {
            // 走り出し
            if (s.speedKmh < START_KMH || !goodFix) return
            cur = DriveRecord(UUID.randomUUID().toString().take(8), now, now, 0.0, 0L, 0f)
            startTicker()
        }
        val moving = s.speedKmh >= MOVING_KMH
        if (moving) lastMovingWall = now
        var points = cur.points
        val lat = s.latitude
        val lon = s.longitude
        if (moving && goodFix && lat != null && lon != null) {
            val last = points.lastOrNull()
            if (last == null || distance(last, lat, lon) >= POINT_STEP_M) {
                points = points + DrivePoint(lat, lon)
                // 多くなりすぎたら 1 つおきに間引く（形は保つ）
                if (points.size > MAX_POINTS) points = points.filterIndexed { i, _ -> i % 2 == 0 || i == points.lastIndex }
            }
        }
        cur = cur.copy(
            endAt = if (moving) now else cur.endAt,
            meters = (cur.meters + dTrip).coerceAtLeast(0.0),
            movingMillis = (cur.movingMillis + dMoving).coerceAtLeast(0L),
            maxKmh = if (goodFix) maxOf(cur.maxKmh, s.speedKmh) else cur.maxKmh,
            points = points
        )
        _current.value = cur
        // 1 分ごとに途中の記録を残す
        val e = SystemClock.elapsedRealtime()
        if (e - lastSavedElapsed >= 60_000L) {
            lastSavedElapsed = e
            scope.launch { repo.saveCurrent(cur) }
        }
    }

    /** 走行中のドライブを今すぐ終える */
    fun finishNow() {
        _current.value?.let { finish(it) }
    }

    fun delete(id: String) {
        _log.value = _log.value.filterNot { it.id == id }
        scope.launch { repo.saveLog(_log.value) }
    }

    fun clear() {
        _log.value = emptyList()
        scope.launch { repo.saveLog(emptyList()) }
    }

    /** 止まったまま時間がたったら終える（GPS が止まって状態が来なくなった場合も） */
    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                delay(30_000L)
                val cur = _current.value ?: break
                if (System.currentTimeMillis() - maxOf(lastMovingWall, cur.endAt) > END_IDLE_MS) {
                    finish(cur)
                    break
                }
            }
        }
    }

    private fun finish(cur: DriveRecord) {
        _current.value = null
        ticker?.cancel()
        ticker = null
        // 短すぎるもの（歩いた・GPS のふらつき）は残さない
        if (cur.meters >= MIN_METERS) {
            _log.value = (listOf(cur) + _log.value.filterNot { it.id == cur.id }).take(MAX_RECORDS)
        }
        val list = _log.value
        scope.launch {
            repo.saveLog(list)
            repo.saveCurrent(null)
        }
    }

    private fun distance(p: DrivePoint, lat: Double, lon: Double): Float {
        val out = FloatArray(1)
        Location.distanceBetween(p.lat, p.lon, lat, lon, out)
        return out[0]
    }

    companion object {
        /** この速さ（km/h）を超えたら走り出しとみなす */
        const val START_KMH = 10f

        /** この速さ（km/h）以上なら動いている */
        const val MOVING_KMH = 3f

        /** 止まってこれだけたったら 1 回分を終える（ミリ秒） */
        const val END_IDLE_MS = 5 * 60_000L

        /** これより短い記録は残さない（m） */
        const val MIN_METERS = 300.0

        /** 残す記録の数 */
        const val MAX_RECORDS = 50

        /** 道を記録する間隔（m） */
        const val POINT_STEP_M = 40f

        /** 1 回分の道の点の数の上限 */
        const val MAX_POINTS = 400

        /** これより悪い精度（m）の位置は道・最高速度に使わない */
        const val GOOD_ACCURACY_M = 30f
    }
}
