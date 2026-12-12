package com.ictools.ichomelauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** アプリ起動履歴1件分 */
@Serializable
data class LaunchRecord(
    val appKey: String,    // AppEntry.key（コンポーネント名＋ユーザー）
    val label: String,     // 起動時のアプリ名（アンインストール後の表示用）
    val time: Long         // 起動時刻（ミリ秒）
)

/** アプリを起動した1回分（回数を数えるための記録。v0.16.0〜） */
@Serializable
data class LaunchEvent(
    val appKey: String,
    val time: Long
)

/** ターミナルでコマンドを実行した1回分（時刻つき。v0.16.0〜） */
@Serializable
data class CommandRecord(
    val text: String,
    val time: Long
)

/** アプリ起動履歴・ターミナルのコマンド履歴の保存（再起動後も残す） */
class HistoryRepository(private val context: Context) {

    companion object {
        const val MAX_LAUNCHES = 50
        const val MAX_COMMANDS = 50
        /** 起動の記録（回数用）の上限 */
        const val MAX_LAUNCH_EVENTS = 500
        /** 時刻つきコマンド記録の上限 */
        const val MAX_COMMAND_LOG = 300
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val keyLaunches = stringPreferencesKey("launch_history")
    private val keyCommands = stringPreferencesKey("command_history")
    private val keyLaunchLog = stringPreferencesKey("launch_log")
    private val keyCommandLog = stringPreferencesKey("command_log")

    suspend fun loadLaunches(): List<LaunchRecord> {
        val raw = context.ihlDataStore.data.first()[keyLaunches] ?: return emptyList()
        return runCatching { json.decodeFromString<List<LaunchRecord>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveLaunches(list: List<LaunchRecord>) {
        val raw = json.encodeToString(list.take(MAX_LAUNCHES))
        context.ihlDataStore.edit { it[keyLaunches] = raw }
    }

    suspend fun loadCommands(): List<String> {
        val raw = context.ihlDataStore.data.first()[keyCommands] ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveCommands(list: List<String>) {
        val raw = json.encodeToString(list.takeLast(MAX_COMMANDS))
        context.ihlDataStore.edit { it[keyCommands] = raw }
    }

    /** 起動の記録（新しい順） */
    suspend fun loadLaunchLog(): List<LaunchEvent> {
        val raw = context.ihlDataStore.data.first()[keyLaunchLog] ?: return emptyList()
        return runCatching { json.decodeFromString<List<LaunchEvent>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveLaunchLog(list: List<LaunchEvent>) {
        val raw = json.encodeToString(list.take(MAX_LAUNCH_EVENTS))
        context.ihlDataStore.edit { it[keyLaunchLog] = raw }
    }

    /** 時刻つきのコマンド記録（新しい順） */
    suspend fun loadCommandLog(): List<CommandRecord> {
        val raw = context.ihlDataStore.data.first()[keyCommandLog] ?: return emptyList()
        return runCatching { json.decodeFromString<List<CommandRecord>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveCommandLog(list: List<CommandRecord>) {
        val raw = json.encodeToString(list.take(MAX_COMMAND_LOG))
        context.ihlDataStore.edit { it[keyCommandLog] = raw }
    }
}
