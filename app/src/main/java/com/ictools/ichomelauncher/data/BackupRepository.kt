package com.ictools.ichomelauncher.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.ictools.ichomelauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put

/**
 * 設定の書き出し・読み込み（v0.20.0〜）。
 * IHL の設定（DataStore の中身すべて：パネル配置・プリセット・見た目・メモ・お気に入り・種類・隠したアプリ・Web の登録など）を
 * 1 つの JSON ファイルにして保存し、別の端末や入れ直したあとに戻せるようにする。
 *
 * ウィジェット（端末ごとに番号が違う）は書き出さず、読み込んでも今のものを残す。
 */
class BackupRepository(private val context: Context) {

    private val json = Json { prettyPrint = true }

    /** 書き出した内容の説明（件数） */
    data class Result(val ok: Boolean, val message: String)

    /** [uri] に JSON で書き出す */
    suspend fun export(uri: Uri): Result = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = context.ihlDataStore.data.first().asMap()
            val items = buildJsonObject {
                prefs.forEach { (key, value) ->
                    if (key.name in DEVICE_ONLY_KEYS) return@forEach
                    // 型ごとに { "t": 型, "v": 値 } で残す（読み込むときに同じ型で戻すため）
                    val entry = when (value) {
                        is Boolean -> typed("b", JsonPrimitive(value))
                        is Int -> typed("i", JsonPrimitive(value))
                        is Long -> typed("l", JsonPrimitive(value))
                        is Float -> typed("f", JsonPrimitive(value))
                        is Double -> typed("d", JsonPrimitive(value))
                        is String -> typed("s", JsonPrimitive(value))
                        is Set<*> -> typed("ss", JsonArray(value.map { JsonPrimitive(it.toString()) }))
                        else -> null
                    }
                    if (entry != null) put(key.name, entry)
                }
            }
            val root = buildJsonObject {
                put("app", APP_ID)
                put("format", FORMAT)
                put("version", BuildConfig.VERSION_NAME)
                put("exportedAt", System.currentTimeMillis())
                put("prefs", items)
            }
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("ファイルを開けませんでした")
            out.use { it.write(json.encodeToString(JsonObject.serializer(), root).toByteArray(Charsets.UTF_8)) }
            Result(true, "書き出しました（${items.size} 項目）")
        }.getOrElse { Result(false, "書き出せませんでした：${it.message ?: it.javaClass.simpleName}") }
    }

    /**
     * [uri] の JSON を読み込んで、今の設定と入れ替える（ウィジェットは今のものを残す）。
     * 成功したら IHL を再起動して読み直す必要がある。
     */
    suspend fun import(uri: Uri): Result = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("ファイルを開けませんでした")
            val root = Json.parseToJsonElement(text).jsonObject
            require(root["app"]?.jsonPrimitive?.content == APP_ID) { "IHL の設定ファイルではありません" }
            val format = root["format"]?.jsonPrimitive?.int ?: 0
            require(format <= FORMAT) { "新しい IHL で書き出したファイルです。IHL を更新してから読み込んでください" }
            val items = root["prefs"]?.jsonObject ?: error("中身がありません")
            // 先に全部を解釈してから入れ替える（途中で失敗して半端な状態にならないように）
            val parsed = items.mapNotNull { (name, el) ->
                if (name in DEVICE_ONLY_KEYS) return@mapNotNull null
                val o = el.jsonObject
                val t = o["t"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val v = o["v"] ?: return@mapNotNull null
                name to (t to v)
            }
            context.ihlDataStore.edit { prefs ->
                // ウィジェットの情報だけは残して、ほかを消してから入れる
                val keep = prefs.asMap().filterKeys { it.name in DEVICE_ONLY_KEYS }
                prefs.clear()
                keep.forEach { (k, value) -> putRaw(prefs, k, value) }
                parsed.forEach { (name, tv) ->
                    val (t, v) = tv
                    when (t) {
                        "b" -> v.jsonPrimitive.booleanOrNull?.let { prefs[booleanPreferencesKey(name)] = it }
                        "i" -> prefs[intPreferencesKey(name)] = v.jsonPrimitive.int
                        "l" -> prefs[longPreferencesKey(name)] = v.jsonPrimitive.long
                        "f" -> prefs[floatPreferencesKey(name)] = v.jsonPrimitive.float
                        "d" -> prefs[doublePreferencesKey(name)] = v.jsonPrimitive.double
                        "s" -> prefs[stringPreferencesKey(name)] = v.jsonPrimitive.content
                        "ss" -> prefs[stringSetPreferencesKey(name)] = v.jsonArray.map { it.jsonPrimitive.content }.toSet()
                    }
                }
            }
            Result(true, "読み込みました（${parsed.size} 項目）。IHL を再起動します")
        }.getOrElse { Result(false, "読み込めませんでした：${it.message ?: it.javaClass.simpleName}") }
    }

    private fun typed(t: String, v: kotlinx.serialization.json.JsonElement) = buildJsonObject {
        put("t", t)
        put("v", v)
    }

    /** 残しておく値をそのままの型で入れ直す */
    @Suppress("UNCHECKED_CAST")
    private fun putRaw(prefs: androidx.datastore.preferences.core.MutablePreferences, key: Preferences.Key<*>, value: Any) {
        prefs[key as Preferences.Key<Any>] = value
    }

    companion object {
        private const val APP_ID = "IcHomeLauncher"
        private const val FORMAT = 1

        /** 端末ごとに違うので書き出さない・読み込みで上書きしない値（ウィジェットの番号、車モードで残した元の配置） */
        val DEVICE_ONLY_KEYS = setOf("widgets", "car_snapshot", "car_orientation_before", "pinned_shortcuts")
    }
}
