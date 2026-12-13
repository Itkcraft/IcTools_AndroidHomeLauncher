package com.ictools.ichomelauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/**
 * パネル状態（位置・サイズ・開閉・重なり順）の保存と復元。縦画面と横画面で別々に保存する。
 * v0.25.0〜 ページごとにも分ける。1 ページ目は前と同じキーなので、今までの配置がそのまま 1 ページ目になる
 */
class PanelRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    // 縦画面は v0.5 以前と同じキー（既存の配置をそのまま縦画面の配置として使う）
    private val keyPortrait = stringPreferencesKey("panel_states")
    private val keyLandscape = stringPreferencesKey("panel_states_land")

    // ページの数と今のページ（v0.25.0〜）
    private val keyPageCount = intPreferencesKey("page_count")
    private val keyCurrentPage = intPreferencesKey("current_page")
    private val keyPageFavorites = stringPreferencesKey("page_favorites")

    /** ページ（0 始まり）と向きの保存キー。2 ページ目以降は末尾に _p番号 を付ける */
    private fun key(page: Int, landscape: Boolean) = when {
        page == 0 -> if (landscape) keyLandscape else keyPortrait
        landscape -> stringPreferencesKey("panel_states_land_p$page")
        else -> stringPreferencesKey("panel_states_p$page")
    }

    /** 保存済みのパネル状態を読み込む。未保存・読み込み失敗時は null（＝そのページ・向きでは初回扱い） */
    suspend fun load(page: Int, landscape: Boolean): List<PanelState>? {
        val raw = context.ihlDataStore.data.first()[key(page, landscape)] ?: return null
        return runCatching { json.decodeFromString<List<PanelState>>(raw) }.getOrNull()
    }

    /** パネル状態をまとめて保存する（null は消す） */
    suspend fun save(page: Int, landscape: Boolean, panels: List<PanelState>?) {
        context.ihlDataStore.edit {
            if (panels == null) it.remove(key(page, landscape)) else it[key(page, landscape)] = json.encodeToString(panels)
        }
    }

    /** ページの数と今のページ（保存が無ければ 1 ページ・1 ページ目） */
    suspend fun loadPages(): Pair<Int, Int> {
        val prefs = context.ihlDataStore.data.first()
        val count = (prefs[keyPageCount] ?: 1).coerceIn(1, MAX_PAGES)
        val current = (prefs[keyCurrentPage] ?: 0).coerceIn(0, count - 1)
        return count to current
    }

    suspend fun savePages(count: Int, current: Int) {
        context.ihlDataStore.edit {
            it[keyPageCount] = count
            it[keyCurrentPage] = current
        }
    }

    /** ページ専用のお気に入り（ページ番号 → AppEntry.key の並び） */
    suspend fun loadPageFavorites(): Map<Int, List<String>> {
        val raw = context.ihlDataStore.data.first()[keyPageFavorites] ?: return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, List<String>>>(raw).mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap()
        }.getOrDefault(emptyMap())
    }

    suspend fun savePageFavorites(map: Map<Int, List<String>>) {
        val raw = json.encodeToString(map.filterValues { it.isNotEmpty() }.mapKeys { it.key.toString() })
        context.ihlDataStore.edit { it[keyPageFavorites] = raw }
    }

    companion object {
        /** ページの上限 */
        const val MAX_PAGES = 9
    }
}
