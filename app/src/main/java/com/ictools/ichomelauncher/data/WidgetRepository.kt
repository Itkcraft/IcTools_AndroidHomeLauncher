package com.ictools.ichomelauncher.data

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 置いたウィジェット 1 個分（v0.20.0〜） */
@Serializable
data class PlacedWidget(
    val appWidgetId: Int,   // OS が割り当てたウィジェット ID
    val provider: String,   // 提供元（ComponentName を文字列にしたもの）
    val label: String       // 表示名（「アプリ名 · ウィジェット名」）
)

/** 追加できるウィジェット 1 個分（一覧表示用） */
data class WidgetChoice(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val widgetLabel: String
) {
    val label: String get() = if (widgetLabel.isEmpty() || widgetLabel == appLabel) appLabel else "$appLabel · $widgetLabel"
}

/**
 * ウィジェットの保存と、OS のウィジェットホストとのやりとり。
 * ウィジェット ID は端末ごとに違うので、この一覧は設定の書き出しに含めない（BackupRepository 側で除外）。
 */
class WidgetRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("widgets")

    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val host = AppWidgetHost(context, HOST_ID)

    suspend fun load(): List<PlacedWidget> {
        val raw = context.ihlDataStore.data.first()[key] ?: return emptyList()
        return runCatching { json.decodeFromString<List<PlacedWidget>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun save(list: List<PlacedWidget>) {
        context.ihlDataStore.edit { it[key] = json.encodeToString(list) }
    }

    /** 追加できるウィジェットの一覧（アプリ名 → ウィジェット名の順） */
    fun choices(): List<WidgetChoice> {
        val pm = context.packageManager
        return runCatching { manager.installedProviders }.getOrDefault(emptyList()).map { info ->
            val pkg = info.provider.packageName
            val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
            val widget = runCatching { info.loadLabel(pm) }.getOrNull().orEmpty()
            WidgetChoice(info, app, widget)
        }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.widgetLabel.lowercase() }))
    }

    fun info(appWidgetId: Int): AppWidgetProviderInfo? = runCatching { manager.getAppWidgetInfo(appWidgetId) }.getOrNull()

    fun startListening() { runCatching { host.startListening() } }
    fun stopListening() { runCatching { host.stopListening() } }

    companion object {
        /** このアプリのウィジェットホスト番号（他と重ならなければ何でもよい） */
        const val HOST_ID = 0x1C7
        /** 置ける数 */
        const val MAX_WIDGETS = 20
    }
}
