package com.ictools.ichomelauncher.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 動画パネルで流す YouTube の動画（v0.17.0〜） */
@Serializable
data class VideoRef(
    val id: String,          // 動画 ID（11 文字）
    val startSec: Int = 0    // 再生を始める位置（秒）
) {
    /** YouTube の動画ページの URL（「YouTube で開く」用） */
    val watchUrl: String
        get() = "https://www.youtube.com/watch?v=$id" + if (startSec > 0) "&t=${startSec}s" else ""
}

/** 最近流した動画 1 件 */
@Serializable
data class RecentVideo(
    val ref: VideoRef,
    val title: String = "",  // 分からなければ空（ID を表示する）
    val time: Long = 0L
)

/**
 * 動画パネルの保存（最後の動画・最近の動画）と、YouTube の URL の読み取り（v0.17.0〜）。
 * タイトルは YouTube の oEmbed（キー不要の公開エンドポイント）で取る。通信は標準の HttpURLConnection、JSON は org.json
 */
class VideoRepository(private val context: Context) {

    companion object {
        const val MAX_RECENT = 10
        private val ID_PATTERN = Regex("^[A-Za-z0-9_-]{11}$")

        /**
         * 共有された文字列や URL から YouTube の動画を取り出す。読めなければ null。
         * 対応：youtu.be/ID、youtube.com/watch?v=ID、/shorts/ID、/live/ID、/embed/ID、m.・music. のドメイン、ID だけ。
         * 共有の文字列に説明文が付いていても、中の最初の URL を探す
         */
        fun parse(text: String): VideoRef? {
            val trimmed = text.trim()
            if (ID_PATTERN.matches(trimmed)) return VideoRef(trimmed)
            val urlText = Regex("https?://\\S+").find(trimmed)?.value
                ?: if (trimmed.contains("youtu")) "https://$trimmed" else return null
            val uri = runCatching { Uri.parse(urlText) }.getOrNull() ?: return null
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.") ?: return null
            val segments = uri.pathSegments
            val id = when (host) {
                "youtu.be" -> segments.firstOrNull()
                "youtube.com", "youtube-nocookie.com" -> when (segments.firstOrNull()) {
                    "watch" -> uri.getQueryParameter("v")
                    "shorts", "live", "embed", "v" -> segments.getOrNull(1)
                    else -> uri.getQueryParameter("v")
                }
                else -> null
            } ?: return null
            if (!ID_PATTERN.matches(id)) return null
            return VideoRef(id, parseStart(uri.getQueryParameter("t") ?: uri.getQueryParameter("start")))
        }

        /** t=90、t=90s、t=1m30s、t=1h2m3s を秒にする */
        private fun parseStart(raw: String?): Int {
            if (raw.isNullOrBlank()) return 0
            raw.toIntOrNull()?.let { return it.coerceAtLeast(0) }
            var total = 0
            Regex("(\\d+)([hms])").findAll(raw.lowercase()).forEach { m ->
                val n = m.groupValues[1].toIntOrNull() ?: 0
                total += when (m.groupValues[2]) {
                    "h" -> n * 3600
                    "m" -> n * 60
                    else -> n
                }
            }
            return total
        }
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val keyRecent = stringPreferencesKey("video_recent")

    /** 最近の動画（新しい順。先頭が最後に流した動画） */
    suspend fun loadRecent(): List<RecentVideo> {
        val raw = context.ihlDataStore.data.first()[keyRecent] ?: return emptyList()
        return runCatching { json.decodeFromString<List<RecentVideo>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveRecent(list: List<RecentVideo>) {
        val raw = json.encodeToString(list.take(MAX_RECENT))
        context.ihlDataStore.edit { it[keyRecent] = raw }
    }

    /** 動画のタイトルを取る（取れなければ null） */
    suspend fun fetchTitle(ref: VideoRef): String? = withContext(Dispatchers.IO) {
        runCatching {
            val target = URLEncoder.encode("https://www.youtube.com/watch?v=${ref.id}", "UTF-8")
            val conn = URL("https://www.youtube.com/oembed?format=json&url=$target").openConnection() as HttpURLConnection
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            try {
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(body).optString("title").takeIf { it.isNotBlank() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
