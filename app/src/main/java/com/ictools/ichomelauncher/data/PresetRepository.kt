package com.ictools.ichomelauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 画面プリセット（v0.18.0〜）：パネルの配置（位置・サイズ・開閉・重なり順・固定）に名前を付けて保存したもの。
 * 保存したときの向きと画面の大きさも残し、違う大きさで呼び出したときは比率で合わせる。
 */
@Serializable
data class LayoutPreset(
    val name: String,              // プリセット名（同じ名前で保存すると上書き）
    val landscape: Boolean,        // 保存したときの向き（横画面なら true）
    val screenWidthDp: Float,      // 保存したときの画面の幅（dp）
    val screenHeightDp: Float,     // 保存したときの画面の高さ（dp）
    val panels: List<PanelState>,  // パネルの状態（閉じているものも含む）。pages が空のときに今のページへ当てる
    val savedAt: Long = 0L,        // 保存した時刻（ミリ秒）
    // v0.27.0〜 その向きの全ページ分（1 ページ目から順。まだ配置を変えていないページは null）。
    // 空なら v0.26.0 までの 1 ページだけのプリセット
    val pages: List<List<PanelState>?> = emptyList()
)

/** 画面プリセットの保存と読み込み */
class PresetRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("layout_presets")

    suspend fun load(): List<LayoutPreset> {
        val raw = context.ihlDataStore.data.first()[key] ?: return emptyList()
        return runCatching { json.decodeFromString<List<LayoutPreset>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun save(presets: List<LayoutPreset>) {
        val raw = json.encodeToString(presets)
        context.ihlDataStore.edit { it[key] = raw }
    }

    companion object {
        /** 保存できる数 */
        const val MAX_PRESETS = 20

        /** 名前の最大文字数 */
        const val MAX_NAME = 24
    }
}
