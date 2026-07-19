package com.mine.toolbox.core.favorites

import android.content.Context
import com.mine.toolbox.core.tool.ToolRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

class SharedPreferencesFavoriteToolsRepository(
    context: Context,
    registry: ToolRegistry,
) : FavoriteToolsRepository {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE,
    )
    private val registryIds = registry.all.map { it.id }
    private val defaultVisibleIds = registry.all
        .filter { it.defaultVisible }
        .mapTo(mutableSetOf()) { it.id }
    private val mutableVisibleIds = MutableStateFlow(
        resolveVisibleIds(readSavedIds(), registryIds, defaultVisibleIds),
    )

    init {
        require(mutableVisibleIds.value.isNotEmpty())
    }

    override val visibleIds: StateFlow<List<String>> = mutableVisibleIds.asStateFlow()

    override suspend fun setVisible(id: String, visible: Boolean) {
        preferencesMutex.withLock {
            val currentIds = resolveVisibleIds(readSavedIds(), registryIds, defaultVisibleIds)
            val updatedIds = when {
                visible && id in registryIds && id !in currentIds -> currentIds + id
                !visible && id in currentIds && currentIds.size > 1 -> currentIds - id
                else -> currentIds
            }
            update(updatedIds)
        }
    }

    override suspend fun move(fromIndex: Int, toIndex: Int) {
        preferencesMutex.withLock {
            val currentIds = resolveVisibleIds(readSavedIds(), registryIds, defaultVisibleIds)
            if (fromIndex !in currentIds.indices || toIndex !in currentIds.indices) return@withLock

            update(currentIds.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
            })
        }
    }

    private fun update(ids: List<String>) {
        mutableVisibleIds.value = ids
        persist(ids)
    }

    private fun readSavedIds(): List<String> {
        return runCatching {
            val rawIds = preferences.getString(VISIBLE_IDS_KEY, null) ?: return emptyList()
            val array = JSONArray(rawIds)
            List(array.length()) { index -> array.getString(index) }
        }.getOrDefault(emptyList())
    }

    private fun persist(ids: List<String>) {
        val json = JSONArray(ids).toString()
        preferences.edit().putString(VISIBLE_IDS_KEY, json).commit()
    }

    private companion object {
        const val PREFERENCES_NAME = "favorite_tools"
        const val VISIBLE_IDS_KEY = "visible_ids_v1"
        val preferencesMutex = Mutex()
    }
}
