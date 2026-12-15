package com.ictools.ichomelauncher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 「ホーム画面に追加」で置いたショートカット 1 件（保存用。端末のユーザーは番号で持つ） */
@Serializable
data class PinnedRef(val pkg: String, val id: String, val user: Long, val label: String)

/** Apps パネルに出す、置いたショートカット 1 件（開く・外すのに使う） */
data class PinnedShortcut(val ref: PinnedRef, val label: String, val info: ShortcutInfo?)

/**
 * 他のアプリの「ホーム画面に追加」で置かれたショートカットの保存・取り出し（v0.27.0〜）。
 * OS が覚えているのは「どのアプリのどの ID を置いたか」なので、IHL 側でも並び順つきで持っておく。
 * 端末ごとの情報なので、設定の書き出しには入れない（BackupRepository.DEVICE_ONLY_KEYS）
 */
class PinnedShortcutRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("pinned_shortcuts")
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    val refs: Flow<List<PinnedRef>> = context.ihlDataStore.data.map { prefs ->
        prefs[key]?.let { raw -> runCatching { json.decodeFromString<List<PinnedRef>>(raw) }.getOrNull() }.orEmpty()
    }

    private suspend fun update(change: (List<PinnedRef>) -> List<PinnedRef>) {
        context.ihlDataStore.edit { prefs ->
            val now = prefs[key]?.let { runCatching { json.decodeFromString<List<PinnedRef>>(it) }.getOrNull() }.orEmpty()
            prefs[key] = json.encodeToString(change(now))
        }
    }

    /** 受け取ったショートカットを一覧の最後に足す（同じものは 1 つだけ） */
    suspend fun add(info: ShortcutInfo) {
        val ref = PinnedRef(
            pkg = info.`package`,
            id = info.id,
            user = userManager.getSerialNumberForUser(info.userHandle),
            label = (info.shortLabel ?: info.longLabel ?: info.id).toString()
        )
        update { list -> list.filterNot { it.pkg == ref.pkg && it.id == ref.id && it.user == ref.user } + ref }
    }

    /** 一覧から外し、OS 側の「置いた」印も外す（同じアプリの残りの ID だけを置き直す） */
    suspend fun remove(ref: PinnedRef) {
        var rest: List<PinnedRef> = emptyList()
        update { list ->
            val left = list.filterNot { it.pkg == ref.pkg && it.id == ref.id && it.user == ref.user }
            rest = left.filter { it.pkg == ref.pkg && it.user == ref.user }
            left
        }
        withContext(Dispatchers.IO) {
            runCatching {
                val user = userManager.getUserForSerialNumber(ref.user) ?: return@runCatching
                launcherApps.pinShortcuts(ref.pkg, rest.map { it.id }, user)
            }
        }
    }

    /** 保存している一覧を、今の OS の情報（ラベル・使えるか）と合わせて返す */
    suspend fun resolve(list: List<PinnedRef>): List<PinnedShortcut> = withContext(Dispatchers.IO) {
        val canQuery = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
        list.map { ref ->
            val info = if (!canQuery) null else runCatching {
                val user = userManager.getUserForSerialNumber(ref.user) ?: return@runCatching null
                val query = LauncherApps.ShortcutQuery()
                    .setPackage(ref.pkg)
                    .setShortcutIds(listOf(ref.id))
                    .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                launcherApps.getShortcuts(query, user)?.firstOrNull()
            }.getOrNull()
            PinnedShortcut(ref, (info?.shortLabel ?: ref.label).toString(), info)
        }
    }

    /** アイコンを読み込む（取れなければ null） */
    suspend fun loadIcon(shortcut: PinnedShortcut, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val info = shortcut.info ?: return@withContext null
        runCatching {
            val dpi = context.resources.displayMetrics.densityDpi
            launcherApps.getShortcutBadgedIconDrawable(info, dpi)?.toBitmap(sizePx, sizePx)?.asImageBitmap()
        }.getOrNull()
    }

    /** 開く（アプリが消された・無効にされたときは false） */
    fun start(shortcut: PinnedShortcut): Boolean = runCatching {
        val info = shortcut.info ?: return@runCatching false
        if (!info.isEnabled) return@runCatching false
        launcherApps.startShortcut(info, null, null)
        true
    }.getOrDefault(false)
}
