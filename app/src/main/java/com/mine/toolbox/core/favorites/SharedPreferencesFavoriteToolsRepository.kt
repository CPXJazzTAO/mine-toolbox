package com.mine.toolbox.core.favorites

import android.content.Context
import android.content.SharedPreferences
import com.mine.toolbox.core.tool.ToolRegistry
import java.util.concurrent.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal sealed interface StoredFavoriteTools {
    data object Missing : StoredFavoriteTools
    data object Corrupt : StoredFavoriteTools
    data class Legacy(val visibleIds: List<String>) : StoredFavoriteTools
    data class Versioned(
        val visibleIds: List<String>,
        val knownIds: Set<String>,
    ) : StoredFavoriteTools
}

internal interface FavoriteToolsStorage {
    fun read(): StoredFavoriteTools

    suspend fun write(configuration: StoredFavoriteTools.Versioned): Boolean
}

class SharedPreferencesFavoriteToolsRepository internal constructor(
    private val storage: FavoriteToolsStorage,
    registry: ToolRegistry,
    private val ioDispatcher: CoroutineDispatcher,
) : FavoriteToolsRepository {
    constructor(
        context: Context,
        registry: ToolRegistry,
    ) : this(
        storage = SharedPreferencesFavoriteToolsStorage(
            context.applicationContext.getSharedPreferences(
                PREFERENCES_NAME,
                Context.MODE_PRIVATE,
            ),
        ),
        registry = registry,
        ioDispatcher = Dispatchers.IO,
    )

    private val registryIds = registry.all.map { it.id }
    private val defaultVisibleIds = registry.all
        .filter { it.defaultVisible }
        .mapTo(linkedSetOf()) { it.id }
    private val mutableVisibleIds = MutableStateFlow(resolve(storage.read()).visibleIds)

    init {
        require(mutableVisibleIds.value.isNotEmpty())
    }

    override val visibleIds: StateFlow<List<String>> = mutableVisibleIds.asStateFlow()

    override suspend fun setVisible(id: String, visible: Boolean): Boolean = mutate { currentIds ->
        when {
            visible && id in registryIds && id !in currentIds -> currentIds + id
            !visible && id in currentIds && currentIds.size > 1 -> currentIds - id
            else -> currentIds
        }
    }

    override suspend fun move(fromIndex: Int, toIndex: Int): Boolean = mutate { currentIds ->
        if (fromIndex !in currentIds.indices || toIndex !in currentIds.indices) {
            currentIds
        } else {
            currentIds.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
            }
        }
    }

    private suspend fun mutate(transform: (List<String>) -> List<String>): Boolean =
        storageMutationMutex.withLock {
            val stored = storage.read()
            val current = resolve(stored)
            val updatedIds = transform(current.visibleIds)
            val updated = StoredFavoriteTools.Versioned(
                visibleIds = updatedIds,
                knownIds = current.knownIds,
            )
            val requiresWrite = stored !is StoredFavoriteTools.Versioned || stored != updated
            if (!requiresWrite) {
                mutableVisibleIds.value = current.visibleIds
                return@withLock true
            }

            val saved = try {
                withContext(ioDispatcher) {
                    storage.write(updated)
                }
            } catch (cancellation: CancellationException) {
                withContext(NonCancellable + ioDispatcher) {
                    mutableVisibleIds.value = resolve(storage.read()).visibleIds
                }
                throw cancellation
            } catch (_: Exception) {
                false
            }
            if (saved) mutableVisibleIds.value = updatedIds
            saved
        }

    private fun resolve(stored: StoredFavoriteTools): ResolvedFavoriteTools {
        val priorVisibleIds: List<String>
        val priorKnownIds: Set<String>
        when (stored) {
            StoredFavoriteTools.Missing,
            StoredFavoriteTools.Corrupt,
            -> {
                priorVisibleIds = emptyList()
                priorKnownIds = emptySet()
            }

            is StoredFavoriteTools.Legacy -> {
                priorVisibleIds = stored.visibleIds
                priorKnownIds = registryIds.toSet() + stored.visibleIds
            }

            is StoredFavoriteTools.Versioned -> {
                priorVisibleIds = stored.visibleIds
                priorKnownIds = stored.knownIds + stored.visibleIds
            }
        }

        val validVisibleIds = priorVisibleIds.distinct().filter { it in registryIds }
        val visibleIds = when (stored) {
            StoredFavoriteTools.Missing,
            StoredFavoriteTools.Corrupt,
            -> registryIds.filter { it in defaultVisibleIds }

            is StoredFavoriteTools.Legacy -> validVisibleIds
            is StoredFavoriteTools.Versioned -> {
                val newDefaults = registryIds.filter { id ->
                    id in defaultVisibleIds && id !in priorKnownIds
                }
                validVisibleIds + newDefaults
            }
        }.ifEmpty { registryIds.take(1) }

        return ResolvedFavoriteTools(
            visibleIds = visibleIds,
            knownIds = priorKnownIds + registryIds,
        )
    }

    private data class ResolvedFavoriteTools(
        val visibleIds: List<String>,
        val knownIds: Set<String>,
    )

    private companion object {
        const val PREFERENCES_NAME = "favorite_tools"
        val storageMutationMutex = Mutex()
    }
}

private class SharedPreferencesFavoriteToolsStorage(
    private val preferences: SharedPreferences,
) : FavoriteToolsStorage {
    override fun read(): StoredFavoriteTools {
        if (preferences.contains(CONFIGURATION_KEY)) {
            return runCatching {
                val rawConfiguration = preferences.getString(CONFIGURATION_KEY, null)
                    ?: return StoredFavoriteTools.Corrupt
                val json = JSONObject(rawConfiguration)
                if (json.getInt(VERSION_KEY) != CURRENT_VERSION) {
                    return StoredFavoriteTools.Corrupt
                }
                StoredFavoriteTools.Versioned(
                    visibleIds = json.getJSONArray(VISIBLE_IDS_KEY).toStringList(),
                    knownIds = json.getJSONArray(KNOWN_IDS_KEY).toStringList().toSet(),
                )
            }.getOrDefault(StoredFavoriteTools.Corrupt)
        }

        if (preferences.contains(LEGACY_VISIBLE_IDS_KEY)) {
            return runCatching {
                val rawIds = preferences.getString(LEGACY_VISIBLE_IDS_KEY, null)
                    ?: return StoredFavoriteTools.Corrupt
                StoredFavoriteTools.Legacy(JSONArray(rawIds).toStringList())
            }.getOrDefault(StoredFavoriteTools.Corrupt)
        }

        return StoredFavoriteTools.Missing
    }

    override suspend fun write(configuration: StoredFavoriteTools.Versioned): Boolean {
        val json = JSONObject()
            .put(VERSION_KEY, CURRENT_VERSION)
            .put(VISIBLE_IDS_KEY, JSONArray(configuration.visibleIds))
            .put(KNOWN_IDS_KEY, JSONArray(configuration.knownIds.toList()))
        return preferences.edit()
            .putString(CONFIGURATION_KEY, json.toString())
            .remove(LEGACY_VISIBLE_IDS_KEY)
            .commit()
    }

    private fun JSONArray.toStringList(): List<String> =
        List(length()) { index -> getString(index) }

    private companion object {
        const val CURRENT_VERSION = 2
        const val CONFIGURATION_KEY = "configuration_v2"
        const val VERSION_KEY = "version"
        const val VISIBLE_IDS_KEY = "visibleIds"
        const val KNOWN_IDS_KEY = "knownIds"
        const val LEGACY_VISIBLE_IDS_KEY = "visible_ids_v1"
    }
}
