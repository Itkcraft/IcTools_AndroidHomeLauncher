package com.ictools.ichomelauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 車で自動プリセット（v0.20.0〜）の設定。
 * 決めた Bluetooth 機器（車）につながったらプリセットを呼び出し、切れたら元の配置に戻す。
 */
@Serializable
data class CarMode(
    val enabled: Boolean = false,      // 使うかどうか
    val deviceAddress: String = "",    // 車の Bluetooth アドレス（空なら未設定）
    val deviceName: String = "",       // 表示用の名前（選んだときの名前）
    val preset: String = "",           // つながったときに呼び出すプリセット名
    val restore: Boolean = true,       // 切れたら元の配置に戻す
    val rotateLandscape: Boolean = true // つながったら横に固定し、切れたら元の向きに戻す（v0.27.0〜）
)

/** 車モードの設定と「つながる前の配置」の保存 */
class CarModeRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val keyMode = stringPreferencesKey("car_mode")
    private val keySnapshot = stringPreferencesKey("car_snapshot")
    // つながる前の画面の向き（ScreenOrientation の id。v0.27.0〜）
    private val keyOrientation = stringPreferencesKey("car_orientation_before")

    suspend fun loadOrientationBefore(): String? = context.ihlDataStore.data.first()[keyOrientation]

    suspend fun saveOrientationBefore(id: String?) {
        context.ihlDataStore.edit { if (id == null) it.remove(keyOrientation) else it[keyOrientation] = id }
    }

    suspend fun load(): CarMode {
        val raw = context.ihlDataStore.data.first()[keyMode] ?: return CarMode()
        return runCatching { json.decodeFromString<CarMode>(raw) }.getOrDefault(CarMode())
    }

    suspend fun save(mode: CarMode) {
        context.ihlDataStore.edit { it[keyMode] = json.encodeToString(mode) }
    }

    /** つながる前の配置（無ければ null） */
    suspend fun loadSnapshot(): LayoutPreset? {
        val raw = context.ihlDataStore.data.first()[keySnapshot] ?: return null
        return runCatching { json.decodeFromString<LayoutPreset>(raw) }.getOrNull()
    }

    suspend fun saveSnapshot(snapshot: LayoutPreset?) {
        context.ihlDataStore.edit {
            if (snapshot == null) it.remove(keySnapshot) else it[keySnapshot] = json.encodeToString(snapshot)
        }
    }
}
