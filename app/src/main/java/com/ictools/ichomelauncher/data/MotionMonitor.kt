package com.ictools.ichomelauncher.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** 方位をどこから取ったか */
/** 軌跡の 1 点（v0.14.0〜） */
data class TrackPoint(val lat: Double, val lon: Double)

/** スマホの置き方（磁気センサーで方位を出すときの基準の軸を決める） */
enum class PhoneMount(val id: String, val label: String) {
    AUTO("auto", "自動（傾きから判断）"),
    UPRIGHT("upright", "立てて置く（スタンド・ホルダー）"),
    FLAT("flat", "寝かせて置く（机・ダッシュボード）");

    companion object {
        fun fromId(id: String?): PhoneMount = entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class HeadingSource(val label: String) {
    NONE("--"),
    MAG("MAG"),  // 端末の磁気センサー（止まっていても使える）
    GPS("GPS")   // GPS の進行方向（動いているときだけ。磁気の乱れに強い）
}

/** 位置・速度・方位のまとめ（コンパス・速度メーターパネル用） */
data class MotionState(
    val hasFix: Boolean = false,          // 新しい GPS の位置が取れているか（5 秒以内）
    val speedKmh: Float = 0f,             // 今の速度（km/h）
    val maxKmh: Float = 0f,               // 最高速度（表示を開いてから。リセット可）
    val tripMeters: Double = 0.0,         // 走った距離（m）
    val movingMillis: Long = 0L,          // 動いていた時間（ミリ秒）
    val heading: Float? = null,           // 表示に使う方位（真北基準・度）
    val headingSource: HeadingSource = HeadingSource.NONE,
    val magHeading: Float? = null,        // 磁気センサーの方位（真北に補正済み・度）
    val gpsBearing: Float? = null,        // GPS の進行方向（度。動いているときだけ）
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeM: Double? = null,        // 高度（m）
    val accuracyM: Float? = null,         // 水平精度（m）
    val satsUsed: Int = 0,                // 測位に使っている衛星の数
    val satsVisible: Int = 0,             // 見えている衛星の数
    val sensorAccuracyLow: Boolean = false, // 磁気センサーの精度が低い（8 の字に振ると直る）
    val estimating: Boolean = false       // GPS が切れていて、距離・時間を最後の速度で見積もっている（v0.23.0〜）
) {
    /** 平均速度（動いていた時間だけで割る。km/h） */
    val avgKmh: Float
        get() = if (movingMillis <= 0L) 0f else (tripMeters / (movingMillis / 1000.0) * 3.6).toFloat()
}

/**
 * GPS（位置・速度・進行方向）と磁気センサー（端末の向き）を監視する。
 * コンパス・速度メーターのパネルが表示されている間だけ [acquire] し、隠れたら [release] する（電池の節約）。
 * 両方のパネルで共有するため、使っている数を数えて 0 になったら止める。
 * Android 標準の LocationManager と SensorManager だけを使う（追加ライブラリなし）。
 */
class MotionMonitor(context: Context) {

    companion object {
        /** これ以上の速度なら「動いている」として距離・時間を数える（km/h） */
        private const val MOVING_KMH = 2f

        /** これ以上の速度なら GPS の進行方向を方位に使う（km/h） */
        private const val GPS_HEADING_KMH = 8f

        /** 距離を数えるときに許す位置の誤差（m） */
        private const val TRIP_ACCURACY_M = 30f

        /** 軌跡の点の間隔（m）と、持っておく点の数の上限 */
        private const val TRACK_STEP_M = 10f
        private const val TRACK_MAX_POINTS = 4000

        /** これより古い位置は「測位なし」として扱う（ミリ秒） */
        private const val FIX_TIMEOUT_MS = 5000L

        // ---- GPS が切れたとき（トンネルなど）の見積もり（v0.23.0〜） ----

        /** 切れている間、最後の速度で見積もり続ける長さの上限（ミリ秒）。これを過ぎたら止まったとみなして足さない */
        private const val OUTAGE_MAX_MS = 10 * 60_000L

        /** 戻ったときの直線距離に対する、道なりの距離の上限の倍率（見積もりがこれより長ければここまで縮める） */
        private const val ROAD_FACTOR = 1.4

        /** 戻ったときの直線距離がこれ未満なら、止まっていたとみなして足さない（m。位置のふらつき分） */
        private const val GAP_MIN_M = 30.0

        /** 戻ったときの直線距離÷時間がこれを超えるなら、位置が飛んだとみなして直線距離は使わない（km/h） */
        private const val MAX_PLAUSIBLE_KMH = 250.0
    }

    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(LocationManager::class.java)
    private val sensorManager = appContext.getSystemService(SensorManager::class.java)
    private val displayManager = appContext.getSystemService(DisplayManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(MotionState())

    /** 最新の状態 */
    val state: StateFlow<MotionState> = _state.asStateFlow()

    private var users = 0
    private var listening = false

    // 距離計算用の前回の位置と時刻
    private var lastLocation: Location? = null
    private var lastFixElapsed = 0L

    // GPS が切れている間の見積もり（v0.23.0〜）
    private var lastSpeedMs = 0f          // 最後に受け取った速度（m/s、精度のよい位置のとき）
    private var outageActive = false      // 動いている最中に切れて、見積もり中
    private var outageTick = 0L           // 見積もりを最後に進めた時刻（elapsedRealtime）
    private var outageMeters = 0.0        // 切れている間に見積もりで足した距離（m）
    private var outageMillis = 0L         // 切れている間に足した時間（ミリ秒）

    // 磁気方位の平滑化（角度は 359→0 で飛ぶので sin/cos で平均する）
    private var smoothSin = 0f
    private var smoothCos = 0f
    private var hasSmooth = false
    private var declination = 0f

    // ---- 軌跡（v0.14.0〜）：動いている間、一定の距離ごとに位置を記録（監視中のみ・保存しない） ----
    private val _track = MutableStateFlow<List<TrackPoint>>(emptyList())
    val track: StateFlow<List<TrackPoint>> = _track.asStateFlow()
    private var lastTrackLocation: Location? = null

    /** スマホの置き方（設定から渡す） */
    @Volatile
    var mount: PhoneMount = PhoneMount.AUTO

    // ---- 監視の開始・終了 ----

    /** パネルが表示されたときに呼ぶ */
    fun acquire() {
        users++
        if (users == 1) startListening()
    }

    /** パネルが隠れたときに呼ぶ */
    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) stopListening()
    }

    /** 最高速度・距離・時間を 0 に戻す */
    fun resetTrip() {
        endOutage()
        _state.value = _state.value.copy(maxKmh = 0f, tripMeters = 0.0, movingMillis = 0L, estimating = false)
        lastLocation = null
        _track.value = emptyList()
        lastTrackLocation = null
    }

    /** 権限が後から許可されたときに監視をやり直す */
    fun restart() {
        if (users > 0) {
            stopListening()
            startListening()
        }
    }

    private fun hasLocationPermission(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // 位置情報の権限は hasLocationPermission() で確認してから使う
    @SuppressLint("MissingPermission")
    private fun startListening() {
        if (listening) return
        listening = true
        // 磁気センサー：回転ベクトル（無い端末は地磁気回転ベクトル）
        val rotation = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        if (rotation != null) {
            sensorManager?.registerListener(sensorListener, rotation, SensorManager.SENSOR_DELAY_UI, mainHandler)
        }
        // GPS：1 秒ごとに位置を受け取る
        if (hasLocationPermission() && locationManager != null) {
            runCatching {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, Looper.getMainLooper())
                locationManager.registerGnssStatusCallback(appContext.mainExecutor, gnssCallback)
                // 最初の表示用に、直前の位置があれば使う（速度は数えない）
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { updateDeclination(it) }
            }
        }
        // 位置の更新が止まったら「測位なし」にする
        mainHandler.postDelayed(staleCheck, 1000L)
    }

    private fun stopListening() {
        if (!listening) return
        listening = false
        sensorManager?.unregisterListener(sensorListener)
        runCatching {
            locationManager?.removeUpdates(locationListener)
            locationManager?.unregisterGnssStatusCallback(gnssCallback)
        }
        mainHandler.removeCallbacks(staleCheck)
        // 次に開いたときに、離れていた間の距離を一気に足さないようにする
        lastLocation = null
        endOutage()
        _state.value = _state.value.copy(hasFix = false, speedKmh = 0f, estimating = false)
    }

    // ---- GPS ----

    private val locationListener = LocationListener { location -> onLocation(location) }

    private fun onLocation(loc: Location) {
        val now = SystemClock.elapsedRealtime()
        val prev = lastLocation
        updateDeclination(loc)

        // 速度：GPS が出す値を優先。無ければ前回の位置からの距離÷時間
        val speedMs = when {
            loc.hasSpeed() -> loc.speed
            prev != null -> {
                val dt = (loc.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1e9f
                if (dt > 0f) prev.distanceTo(loc) / dt else 0f
            }
            else -> 0f
        }
        val kmh = (speedMs * 3.6f).coerceAtLeast(0f)
        val moving = kmh >= MOVING_KMH

        // 距離・動いていた時間（精度が悪い位置や止まっている間のふらつきは数えない）
        var trip = _state.value.tripMeters
        var movingMs = _state.value.movingMillis
        // GPS が切れていた（前の位置から FIX_TIMEOUT_MS より空いた）あとの、最初の精度のよい位置（v0.23.0〜）。
        // 見積もりで足していた分をいったん引き、実際の位置で直した距離と時間に置き換える。
        // 以前は区間の時間を 10 秒で打ち切り、距離も「戻った最初の位置で動いていたとき」しか足さなかったため、
        // トンネルなどで切れると時間と距離が止まっていた
        var bridged = false
        val gapMs = if (prev != null) (loc.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1_000_000L else 0L
        if (prev != null && gapMs > FIX_TIMEOUT_MS && loc.accuracy <= TRIP_ACCURACY_M) {
            val straight = prev.distanceTo(loc).toDouble()
            val plausible = straight / (gapMs / 1000.0) * 3.6 <= MAX_PLAUSIBLE_KMH
            val gapMeters = when {
                !plausible -> outageMeters                                   // 位置が飛んだ：見積もりのまま
                outageMeters > 0.0 -> outageMeters.coerceIn(straight, straight * ROAD_FACTOR) // 直線〜道なりの範囲に収める
                straight >= GAP_MIN_M -> straight                            // 止まっている間に切れて、動いて戻った
                else -> 0.0                                                  // 止まっていた
            }
            val gapTime = if (gapMeters > 0.0) gapMs.coerceAtMost(OUTAGE_MAX_MS) else 0L
            trip = (trip - outageMeters).coerceAtLeast(0.0) + gapMeters
            movingMs = (movingMs - outageMillis).coerceAtLeast(0L) + gapTime
            bridged = true
        }
        if (loc.accuracy <= TRIP_ACCURACY_M) endOutage()
        if (!bridged && prev != null && moving && loc.accuracy <= TRIP_ACCURACY_M) {
            trip += prev.distanceTo(loc).toDouble()
            movingMs += ((loc.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1_000_000L).coerceIn(0L, 10_000L)
        }
        if (loc.accuracy <= TRIP_ACCURACY_M || prev == null) {
            lastLocation = loc
            lastSpeedMs = speedMs
        }
        // 軌跡：精度のよい位置を、前の点から TRACK_STEP_M 以上離れたら足す（止まっている間のふらつきは足さない）
        if (loc.accuracy <= TRIP_ACCURACY_M && (moving || lastTrackLocation == null)) {
            val lt = lastTrackLocation
            if (lt == null || lt.distanceTo(loc) >= TRACK_STEP_M) {
                var points = _track.value + TrackPoint(loc.latitude, loc.longitude)
                // 多くなりすぎたら 1 つおきに間引く（全体の形は保つ）
                if (points.size > TRACK_MAX_POINTS) points = points.filterIndexed { i, _ -> i % 2 == 0 || i == points.lastIndex }
                _track.value = points
                lastTrackLocation = loc
            }
        }
        lastFixElapsed = now

        val bearing = if (loc.hasBearing() && kmh >= GPS_HEADING_KMH) loc.bearing else null
        val s = _state.value
        _state.value = s.copy(
            hasFix = true,
            speedKmh = kmh,
            maxKmh = if (loc.accuracy <= TRIP_ACCURACY_M) maxOf(s.maxKmh, kmh) else s.maxKmh,
            tripMeters = trip,
            movingMillis = movingMs,
            estimating = outageActive,
            gpsBearing = bearing,
            latitude = loc.latitude,
            longitude = loc.longitude,
            altitudeM = if (loc.hasAltitude()) loc.altitude else null,
            accuracyM = if (loc.hasAccuracy()) loc.accuracy else null
        ).withHeading()
    }

    /** 磁北→真北の補正値（偏角）を今の場所で計算する。日本ではおよそ西に 7〜9° */
    private fun updateDeclination(loc: Location) {
        declination = GeomagneticField(
            loc.latitude.toFloat(), loc.longitude.toFloat(), loc.altitude.toFloat(), System.currentTimeMillis()
        ).declination
    }

    private val gnssCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            var used = 0
            for (i in 0 until status.satelliteCount) if (status.usedInFix(i)) used++
            _state.value = _state.value.copy(satsUsed = used, satsVisible = status.satelliteCount)
        }
    }

    private val staleCheck = object : Runnable {
        override fun run() {
            if (!listening) return
            val s = _state.value
            val now = SystemClock.elapsedRealtime()
            if (s.hasFix && now - lastFixElapsed > FIX_TIMEOUT_MS) {
                // 切れた：動いている最中なら、最後の位置の時刻から見積もりを始める（v0.23.0〜）
                // （精度の悪い位置をはさんで切れ直したときは、それまでの見積もりを引き継ぐ）
                if (outageActive) {
                    outageTick = maxOf(outageTick, lastFixElapsed)
                } else if (lastLocation != null && lastSpeedMs * 3.6f >= MOVING_KMH) {
                    outageActive = true
                    outageTick = lastFixElapsed
                    outageMeters = 0.0
                    outageMillis = 0L
                }
                _state.value = s.copy(hasFix = false, speedKmh = 0f, gpsBearing = null, estimating = outageActive).withHeading()
            }
            // 見積もり中：最後の速度で距離と時間を進める（上限を過ぎたら止まったとみなして足さない）
            if (outageActive && !_state.value.hasFix) {
                val end = minOf(now, lastFixElapsed + OUTAGE_MAX_MS)
                val dt = (end - outageTick).coerceAtLeast(0L)
                if (dt > 0L) {
                    val add = lastSpeedMs * dt / 1000.0
                    outageMeters += add
                    outageMillis += dt
                    outageTick = end
                    val cur = _state.value
                    _state.value = cur.copy(tripMeters = cur.tripMeters + add, movingMillis = cur.movingMillis + dt)
                }
            }
            mainHandler.postDelayed(this, 1000L)
        }
    }

    /** 見積もりを終える（足した分は状態に残す。戻ったときの直しは onLocation で行う） */
    private fun endOutage() {
        outageActive = false
        outageMeters = 0.0
        outageMillis = 0L
    }

    // ---- 磁気センサー ----

    private val rotationMatrix = FloatArray(9)

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            val raw = headingFromMatrix(rotationMatrix) ?: return
            val trueHeading = norm360(raw + declination)
            // ローパスで針のぶれを抑える
            val rad = Math.toRadians(trueHeading.toDouble())
            if (!hasSmooth) {
                smoothSin = sin(rad).toFloat(); smoothCos = cos(rad).toFloat(); hasSmooth = true
            } else {
                smoothSin += (sin(rad).toFloat() - smoothSin) * 0.15f
                smoothCos += (cos(rad).toFloat() - smoothCos) * 0.15f
            }
            val smoothed = norm360(Math.toDegrees(atan2(smoothSin.toDouble(), smoothCos.toDouble())).toFloat())
            _state.value = _state.value.copy(magHeading = smoothed).withHeading()
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
            _state.value = _state.value.copy(sensorAccuracyLow = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW)
        }
    }

    /**
     * 回転行列から「スマホの前（運転なら進行方向）」の方位（磁北基準・度）を求める。
     * - 寝かせているとき：画面の「上」が指す向き（画面の回転＝縦・横を考慮）
     * - 立てているとき（車のスタンド等）：端末の背面（カメラ側）が向いている向き。縦でも横でも同じ
     * 自動のときは傾きに応じて 2 つをなめらかに混ぜる（切り替わりで針が飛ばないように。v0.14.0〜）。
     */
    private fun headingFromMatrix(r: FloatArray): Float? {
        // 画面の法線（端末の Z 軸）の上向き成分（1 なら真上＝水平に置いている、0 なら真っすぐ立てている）
        val flatness = r[8].coerceIn(-1f, 1f)
        // 画面の「上」にあたる端末の軸（今の画面の回転で変わる）
        val (ux, uy) = when (displayRotation()) {
            Surface.ROTATION_90 -> -1f to 0f
            Surface.ROTATION_180 -> 0f to -1f
            Surface.ROTATION_270 -> 1f to 0f
            else -> 0f to 1f
        }
        // 「寝かせ」の重み（0＝立てている〜1＝寝かせている）
        val w = when (mount) {
            PhoneMount.UPRIGHT -> 0f
            PhoneMount.FLAT -> 1f
            // 画面が上を向く度合いが 0.35〜0.75 の間でなめらかに切り替える
            PhoneMount.AUTO -> smoothstep(0.35f, 0.75f, abs(flatness))
        }
        // 背面（-Z）は立てたスタンドが少し前に傾いていても前を向くので、符号は固定
        val vx = ux * w
        val vy = uy * w
        val vz = -(1f - w)
        // 端末の座標 → 世界の座標（東・北）
        val east = r[0] * vx + r[1] * vy + r[2] * vz
        val north = r[3] * vx + r[4] * vy + r[5] * vz
        if (sqrt(east * east + north * north) < 0.1f) return null
        return norm360(Math.toDegrees(atan2(east.toDouble(), north.toDouble())).toFloat())
    }

    private fun smoothstep(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun displayRotation(): Int =
        runCatching { displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation }.getOrNull() ?: Surface.ROTATION_0

    /** 表示に使う方位を選ぶ：ある程度の速さで動いているなら GPS の進行方向、それ以外は磁気センサー */
    private fun MotionState.withHeading(): MotionState = when {
        gpsBearing != null -> copy(heading = gpsBearing, headingSource = HeadingSource.GPS)
        magHeading != null -> copy(heading = magHeading, headingSource = HeadingSource.MAG)
        else -> copy(heading = null, headingSource = HeadingSource.NONE)
    }

    private fun norm360(deg: Float): Float = ((deg % 360f) + 360f) % 360f
}
