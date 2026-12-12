package com.ictools.ichomelauncher.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/** お気に入りアプリ（AppEntry.key の並び順付きリスト）と、お気に入り専用のグループの保存 */
class FavoritesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val key = stringPreferencesKey("favorites")
    private val groupsKey = stringPreferencesKey("favorite_groups")   // AppEntry.key → グループ名（v0.14.0〜）
    private val hiddenKey = stringPreferencesKey("hidden_apps")       // 隠したアプリの AppEntry.key（v0.18.0〜）

    suspend fun load(): List<String> {
        val raw = context.ihlDataStore.data.first()[key] ?: return emptyList()
        return runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
    }

    suspend fun save(keys: List<String>) {
        val raw = json.encodeToString(keys)
        context.ihlDataStore.edit { it[key] = raw }
    }

    /** お気に入り専用のグループ（v0.14.0〜） */
    suspend fun loadGroups(): Map<String, String> {
        val raw = context.ihlDataStore.data.first()[groupsKey] ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    suspend fun saveGroups(groups: Map<String, String>) {
        val raw = json.encodeToString(groups)
        context.ihlDataStore.edit { it[groupsKey] = raw }
    }

    /** 隠したアプリ（v0.18.0〜） */
    suspend fun loadHidden(): Set<String> {
        val raw = context.ihlDataStore.data.first()[hiddenKey] ?: return emptySet()
        return runCatching { json.decodeFromString<List<String>>(raw).toSet() }.getOrDefault(emptySet())
    }

    suspend fun saveHidden(keys: Set<String>) {
        context.ihlDataStore.edit { it[hiddenKey] = json.encodeToString(keys.toList()) }
    }
}
