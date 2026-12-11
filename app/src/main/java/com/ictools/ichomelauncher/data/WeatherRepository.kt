package com.ictools.ichomelauncher.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

/** 天気の種類（アイコンの描き分け用） */
enum class WeatherKind { CLEAR, PARTLY, CLOUDY, FOG, RAIN, SNOW, THUNDER }

/** 今の天気 */
data class WeatherNow(
    val tempC: Double,
    val feelsC: Double,
    val humidity: Int,
    val windKmh: Double,
    val code: Int,
    val isDay: Boolean
)

/** 1 時間ごとの予報 */
data class WeatherHour(val hour: String, val tempC: Double, val code: Int, val precipPercent: Int?)

/** 1 日の予報 */
data class WeatherDay(val maxC: Double, val minC: Double, val precipPercent: Int?, val code: Int)

/** 天気パネルに出すもの一式 */
data class WeatherData(
    val now: WeatherNow,
    val hours: List<WeatherHour>,   // 今の時間から 12 時間分
    val today: WeatherDay,
    val tomorrow: WeatherDay?,
    val place: String?,             // 地名（取れなければ null）
    val fetchedAt: Long             // 取得した時刻（ミリ秒）
)

/** 天気パネルの状態 */
data class WeatherState(
    val data: WeatherData? = null,
    val loading: Boolean = false,
    val error: String? = null       // 最後に失敗した理由（前のデータがあればそれも出し続ける）
)

/**
 * 天気（v0.14.0〜）。Open-Meteo（https://open-meteo.com/）の無料 API から取る。
 * API キーは不要。非商用の利用に限り無料で、データは CC BY 4.0（出典の表示が必要）。
 * 位置は端末の位置情報（おおよその位置で十分）を使う。
 * 天気パネルが表示されている間だけ [acquire] し、30 分ごとに取り直す。
 * 最後に取れた結果はキャッシュに保存して、次に開いたときすぐ出す。
 * 通信は Android 標準の HttpURLConnection、JSON は標準の org.json（追加ライブラリなし）。
 */
class WeatherRepository(context: Context, private val scope: CoroutineScope) {

    companion object {
        private const val REFRESH_MS = 30 * 60_000L
        private const val CACHE_NAME = "weather_v1.json"

        /** 天気コード（WMO）を日本語の名前に */
        fun label(code: Int): String = when (code) {
            0 -> "快晴"
            1 -> "晴れ"
            2 -> "晴れ時々曇り"
            3 -> "曇り"
            45, 48 -> "霧"
            51, 53, 55 -> "霧雨"
            56, 57 -> "着氷性の霧雨"
            61 -> "小雨"
            63 -> "雨"
            65 -> "強い雨"
            66, 67 -> "着氷性の雨"
            71 -> "小雪"
            73 -> "雪"
            75 -> "大雪"
            77 -> "霧雪"
            80, 81 -> "にわか雨"
            82 -> "激しいにわか雨"
            85, 86 -> "にわか雪"
            95 -> "雷雨"
            96, 99 -> "雷雨（ひょう）"
            else -> "--"
        }

        /** 天気コードをアイコンの種類に */
        fun kind(code: Int): WeatherKind = when (code) {
            0, 1 -> WeatherKind.CLEAR
            2 -> WeatherKind.PARTLY
            3 -> WeatherKind.CLOUDY
            45, 48 -> WeatherKind.FOG
            71, 73, 75, 77, 85, 86 -> WeatherKind.SNOW
            95, 96, 99 -> WeatherKind.THUNDER
            in 51..67, in 80..82 -> WeatherKind.RAIN
            else -> WeatherKind.CLOUDY
        }
    }

    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.cacheDir, CACHE_NAME)

    private val _state = MutableStateFlow(WeatherState(data = readCache()))
    val state: StateFlow<WeatherState> = _state.asStateFlow()

    private var users = 0
    private var loop: Job? = null

    /** パネルが表示されたら呼ぶ。古ければすぐ取り直し、その後 30 分ごとに取り直す */
    fun acquire() {
        users++
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (isActive) {
                val last = _state.value.data?.fetchedAt ?: 0L
                val wait = last + REFRESH_MS - System.currentTimeMillis()
                if (wait <= 0) refreshNow() else delay(minOf(wait, 60_000L))
            }
        }
    }

    /** パネルが隠れたら呼ぶ */
    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) {
            loop?.cancel()
            loop = null
        }
    }

    /** 今すぐ取り直す（パネルの「更新」） */
    fun refresh() {
        scope.launch { refreshNow() }
    }

    private suspend fun refreshNow() {
        if (_state.value.loading) return
        _state.value = _state.value.copy(loading = true)
        val result = runCatching { fetch() }
        _state.value = result.fold(
            onSuccess = { WeatherState(data = it, loading = false, error = null) },
            onFailure = { _state.value.copy(loading = false, error = it.message ?: it.javaClass.simpleName) }
        )
        // 失敗したときは、30 分待たずに 5 分後にもう一度試す
        if (result.isFailure) delay(5 * 60_000L)
    }

    private suspend fun fetch(): WeatherData = withContext(Dispatchers.IO) {
        if (!hasLocationPermission()) error("位置情報の権限がありません")
        val loc = location() ?: error("現在地を取得できません（位置情報が OFF かも）")
        val json = download(loc.latitude, loc.longitude)
        val place = placeName(loc.latitude, loc.longitude)
        val data = parse(json, place, System.currentTimeMillis())
        // 次に開いたときすぐ出せるよう保存する
        runCatching {
            cacheFile.writeText(
                JSONObject()
                    .put("json", json)
                    .put("place", place ?: "")
                    .put("fetchedAt", data.fetchedAt)
                    .toString()
            )
        }
        data
    }

    private fun hasLocationPermission(): Boolean =
        appContext.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** 最後に分かっている位置（1 時間以内）か、無ければ今の位置を 15 秒まで待って取る */
    @SuppressLint("MissingPermission")
    private suspend fun location(): Location? {
        val lm = appContext.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        val last = providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 60 * 60_000L) return last
        val provider = providers.firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) && it != LocationManager.PASSIVE_PROVIDER }
            ?: return last
        val current = withTimeoutOrNull(15_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                val cancel = CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                runCatching {
                    lm.getCurrentLocation(provider, cancel, appContext.mainExecutor) { cont.resume(it) }
                }.onFailure { cont.resume(null) }
            }
        }
        return current ?: last
    }

    private fun download(lat: Double, lon: Double): String {
        val url = URL(
            "https://api.open-meteo.com/v1/forecast" +
                "?latitude=%.3f&longitude=%.3f".format(Locale.US, lat, lon) +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m,is_day" +
                "&hourly=temperature_2m,precipitation_probability,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&timezone=auto&forecast_days=2"
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            val code = conn.responseCode
            if (code != 200) error("天気を取得できません（HTTP $code）")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** 地名（市区町村）。取れなければ null */
    @Suppress("DEPRECATION")
    private fun placeName(lat: Double, lon: Double): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        val a = Geocoder(appContext, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return null
        listOfNotNull(a.adminArea, a.locality ?: a.subAdminArea).distinct().joinToString(" ").ifEmpty { null }
    }.getOrNull()

    private fun readCache(): WeatherData? = runCatching {
        if (!cacheFile.exists()) return null
        val o = JSONObject(cacheFile.readText())
        parse(o.getString("json"), o.optString("place").ifEmpty { null }, o.getLong("fetchedAt"))
    }.getOrNull()

    /** Open-Meteo の応答を読む */
    private fun parse(json: String, place: String?, fetchedAt: Long): WeatherData {
        val root = JSONObject(json)
        val c = root.getJSONObject("current")
        val now = WeatherNow(
            tempC = c.getDouble("temperature_2m"),
            feelsC = c.optDouble("apparent_temperature", c.getDouble("temperature_2m")),
            humidity = c.optInt("relative_humidity_2m"),
            windKmh = c.optDouble("wind_speed_10m", 0.0),
            code = c.optInt("weather_code"),
            isDay = c.optInt("is_day", 1) == 1
        )
        // 今の時間（"2026-12-11T22:45" → "2026-12-11T22:00"）から 12 時間分
        val h = root.getJSONObject("hourly")
        val times = h.getJSONArray("time")
        val currentHour = c.getString("time").take(13) + ":00"
        var start = 0
        for (i in 0 until times.length()) {
            if (times.getString(i) >= currentHour) { start = i; break }
        }
        val temps = h.getJSONArray("temperature_2m")
        val codes = h.getJSONArray("weather_code")
        val precip = h.optJSONArray("precipitation_probability")
        val hours = (start until minOf(start + 12, times.length())).map { i ->
            WeatherHour(
                hour = times.getString(i).substring(11, 13),
                tempC = temps.getDouble(i),
                code = codes.optInt(i),
                precipPercent = precip?.let { if (it.isNull(i)) null else it.optInt(i) }
            )
        }
        val d = root.getJSONObject("daily")
        fun day(i: Int): WeatherDay? {
            val max = d.getJSONArray("temperature_2m_max")
            if (i >= max.length()) return null
            val p = d.optJSONArray("precipitation_probability_max")
            return WeatherDay(
                maxC = max.getDouble(i),
                minC = d.getJSONArray("temperature_2m_min").getDouble(i),
                precipPercent = p?.let { if (it.isNull(i)) null else it.optInt(i) },
                code = d.getJSONArray("weather_code").optInt(i)
            )
        }
        return WeatherData(now, hours, day(0) ?: error("予報がありません"), day(1), place, fetchedAt)
    }
}
