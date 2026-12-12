package com.ictools.ichomelauncher.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Web パネルに登録したサイト 1 件（v0.18.0〜） */
@Serializable
data class WebBookmark(
    val id: String,      // 登録した時刻から作る ID
    val name: String,    // 表示名（空なら URL のホスト名）
    val url: String      // 開く URL（http / https）
) {
    /** 一覧に出す名前 */
    val label: String get() = name.ifBlank { Uri.parse(url).host ?: url }
}

/** Web パネルの状態：登録したサイトと、最後に見ていたページ */
@Serializable
data class WebLibrary(
    val bookmarks: List<WebBookmark> = emptyList(),
    val lastUrl: String? = null,              // 最後に開いていたページ（次に開いたときに戻す）
    val allowedLocation: List<String> = emptyList() // 位置情報を渡すと決めたサイト（origin）
)

/** Web パネルの保存と、URL の読み取り */
class WebRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("web_library")

    suspend fun load(): WebLibrary {
        val raw = context.ihlDataStore.data.first()[key] ?: return WebLibrary()
        return runCatching { json.decodeFromString<WebLibrary>(raw) }.getOrDefault(WebLibrary())
    }

    suspend fun save(library: WebLibrary) {
        context.ihlDataStore.edit { it[key] = json.encodeToString(library) }
    }

    companion object {
        /** 登録できる数 */
        const val MAX_BOOKMARKS = 30

        private val URL_IN_TEXT = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
        private val LOOKS_LIKE_HOST = Regex("""^[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+(:\d+)?(/.*)?$""")

        /**
         * 入力や共有の文から開く URL を作る。
         * - 文の中に http(s):// があれば最初のものを使う
         * - 「example.com」のようにホスト名だけなら https:// を付ける
         * - それ以外（ただの言葉）は null
         */
        fun normalize(text: String): String? {
            val t = text.trim()
            if (t.isEmpty()) return null
            URL_IN_TEXT.find(t)?.let { return it.value.trimEnd('.', ',', ')', '」', '」') }
            if (!t.contains(' ') && LOOKS_LIKE_HOST.matches(t)) return "https://$t"
            return null
        }
    }
}
